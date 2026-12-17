package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.dev.DeveloperToolService;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

import java.util.Collection;

/** Boss tracking, the one-time awakening ritual, death handling, admin command. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownLifecycleEvents {
    /** How long after an announced ritual's wait is over its player has to finish it, in ticks. */
    public static final int RITUAL_CLAIM_TICKS = 5 * 60 * 20;
    /** Announced rituals in progress, by player: when the wait ends and when the chance to finish runs out (overworld time). */
    private static final java.util.Map<java.util.UUID, long[]> ANNOUNCED = new java.util.HashMap<>();

    /** Where an announced ritual stands for a player. */
    public enum RitualGate { OPEN, ANNOUNCED, WAITING }

    /**
     * The boss-credit rule: a player in the boss's dimension, within {@code bossCreditRadius} blocks of it when it
     * dies. Everyone there is credited, whoever struck the last blow, so a group can earn the ritual together.
     */
    public static boolean earnsBossCredit(net.minecraft.world.phys.Vec3 player, net.minecraft.world.phys.Vec3 boss) {
        double radius = HypercrownConfig.BOSS_CREDIT_RADIUS.get();
        return player.distanceToSqr(boss) <= radius * radius;
    }

    /**
     * With {@code ritualAnnounceSeconds} above 0, the ritual takes two uses: the first is ANNOUNCED and starts the wait,
     * uses during the wait are WAITING, and one after it (within {@link #RITUAL_CLAIM_TICKS}) is OPEN. Otherwise always OPEN.
     */
    public static RitualGate ritualGate(java.util.UUID player, long now) {
        int wait = HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.get() * 20;
        if (wait <= 0) {
            ANNOUNCED.remove(player);
            return RitualGate.OPEN;
        }
        long[] window = ANNOUNCED.get(player);
        if (window == null || now > window[1]) {
            ANNOUNCED.put(player, new long[]{now + wait, now + wait + RITUAL_CLAIM_TICKS});
            return RitualGate.ANNOUNCED;
        }
        if (now < window[0]) return RitualGate.WAITING;
        ANNOUNCED.remove(player);
        return RitualGate.OPEN;
    }

    /** Ticks left in a player's announced wait, or 0. */
    public static long ritualWait(java.util.UUID player, long now) {
        long[] window = ANNOUNCED.get(player);
        return window == null ? 0 : Math.max(0, window[0] - now);
    }

    /** Credits every player near enough when the dragon dies (see {@link #earnsBossCredit}); only asked for with ritualRequiresDragonKill. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) return;
        EntityType<?> t = dead.getType();
        if (t != EntityType.ENDER_DRAGON) return;
        for (ServerPlayer sp : level.players()) {
            if (!earnsBossCredit(sp.position(), dead.position())) continue;
            CrownHelper.data(sp).killedDragon = true;
            if (HypercrownConfig.RITUAL_NEEDS_DRAGON_KILL.get())
                sp.displayClientMessage(Component.translatable("message.hypercrown.boss_credit", dead.getDisplayName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        }
    }

    /** The drops an Apex Core is fused from: the Elder Guardian's and the Warden's, when a player brought them down. */
    @SubscribeEvent
    public static void onBossDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!event.isRecentlyHit() || dead.level().isClientSide) return;
        net.minecraft.world.item.Item drop = dead.getType() == EntityType.ELDER_GUARDIAN ? ModRegistries.ABYSSAL_EYE.get()
                : dead.getType() == EntityType.WARDEN ? ModRegistries.SCULK_HEART.get() : null;
        if (drop == null) return;
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.5, dead.getZ(), new ItemStack(drop));
        item.setDefaultPickUpDelay();
        item.setGlowingTag(true);
        event.getDrops().add(item);
    }

    /** What the awakening asks of this player and this crown, each line marked met or not. */
    private static void reportRitual(ServerPlayer sp, ItemStack crown) {
        CrownPlayerData d = CrownHelper.data(sp);
        CrownWorldData world = CrownWorldData.get(sp.getServer());
        sp.displayClientMessage(Component.translatable("message.hypercrown.ritual.report.title").withStyle(ChatFormatting.GOLD), false);
        if (!HypercrownConfig.CROWN_ENABLED.get()) requirement(sp, false, Component.translatable("message.hypercrown.ritual.disabled"));
        if (world.crownsForged() >= HypercrownConfig.MAX_CROWNS.get())
            requirement(sp, false, Component.translatable("message.hypercrown.ritual.already_forged"));
        int gems = HypercrownConfig.AWAKEN_GEMS.get(), set = com.hooman.hypercrown.crown.CrownGems.count(crown);
        if (gems > 0) requirement(sp, set >= gems, Component.translatable("message.hypercrown.ritual.report.gems", gems, set));
        if (HypercrownConfig.RITUAL_NEEDS_DRAGON_KILL.get())
            requirement(sp, d.killedDragon, Component.translatable("message.hypercrown.ritual.report.boss", EntityType.ENDER_DRAGON.getDescription(),
                    HypercrownConfig.BOSS_CREDIT_RADIUS.get()));
        int xp = HypercrownConfig.RITUAL_XP_LEVELS.get();
        if (xp > 0) requirement(sp, sp.isCreative() || sp.experienceLevel >= xp, Component.translatable("message.hypercrown.ritual.report.xp", xp, sp.experienceLevel));
        requirement(sp, sp.level().dimension() == Level.END, Component.translatable("message.hypercrown.ritual.report.egg"));
        int announce = HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.get();
        if (announce > 0) sp.displayClientMessage(Component.translatable("message.hypercrown.ritual.report.announced", announce).withStyle(ChatFormatting.GRAY), false);
        sp.displayClientMessage(Component.translatable("message.hypercrown.ritual.report.cost").withStyle(ChatFormatting.GRAY), false);
    }

    private static void requirement(ServerPlayer sp, boolean met, Component text) {
        sp.displayClientMessage(Component.literal(met ? "✔ " : "✘ ").append(text).withStyle(met ? ChatFormatting.GREEN : ChatFormatting.RED), false);
    }

    /**
     * The awakening: use a crafted Hypercrown on the Dragon Egg in the End, from the hand, or with an empty hand while
     * wearing it. The same crown, with its gems and its looks, becomes the world's one awakened crown.
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!level.getBlockState(pos).is(Blocks.DRAGON_EGG)) return;
        ItemStack held = event.getItemStack();
        ItemStack worn = event.getEntity().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        ItemStack crown;
        if (held.is(ModRegistries.HYPERCROWN.get()) && !com.hooman.hypercrown.crown.CrownGems.awakened(held)) crown = held;
        else if (held.isEmpty() && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && worn.is(ModRegistries.HYPERCROWN.get())
                && !com.hooman.hypercrown.crown.CrownGems.awakened(worn)) crown = worn;
        else return;
        event.setCanceled(true); // stop the egg teleporting
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(level instanceof ServerLevel sl) || !(event.getEntity() instanceof ServerPlayer sp)) return;

        CrownPlayerData d = CrownHelper.data(sp);
        CrownWorldData world = CrownWorldData.get(sp.getServer());
        int xp = HypercrownConfig.RITUAL_XP_LEVELS.get();
        boolean ready = HypercrownConfig.CROWN_ENABLED.get() && level.dimension() == Level.END
                && com.hooman.hypercrown.crown.CrownGems.count(crown) >= HypercrownConfig.AWAKEN_GEMS.get()
                && (d.killedDragon || !HypercrownConfig.RITUAL_NEEDS_DRAGON_KILL.get())
                && (sp.isCreative() || sp.experienceLevel >= xp)
                && world.crownsForged() < HypercrownConfig.MAX_CROWNS.get();
        if (!ready) {
            reportRitual(sp, crown);
            return;
        }

        // Every requirement is met. An announced ritual tells the server first and makes its player wait.
        long now = sp.getServer().overworld().getGameTime();
        if (!sp.isCreative()) switch (ritualGate(sp.getUUID(), now)) {
            case ANNOUNCED -> {
                int seconds = HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.get();
                sp.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.ritual.announced",
                        sp.getDisplayName(), seconds).withStyle(ChatFormatting.GOLD), false);
                sl.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 3f, 0.6f);
                return;
            }
            case WAITING -> {
                fail(sp, Component.translatable("message.hypercrown.ritual.waiting", (ritualWait(sp.getUUID(), now) + 19) / 20));
                return;
            }
            case OPEN -> {}
        }

        // --- The sacrifice ---
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);   // Dragon Egg consumed
        DragonEggTracker.consumed(sl.getServer());
        if (!sp.isCreative()) {
            sp.giveExperienceLevels(-xp);
            sp.setHealth(1.0f);
            sp.getFoodData().setFoodLevel(1);
            sp.getFoodData().setSaturation(0f);
        }
        java.util.UUID crownId = java.util.UUID.randomUUID();
        crown.set(ModRegistries.OWNER.get(), new CrownOwner(sp.getUUID(), sp.getGameProfile().getName()));
        crown.set(ModRegistries.CROWN_ID.get(), crownId);
        boolean uncountedTest = sp.isCreative() && !HypercrownConfig.CREATIVE_RITUAL_COUNTS.get();
        if (uncountedTest) {
            world.recordUncountedForge(sp.getUUID(), crownId);
            sp.displayClientMessage(Component.translatable("message.hypercrown.ritual.creative_test")
                    .withStyle(ChatFormatting.YELLOW), false);
        } else {
            world.recordForge(sp.getUUID(), crownId);
        }
        sp.displayClientMessage(Component.translatable("message.hypercrown.ritual.awakened").withStyle(ChatFormatting.LIGHT_PURPLE), false);
        com.hooman.hypercrown.ability.ActiveAbilities.award(sp, "awakened");
        ModNetwork.syncTo(sp);

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
        if (bolt != null) { bolt.moveTo(Vec3.atBottomCenterOf(pos)); bolt.setVisualOnly(true); sl.addFreshEntity(bolt); }
        Vec3 heart = Vec3.atCenterOf(pos).add(0, 0.5, 0);
        sl.sendParticles(ParticleTypes.FLASH, heart.x, heart.y, heart.z, 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, heart.x, heart.y, heart.z, 220, 1, 1.5, 1, 0.42);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, heart.x, heart.y, heart.z, 180, 0.9, 1.1, 0.9, 0.12);
        sl.sendParticles(ParticleTypes.END_ROD, heart.x, heart.y, heart.z, 120, 0.75, 1.4, 0.75, 0.1);
        DustParticleOptions gold = new DustParticleOptions(new Vector3f(1.0f, 0.8f, 0.22f), 1.4f);
        DustParticleOptions violet = new DustParticleOptions(new Vector3f(0.64f, 0.25f, 1.0f), 1.2f);
        sl.sendParticles(gold, heart.x, heart.y, heart.z, 150, 0.8, 0.9, 0.8, 0.04);
        sl.sendParticles(violet, heart.x, heart.y, heart.z, 100, 0.7, 1.1, 0.7, 0.03);
        for (int i = 0; i < 48; i++) {
            double angle = i * (Math.PI * 2 / 48);
            double radius = 1.2 + 0.18 * Math.sin(angle * 5);
            double x = heart.x + Math.cos(angle) * radius;
            double z = heart.z + Math.sin(angle) * radius;
            sl.sendParticles(i % 2 == 0 ? gold : violet, x, pos.getY() + 0.15, z, 1, 0, 0.025, 0, 0);
        }
        sl.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 2f, 1f);
        if (!uncountedTest) sp.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.hypercrown.forged", sp.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
    }

    private static void fail(ServerPlayer sp, Component msg) {
        sp.displayClientMessage(msg.copy().withStyle(ChatFormatting.RED), false);
    }

    /** keepOnDeath: pull the crown out of the death drops and return it on respawn. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (CrownContest.active()) { CrownContest.onDrops(event); return; }
        CrownPlayerData d = CrownHelper.data(sp);
        event.getDrops().removeIf(ie -> {
            if (!ie.getItem().is(ModRegistries.HYPERCROWN.get())) return false;
            if (HypercrownConfig.KEEP_ON_DEATH.get()) {
                d.pendingReturn.add(ie.getItem().copy());
                return true;
            }
            if (HypercrownConfig.ALLOW_TRANSFER.get() && sp.getKillCredit() instanceof ServerPlayer killer) {
                ie.getItem().set(ModRegistries.OWNER.get(),
                        new CrownOwner(killer.getUUID(), killer.getGameProfile().getName()));
                CrownWorldData.get(sp.getServer()).transferOwnership(killer.getUUID());
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        CrownPlayerData d = CrownHelper.data(sp);
        for (ItemStack s : d.pendingReturn) if (!sp.getInventory().add(s)) sp.drop(s, false);
        d.pendingReturn.clear();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ModNetwork.syncTo(sp);
            DeveloperToolService.syncClient(sp);
            introduce(sp);
        }
    }

    /** Putting a Hypercrown on for the first time plays its title sequence for the wearer. */
    @SubscribeEvent
    public static void onEquip(net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent event) {
        if (event.getSlot() == net.minecraft.world.entity.EquipmentSlot.HEAD && event.getTo().is(ModRegistries.HYPERCROWN.get())
                && event.getEntity() instanceof ServerPlayer sp) introduce(sp);
    }

    /** Plays the Hypercrown's title sequence for a player wearing one who has never seen it. */
    public static void introduce(ServerPlayer sp) {
        if (sp instanceof net.neoforged.neoforge.common.util.FakePlayer || !CrownHelper.isHypercrown(sp) || !CrownHelper.isCrownActive(sp)) return;
        CrownPlayerData data = CrownHelper.data(sp);
        if (data.crownIntroSeen) return;
        data.crownIntroSeen = true;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, com.hooman.hypercrown.network.CrownIntroPayload.INSTANCE);
    }

    /** /hypercrown status | reset (op level 2) */
    /**
     * Builds the Forging Altar's platform with its floor where you stand ({@code pos} is the block you stand in, so the
     * floor replaces the one under it) and makes it the world's altar and spawn.
     */
    private static int placeAltar(net.minecraft.commands.CommandSourceStack source, net.minecraft.core.BlockPos pos) {
        var server = source.getServer();
        if (source.getLevel() != server.overworld()) {
            source.sendFailure(Component.literal("The Forging Altar must be in the Overworld."));
            return 0;
        }
        var altar = com.hooman.hypercrown.block.ForgingAltarBlock.relocate(server, pos.below());
        source.sendSuccess(() -> Component.literal("Built the Forging Altar at " + altar.toShortString() + " and made it the world's spawn."), true);
        return 1;
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").executes(ctx -> {
                    CrownWorldData wd = CrownWorldData.get(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Hypercrowns forged: " + wd.crownsForged()
                            + "/" + HypercrownConfig.MAX_CROWNS.get()), false);
                    return wd.crownsForged();
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    CrownWorldData.get(ctx.getSource().getServer()).reset();
                    ctx.getSource().sendSuccess(() -> Component.literal("Hypercrown forge counter reset."), true);
                    return 1;
                }))
                .then(Commands.literal("weapons").executes(ctx -> {
                    var registry = com.hooman.hypercrown.forge.ForgedWeaponRegistry.get(ctx.getSource().getServer());
                    for (var kind : com.hooman.hypercrown.forge.CrownWeaponKind.values()) {
                        var maker = registry.forger(kind);
                        ctx.getSource().sendSuccess(() -> Component.literal(kind.kindName() + ": " + (maker == null ? "not forged" : "forged by " + maker.name())), false);
                    }
                    return registry.all().size();
                }).then(Commands.literal("release").then(Commands.argument("weapon", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                java.util.Arrays.stream(com.hooman.hypercrown.forge.CrownWeaponKind.values()).map(com.hooman.hypercrown.forge.CrownWeaponKind::id), builder))
                        .executes(ctx -> {
                            String id = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "weapon");
                            var kind = java.util.Arrays.stream(com.hooman.hypercrown.forge.CrownWeaponKind.values()).filter(k -> k.id().equals(id)).findFirst().orElse(null);
                            if (kind == null) {
                                ctx.getSource().sendFailure(Component.literal("Unknown weapon '" + id + "'."));
                                return 0;
                            }
                            boolean released = com.hooman.hypercrown.forge.ForgedWeaponRegistry.get(ctx.getSource().getServer()).release(kind);
                            ctx.getSource().sendSuccess(() -> Component.literal(released ? kind.kindName() + " can be forged again." : kind.kindName() + " was not forged."), true);
                            return released ? 1 : 0;
                        }))))
                .then(Commands.literal("altar").executes(ctx -> {
                    var pos = com.hooman.hypercrown.quest.WeaponQuestData.get(ctx.getSource().getServer()).altar();
                    ctx.getSource().sendSuccess(() -> Component.literal(pos == null ? "The world has no Forging Altar."
                            : "The Forging Altar is at " + pos.toShortString() + "."), false);
                    return pos == null ? 0 : 1;
                }).then(Commands.literal("here").executes(ctx -> placeAltar(ctx.getSource(), net.minecraft.core.BlockPos.containing(ctx.getSource().getPosition()))))
                  .then(Commands.literal("place").then(Commands.argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                        .executes(ctx -> placeAltar(ctx.getSource(), net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(ctx, "pos"))))))
                .then(Commands.literal("resetgemcooldowns")
                        .executes(ctx -> resetGemCooldowns(ctx.getSource(),
                                ctx.getSource().getServer().getPlayerList().getPlayers()))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(ctx -> resetGemCooldowns(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "players")))))
                .then(Commands.literal("dev").executes(ctx -> {
                    DeveloperToolService.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }).then(Commands.literal("reload").executes(ctx -> {
                    DeveloperToolService.handle(ctx.getSource().getPlayerOrException(), "reload", "");
                    return 1;
                }))));
        event.getDispatcher().register(Commands.literal("hc").requires(s -> s.hasPermission(2))
                .then(Commands.literal("dev").executes(ctx -> {
                    DeveloperToolService.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }).then(Commands.literal("reload").executes(ctx -> {
                    DeveloperToolService.handle(ctx.getSource().getPlayerOrException(), "reload", "");
                    return 1;
                }))));
    }

    private static int resetGemCooldowns(CommandSourceStack source, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players)
            player.getData(ModRegistries.PLAYER_DATA.get()).resetGemCooldowns();
        int count = players.size();
        source.sendSuccess(() -> Component.literal("Reset gem cooldowns for " + count + " player(s)."), true);
        return count;
    }
}
