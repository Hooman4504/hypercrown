package com.hooman.hypercrown.soul;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.omen.Omen;
import com.hooman.hypercrown.omen.OmenData;
import com.hooman.hypercrown.omen.Omens;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Soul shards: a player killed by another player leaves a shard of themselves (at most once every
 * {@code cooldownMinutes}, so a friend can't farm them). A shard is a connection to its owner, and has four uses:
 *
 * <ul>
 * <li><b>Whisper</b> (use): for 30 seconds, feel which way its owner is and how far. They feel it too. A shard has
 * {@code whispers} of these, then crumbles.</li>
 * <li><b>Siphon</b> (sneak-use): take one of its owner's hearts for {@code siphonMinutes} real minutes. Uses the shard.</li>
 * <li><b>Mend</b> (anvil): with a gem, restores one quality tier for {@code repairLevels} levels. Uses the shard.</li>
 * <li><b>Reclaim</b> (use your own): take yourself back: ends any siphon draining you (the taker loses the hearts
 * too) and restores one tier of your
 * most worn gem. Uses the shard.</li>
 * </ul>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class SoulShards {
    private SoulShards() {}

    public static final int WHISPER_TICKS = 30 * 20;
    private static final ResourceLocation SIPHON = HypercrownMod.id("siphon");
    /** Who is listening for whom, and until when (overworld game time). */
    private record Whisper(UUID target, String name, long until) {}
    private static final Map<UUID, Whisper> WHISPERS = new HashMap<>();

    private static long now() { return System.currentTimeMillis(); }

    // ------------------------------------------------------------------ dropping

    /**
     * The shard {@code victim} leaves for being killed by {@code killer}, or empty: only for a kill by another player,
     * and at most once per cooldown (any number during a Soul Harvest). Starts the cooldown when one is given.
     */
    public static ItemStack shardFor(MinecraftServer server, Player victim, @Nullable Player killer) {
        if (!HypercrownConfig.SOUL_SHARDS.get() || killer == null || killer == victim || killer.getUUID().equals(victim.getUUID())) return ItemStack.EMPTY;
        OmenData data = OmenData.get(server);
        boolean harvest = Omens.active(server, Omen.SOUL_HARVEST);
        if (!harvest && data.soulCooldownUntil(victim.getUUID()) > now()) return ItemStack.EMPTY;
        data.setSoulCooldown(victim.getUUID(), now() + HypercrownConfig.SOUL_COOLDOWN_MINUTES.get() * 60_000L);
        int whispers = HypercrownConfig.SOUL_WHISPERS.get() + (harvest ? 2 : 0);
        return SoulShardItem.of(new CrownOwner(victim.getUUID(), victim.getGameProfile().getName()), whispers);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        Player killer = event.getSource().getEntity() instanceof Player p ? p
                : victim.getKillCredit() instanceof Player p ? p : null;
        if (killer instanceof com.hooman.hypercrown.bot.SparringBot) killer = null; // practice: no shard
        ItemStack shard = shardFor(victim.getServer(), victim, killer);
        if (shard.isEmpty()) return;
        ItemEntity item = new ItemEntity(victim.level(), victim.getX(), victim.getY() + 0.5, victim.getZ(), shard);
        item.setDefaultPickUpDelay();
        event.getDrops().add(item);
    }

    // ------------------------------------------------------------------ using

    /** Right-click: whisper, siphon (sneaking) or reclaim (your own). Returns whether anything happened. */
    public static boolean use(ServerPlayer player, ItemStack stack, boolean sneaking) {
        CrownOwner owner = SoulShardItem.owner(stack);
        if (owner == null) return false;
        if (owner.id().equals(player.getUUID())) return reclaim(player, stack);
        return sneaking ? siphon(player, stack, owner) : whisper(player, stack, owner);
    }

    private static boolean whisper(ServerPlayer player, ItemStack stack, CrownOwner owner) {
        ServerPlayer target = player.getServer().getPlayerList().getPlayer(owner.id());
        if (target == null) {
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.absent", owner.name()), true);
            return false;
        }
        long now = player.getServer().overworld().getGameTime();
        WHISPERS.put(player.getUUID(), new Whisper(owner.id(), owner.name(), now + WHISPER_TICKS));
        int left = SoulShardItem.whispers(stack) - 1;
        if (left <= 0) {
            stack.shrink(1);
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.crumbled", owner.name()).withStyle(ChatFormatting.GRAY), false);
        } else stack.set(com.hooman.hypercrown.registry.ModRegistries.SOUL_WHISPERS.get(), left);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.SCULK_CLICKING, SoundSource.PLAYERS, 1f, 0.6f);
        // The owner feels it: tracking is never silent.
        target.displayClientMessage(Component.translatable("message.hypercrown.soul.watched").withStyle(ChatFormatting.DARK_AQUA), true);
        target.playNotifySound(SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 0.35f, 1.8f);
        return true;
    }

    private static boolean siphon(ServerPlayer player, ItemStack stack, CrownOwner owner) {
        OmenData data = OmenData.get(player.getServer());
        long now = now();
        double cap = HypercrownConfig.SOUL_SIPHON_MAX_HEARTS.get() * 2.0;
        if (cap <= 0) return false;
        if (data.siphoned(player.getUUID(), now) + 2 > cap + 1e-6) {
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.siphon_full"), true);
            return false;
        }
        if (data.siphoned(owner.id(), now) - 2 < -cap - 1e-6) {
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.siphon_empty", owner.name()), true);
            return false;
        }
        long until = now + HypercrownConfig.SOUL_SIPHON_MINUTES.get() * 60_000L;
        // Tied together: when its owner takes their soul back, the heart goes back from the one who took it too.
        data.addSiphon(player.getUUID(), new OmenData.Siphon(2, until, owner.id()));
        data.addSiphon(owner.id(), new OmenData.Siphon(-2, until, player.getUUID()));
        stack.shrink(1);
        player.displayClientMessage(Component.translatable("message.hypercrown.soul.siphoned", owner.name(), HypercrownConfig.SOUL_SIPHON_MINUTES.get())
                .withStyle(ChatFormatting.DARK_RED), false);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2f, 0.8f);
        ServerPlayer target = player.getServer().getPlayerList().getPlayer(owner.id());
        if (target != null) {
            target.displayClientMessage(Component.translatable("message.hypercrown.soul.siphoned_from", player.getDisplayName()).withStyle(ChatFormatting.RED), false);
            target.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.5f);
            applySiphon(target);
        }
        applySiphon(player);
        return true;
    }

    /**
     * Your own shard: ends siphons draining you (and the hearts whoever took them got from you go too) and restores one
     * tier of your most worn bound gem.
     */
    private static boolean reclaim(ServerPlayer player, ItemStack stack) {
        OmenData data = OmenData.get(player.getServer());
        boolean freed = data.clearLosses(player.getUUID());
        for (java.util.UUID taker : data.endGainsFrom(player.getUUID())) {
            freed = true;
            ServerPlayer online = player.getServer().getPlayerList().getPlayer(taker);
            if (online == null && player.serverLevel().getPlayerByUUID(taker) instanceof ServerPlayer here) online = here;
            if (online != null) applySiphon(online);
        }
        ItemStack worst = null;
        for (var list : List.of(player.getInventory().items, player.getInventory().offhand))
            for (ItemStack gem : list)
                if (gem.getItem() instanceof CatastropheGemItem && GemBinding.ownedBy(gem, player) && GemQuality.of(gem) != GemQuality.PRISTINE
                        && (worst == null || GemQuality.of(gem).tier() < GemQuality.of(worst).tier())) worst = gem;
        if (worst != null) GemQuality.set(worst, GemQuality.byTier(GemQuality.of(worst).tier() + 1));
        if (!freed && worst == null) {
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.reclaim_nothing"), true);
            return false;
        }
        stack.shrink(1);
        applySiphon(player);
        player.displayClientMessage(Component.translatable(worst != null ? "message.hypercrown.soul.reclaimed_gem" : "message.hypercrown.soul.reclaimed",
                worst == null ? "" : worst.getHoverName()).withStyle(ChatFormatting.AQUA), false);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.5f, 1f);
        return true;
    }

    // ------------------------------------------------------------------ over time

    /** Sets the player's max health from their siphons: + for hearts taken, - for hearts lost. */
    public static void applySiphon(ServerPlayer player) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        double amount = OmenData.get(player.getServer()).siphoned(player.getUUID(), now());
        AttributeModifier existing = health.getModifier(SIPHON);
        if (amount == 0) {
            if (existing != null) health.removeModifier(SIPHON);
        } else if (existing == null || existing.amount() != amount) {
            health.addOrUpdateTransientModifier(new AttributeModifier(SIPHON, amount, AttributeModifier.Operation.ADD_VALUE));
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 == 0) applySiphon(player);
        if (player.tickCount % 5 != 0) return;
        Whisper whisper = WHISPERS.get(player.getUUID());
        if (whisper == null) return;
        long now = player.getServer().overworld().getGameTime();
        ServerPlayer target = player.getServer().getPlayerList().getPlayer(whisper.target());
        if (now > whisper.until() || target == null) {
            WHISPERS.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("message.hypercrown.soul.fades", whisper.name()).withStyle(ChatFormatting.GRAY), true);
            return;
        }
        player.displayClientMessage(direction(player, target), true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WHISPERS.remove(event.getEntity().getUUID());
    }

    /** "◀ Steve · 240 blocks", the arrow turned the way they lie from where you face; or which dimension they are in. */
    public static Component direction(Player from, Player to) {
        if (from.level() != to.level())
            return Component.translatable("message.hypercrown.soul.elsewhere", to.getDisplayName(), dimension(to)).withStyle(ChatFormatting.DARK_AQUA);
        Vec3 d = to.position().subtract(from.position());
        double bearing = Math.toDegrees(Math.atan2(-d.x, d.z)); // the yaw that would face them
        double relative = net.minecraft.util.Mth.wrapDegrees(bearing - from.getYRot());
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        String arrow = arrows[Math.floorMod((int) Math.round(relative / 45.0), 8)];
        long distance = Math.round(d.horizontalDistance() / 10.0) * 10;
        return Component.translatable("message.hypercrown.soul.direction", arrow, to.getDisplayName(), Math.max(10, distance)).withStyle(ChatFormatting.AQUA);
    }

    private static Component dimension(Player player) {
        ResourceLocation id = player.level().dimension().location();
        if (com.hooman.hypercrown.pocket.PocketDimension.is(player.level())) return Component.translatable("contest.hypercrown.dim.pocket");
        return id.getNamespace().equals("minecraft") && List.of("overworld", "the_nether", "the_end").contains(id.getPath())
                ? Component.translatable("contest.hypercrown.dim." + id.getPath()) : Component.literal(id.toString());
    }

    // ------------------------------------------------------------------ mending

    /** Whether {@code shard} can mend a gem for {@code player}: another player's shard (anyone's, when there is no player). */
    public static boolean mends(ItemStack shard, @Nullable Player player) {
        CrownOwner owner = SoulShardItem.owner(shard);
        return shard.getItem() instanceof SoulShardItem && owner != null && (player == null || !owner.id().equals(player.getUUID()));
    }

    /** For game tests: whom a player is listening for, or null. */
    public static @Nullable UUID listeningFor(Player player) {
        Whisper whisper = WHISPERS.get(player.getUUID());
        return whisper == null ? null : whisper.target();
    }
}
