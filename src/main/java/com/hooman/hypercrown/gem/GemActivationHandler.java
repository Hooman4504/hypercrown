package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.GemActivationPayload;
import com.hooman.hypercrown.network.GemScreenShakePayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative checks, channel timers, and cooldown handling for all ten gems. */
public final class GemActivationHandler {
    private static final Map<UUID, Charge> CHARGING = new HashMap<>();

    private GemActivationHandler() {}

    public static void activate(ServerPlayer player, GemActivationPayload payload) {
        if (com.hooman.hypercrown.event.CrownContest.excluded(player)) return;
        if (!HypercrownConfig.GEMS_ENABLED.get()) {
            message(player, "message.hypercrown.gem.disabled");
            return;
        }
        if (payload.gem() < 0 || payload.gem() >= CatastropheGem.values().length) return;
        CatastropheGem gem = CatastropheGem.values()[payload.gem()];
        InteractionHand hand = payload.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof CatastropheGemItem item)
                || item.gem() != gem || item.isEnhanced() != payload.enhanced()) return;
        // A banned gem can't be used at all: no ultimate, and it can't be set in anything either.
        if (com.hooman.hypercrown.ban.BanEnforcer.refuse(player, stack)) return;
        if (payload.mount()) {
            mountGem(player, hand, stack, gem);
            return;
        }
        // While a Hypercrown is worn, gems' power lies in it: a carried gem's ultimate does nothing.
        if (com.hooman.hypercrown.ability.CrownHelper.sealsGems(player)) {
            message(player, "message.hypercrown.gem.crowned");
            return;
        }
        if (CHARGING.containsKey(player.getUUID())) {
            message(player, "message.hypercrown.gem.already_charging");
            return;
        }

        long now = player.getServer().overworld().getGameTime();
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        long remaining = data.gemRemaining(gem.id(), now);
        if (remaining > 0) {
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.cooldown", (remaining + 19) / 20), true);
            return;
        }

        // Refused here if it is someone else's, but only bound once the activation has passed every check and fired:
        // a refused, cancelled or interrupted activation leaves the gem exactly as it was.
        if (boundToOther(player, stack)) {
            message(player, "message.hypercrown.gem.bound_to_other");
            return;
        }
        String refusal = ultimateRefusal(stack);
        if (refusal != null) {
            message(player, refusal);
            return;
        }

        ServerLevel level = player.serverLevel();
        Vec3 target = player.position().add(0, 0.1, 0);
        if (gem.targetBlock()) {
            BlockHitResult hit = level.clip(new ClipContext(player.getEyePosition(),
                    player.getEyePosition().add(player.getLookAngle().scale(100)), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK) {
                message(player, "message.hypercrown.gem.no_target");
                return;
            }
            BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
            target = Vec3.atCenterOf(pos);
        }
        int protectionRadius = (int) Math.ceil(GemEffects.effectRadius(gem, payload.enhanced()));
        GemProtection.Verdict verdict = GemProtection.startVerdict(player, level, target, protectionRadius);
        if (verdict != GemProtection.Verdict.ALLOWED) {
            message(player, verdict == GemProtection.Verdict.SPAWN ? "message.hypercrown.gem.spawn_protected" : "message.hypercrown.gem.claim_protected");
            return;
        }
        if (gem == CatastropheGem.SOLAR_OPAL && (level.getDayTime() % 24000L >= 12000L
                || !level.canSeeSky(BlockPos.containing(target)))) {
            message(player, "message.hypercrown.gem.sunlight_required");
            return;
        }

        // A worn gem's ultimate takes longer to come back, and Time Quartz in the offhand shortens it (see GemQuality, GemPowers).
        int cooldownTicks = (int) Math.round(gem.cooldownTicks(payload.enhanced()) * GemQuality.of(stack).ultimateCooldown() * GemPowers.borrowedTime(player) * com.hooman.hypercrown.omen.Omens.cooldownFactor(player));
        data.startGemCooldown(gem.id(), now, cooldownTicks);
        Vec3 direction = player.getLookAngle().normalize();
        if (payload.offhand())
            com.hooman.hypercrown.network.StandActionPayload.send(player, com.hooman.hypercrown.network.StandActionPayload.ULTIMATE,
                    com.hooman.hypercrown.network.StandActionPayload.ultimateTicks(gem));
        if (gem.channelTicks() > 0) {
            int duration = gem.channelTicks();
            Charge charge = new Charge(gem, payload.enhanced(), payload.offhand(), level.dimension(),
                    target, direction, duration);
            CHARGING.put(player.getUUID(), charge);
            charge.visual = GemEffects.beginChannel(level, player, gem, target, direction, payload.enhanced(), duration);
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 0.55f);
            if (gem == CatastropheGem.APOCALYPTIC_RUBY)
                level.playSound(null, BlockPos.containing(target), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 2.4f, 0.85f);
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.channeling", gemName(gem)), true);
        } else {
            GemEffects.execute(level, player, gem, target, direction, payload.enhanced());
            bind(player, stack);
            finishStack(player, stack, gem);
        }
    }

    /** Whether owner binding is on and this gem already belongs to another player. */
    public static boolean boundToOther(Player player, ItemStack gemStack) {
        if (!HypercrownConfig.GEM_OWNER_BINDING.get()) return false;
        CrownOwner owner = gemStack.get(ModRegistries.OWNER.get());
        return owner != null && !owner.id().equals(player.getUUID());
    }

    /** Binds an unbound gem to the player whose activation or socketing has just succeeded (and gives it its identity). */
    private static void bind(ServerPlayer player, ItemStack gemStack) {
        if (HypercrownConfig.GEM_OWNER_BINDING.get() && !gemStack.isEmpty() && !gemStack.has(ModRegistries.OWNER.get())) {
            gemStack.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
            GemDuplicates.stamp(player.getServer(), gemStack);
        }
    }

    public static void tick(ServerPlayer player) {
        if (CHARGING.containsKey(player.getUUID()) && com.hooman.hypercrown.event.CrownContest.excluded(player)) {
            cancel(player);
            return;
        }
        Charge charge = CHARGING.get(player.getUUID());
        if (charge == null) return;
        ItemStack held = player.getItemInHand(charge.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (player.isRemoved() || !player.serverLevel().dimension().equals(charge.dimension)
                || !(held.getItem() instanceof CatastropheGemItem item) || item.gem() != charge.gem
                || item.isEnhanced() != charge.enhanced || boundToOther(player, held)) {
            cancelWithRefund(player, charge, "message.hypercrown.gem.charge_cancelled");
            return;
        }
        charge.ticksLeft--;
        if (charge.ticksLeft > 0) return;

        CHARGING.remove(player.getUUID());
        ItemStack current = player.getItemInHand(charge.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        GemEffects.execute(player.serverLevel(), player, charge.gem, charge.target, charge.direction, charge.enhanced);
        bind(player, current);
        finishStack(player, current, charge.gem);
    }

    public static void cancel(ServerPlayer player) {
        CHARGING.remove(player.getUUID());
    }

    /**
     * A single hit of at least {@code channelInterruptDamage} (+2 for the Apocalyptic Ruby) breaks the channel.
     * Called from the damage event for every player that takes damage.
     */
    public static void onDamaged(ServerPlayer player, float amount) {
        Charge charge = CHARGING.get(player.getUUID());
        if (charge == null) return;
        double threshold = HypercrownConfig.CHANNEL_INTERRUPT_DAMAGE.get();
        if (threshold <= 0) return;
        if (charge.gem == CatastropheGem.APOCALYPTIC_RUBY) threshold += 2;
        if (amount >= threshold) cancelWithRefund(player, charge, "message.hypercrown.gem.charge_interrupted");
    }

    /** Ends a channel without firing; half of the remaining cooldown is refunded and the refund is shown. */
    private static void cancelWithRefund(ServerPlayer player, Charge charge, String messageKey) {
        CHARGING.remove(player.getUUID());
        GemVisuals.end(player.serverLevel(), charge.visual);
        // The star is no longer coming, so neither is the sound of it.
        if (charge.gem == CatastropheGem.CELESTIAL_SAPPHIRE) {
            var stop = new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(ModRegistries.STAR_CHARGE.getId(), SoundSource.PLAYERS);
            for (ServerPlayer listener : player.serverLevel().players()) listener.connection.send(stop);
        }
        long now = player.getServer().overworld().getGameTime();
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        long remaining = data.gemRemaining(charge.gem.id(), now);
        long refunded = remaining / 2;
        if (refunded > 0) data.startGemCooldown(charge.gem.id(), now, (int) (remaining - refunded));
        player.displayClientMessage(Component.translatable(messageKey, (refunded + 19) / 20), true);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    /**
     * Why this gem's ultimate can't be used, or null if it can: its quality is too low, or (for a bound gem, which never
     * breaks) its charges are spent until it is recharged at an anvil with another gem of its kind.
     */
    public static @org.jetbrains.annotations.Nullable String ultimateRefusal(ItemStack stack) {
        GemQuality quality = GemQuality.of(stack);
        if (quality.dormant()) return "message.hypercrown.gem.dormant";
        if (!quality.ultimate()) return "message.hypercrown.gem.ultimate_cracked";
        if (spent(stack)) return "message.hypercrown.gem.ultimate_spent";
        return null;
    }

    /** A bound gem with no ultimate charges left. */
    public static boolean spent(ItemStack stack) {
        if (stack.getItem() instanceof CatastropheGemItem item && item.gem().consumed()) return Boolean.TRUE.equals(stack.get(ModRegistries.GEM_SPENT.get()));
        return stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage();
    }

    /** Spends one ultimate charge (or the single use) after it fires. Public for tests. */
    public static void finishStack(ServerPlayer player, ItemStack stack, CatastropheGem gem) {
        if (!player.getAbilities().instabuild) {
            // A bound gem is its owner's for good: its last charge leaves it spent, not gone.
            boolean keeps = GemBinding.follows(stack);
            if (gem.consumed()) {
                if (keeps) stack.set(ModRegistries.GEM_SPENT.get(), true);
                else stack.shrink(1);
            } else if (!stack.isEmpty()) {
                net.minecraft.world.entity.EquipmentSlot slot = player.getMainHandItem() == stack
                        ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND;
                if (keeps && stack.getDamageValue() + 1 >= stack.getMaxDamage()) stack.setDamageValue(stack.getMaxDamage());
                else stack.hurtAndBreak(1, player, slot);
            }
        }
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        data.usedCatastropheGemMask |= 1 << gem.ordinal();
        if (gem == CatastropheGem.APOCALYPTIC_RUBY) award(player, "devastation", "used");
        if (gem == CatastropheGem.TIME_QUARTZ) award(player, "time_lord", "used");
        int allGems = (1 << CatastropheGem.values().length) - 1;
        if ((data.usedCatastropheGemMask & allGems) == allGems) award(player, "apocalypse", "used");
    }

    /**
     * Sockets the held gem into the tool in the other hand. Every check comes first; only then is the tool changed, the
     * gem bound and one of it consumed, together. A refused socketing changes neither item.
     */
    private static void mountGem(ServerPlayer player, InteractionHand gemHand, ItemStack gemStack, CatastropheGem gem) {
        InteractionHand toolHand = gemHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack tool = player.getItemInHand(toolHand);
        // With nothing to socket in the other hand, a gem in the main hand goes into the Hypercrown being worn.
        ItemStack worn = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        boolean intoWorn = !socketable(player, tool) && gemHand == InteractionHand.MAIN_HAND && worn.is(ModRegistries.HYPERCROWN.get());
        if (intoWorn) tool = worn;
        String refusal = socketRefusal(player, gemStack, tool);
        if (refusal != null) {
            message(player, refusal);
            return;
        }
        boolean enhanced = gemStack.getItem() instanceof CatastropheGemItem gemItem && gemItem.isEnhanced()
                && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get();
        if (tool.is(ModRegistries.HYPERCROWN.get())) {
            // Setting a gem in a worn crown is asked for twice: it can't be taken out again, and sneak-use is easy to do by accident.
            CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
            long now = player.getServer().overworld().getGameTime();
            if (intoWorn && (data.crownSocketConfirm != gem.ordinal() || now > data.crownSocketConfirmUntil)) {
                data.crownSocketConfirm = gem.ordinal();
                data.crownSocketConfirmUntil = now + 80;
                player.displayClientMessage(Component.translatable("message.hypercrown.crown.socket_confirm", gemName(gem)), true);
                return;
            }
            data.crownSocketConfirm = -1;
            com.hooman.hypercrown.crown.CrownGems.add(tool, gem, enhanced);
            bind(player, gemStack);
            if (!player.getAbilities().instabuild) {
                GemDuplicates.spend(player.getServer(), gemStack);
                gemStack.shrink(1);
            }
            crownSocketed(player, tool, gem);
            return;
        }
        tool.set(ModRegistries.SOCKETED_CATASTROPHE_GEM.get(), gem.id());
        if (enhanced) tool.set(ModRegistries.SOCKETED_GEM_ENHANCED.get(), true);
        bind(player, gemStack);
        // The socket remembers whose gem it was: its procs are theirs alone (see GemSocketEvents).
        CrownOwner socketOwner = gemStack.get(ModRegistries.OWNER.get());
        if (socketOwner != null) tool.set(ModRegistries.SOCKETED_GEM_OWNER.get(), socketOwner);
        else tool.remove(ModRegistries.SOCKETED_GEM_OWNER.get());
        if (!player.getAbilities().instabuild) {
            GemDuplicates.spend(player.getServer(), gemStack);
            gemStack.shrink(1);
        }
        player.displayClientMessage(Component.translatable("message.hypercrown.catastrophe_gem.socketed", gemName(gem)), true);
    }

    /** Tells the player what the gem they just set in the crown gives them, with a flourish. */
    private static void crownSocketed(ServerPlayer player, ItemStack crown, CatastropheGem gem) {
        var grant = com.hooman.hypercrown.crown.CrownGems.grant(gem);
        net.minecraft.network.chat.MutableComponent passives = Component.empty();
        for (int i = 0; i < grant.passives().size(); i++) {
            if (i > 0) passives.append(", ");
            passives.append(Component.translatable(grant.passives().get(i).langKey()));
        }
        int count = com.hooman.hypercrown.crown.CrownGems.count(crown);
        player.displayClientMessage(Component.translatable("message.hypercrown.crown.gem_set", gemName(gem),
                Component.translatable(grant.active().langKey()), passives, count, com.hooman.hypercrown.crown.CrownGems.capacity(crown),
                Math.round(com.hooman.hypercrown.crown.CrownGems.resonance(count) * 100)).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        // Past the crown's passive limit, the new gem's passives are off until chosen in Crown Powers.
        var on = com.hooman.hypercrown.crown.CrownGems.passivesOn(crown);
        if (grant.passives().stream().anyMatch(passive -> !on.contains(passive)))
            player.displayClientMessage(Component.translatable("message.hypercrown.crown.passives_off", com.hooman.hypercrown.crown.CrownGems.passiveLimit())
                    .withStyle(net.minecraft.ChatFormatting.GRAY), false);
        player.serverLevel().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.7f + 0.08f * count);
        player.serverLevel().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_CHARGE,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.4f);
        com.hooman.hypercrown.crown.CrownVisuals.send(player.serverLevel(), player, gem, com.hooman.hypercrown.crown.CrownVisuals.MODE_SOCKET,
                player.getEyePosition().add(0, 0.35, 0), null, 1.6f, 30);
        award(player, "crown_gem", "used");
        if (count >= CatastropheGem.values().length) award(player, "crown_complete", "used");
        com.hooman.hypercrown.network.ModNetwork.syncTo(player);
    }

    /** Whether a gem can be socketed into this item at all: a Hypercrown, or a tool with the Gem Socket enchantment. */
    public static boolean socketable(Player player, ItemStack tool) {
        if (tool.is(ModRegistries.HYPERCROWN.get())) return true;
        if (tool.isEmpty() || tool.getItem() instanceof com.hooman.hypercrown.item.ForgedWeapon) return false;
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, HypercrownMod.id("gem_socket"));
        var socketEnchant = player.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(key).orElse(null);
        return socketEnchant != null && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(socketEnchant, tool) > 0;
    }

    /** The message key for why this gem can't be socketed into this tool by this player, or null if it can. */
    public static @org.jetbrains.annotations.Nullable String socketRefusal(Player player, ItemStack gemStack, ItemStack tool) {
        if (boundToOther(player, gemStack)) return "message.hypercrown.gem.bound_to_other";
        if (!GemQuality.of(gemStack).socketable()) return "message.hypercrown.gem.dormant";
        // A copy of a gem can't be set anywhere: only the genuine one (looked over first, in case it just hasn't been yet).
        if (player instanceof ServerPlayer owner && owner.getServer() != null && !GemDuplicates.verified(owner.getServer(), gemStack)) {
            GemDuplicates.audit(owner);
            if (!GemDuplicates.verified(owner.getServer(), gemStack)) return "message.hypercrown.gem.not_genuine";
        }
        if (tool.getItem() instanceof com.hooman.hypercrown.item.ForgedWeapon)
            return "message.hypercrown.gem.socket_forged_weapon"; // forged weapons already carry their gem
        if (!tool.is(ModRegistries.HYPERCROWN.get())) {
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, HypercrownMod.id("gem_socket"));
            var socketEnchant = player.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(key).orElse(null);
            if (tool.isEmpty() || socketEnchant == null
                    || net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(socketEnchant, tool) <= 0)
                return "message.hypercrown.gem.socket_requires_enchantment";
        }
        if (tool.is(ModRegistries.HYPERCROWN.get())) {
            // The crown holds one of each gem, in as many sockets as it has (see CrownGems).
            return gemStack.getItem() instanceof CatastropheGemItem item ? com.hooman.hypercrown.crown.CrownGems.refusal(tool, item.gem()) : null;
        }
        if (tool.has(ModRegistries.SOCKETED_CATASTROPHE_GEM.get())) return "message.hypercrown.gem.socket_occupied";
        return null;
    }

    public static void award(ServerPlayer player, String advancementId, String criterion) {
        var advancement = player.getServer().getAdvancements().get(HypercrownMod.id(advancementId));
        if (advancement != null) player.getAdvancements().award(advancement, criterion);
    }

    private static void message(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    public static void requestShake(ServerPlayer player, int ticks, float strength) {
        // A client without the mod's channels can't take it (a fake player's connection goes nowhere either way).
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer) && !player.connection.hasChannel(GemScreenShakePayload.TYPE)) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new GemScreenShakePayload(ticks, strength));
    }

    private static Component gemName(CatastropheGem gem) {
        return Component.translatable("item.hypercrown." + gem.id());
    }

    private static final class Charge {
        private final CatastropheGem gem;
        private final boolean enhanced;
        private final boolean offhand;
        private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        private final Vec3 target;
        private final Vec3 direction;
        private final int duration;
        private int ticksLeft;
        private int visual;

        private Charge(CatastropheGem gem, boolean enhanced, boolean offhand,
                       net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                       Vec3 target, Vec3 direction, int ticksLeft) {
            this.gem = gem;
            this.enhanced = enhanced;
            this.offhand = offhand;
            this.dimension = dimension;
            this.target = target;
            this.direction = direction;
            this.duration = ticksLeft;
            this.ticksLeft = ticksLeft;
        }
    }
}
