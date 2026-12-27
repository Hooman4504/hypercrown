package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.network.FightReportPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Watches each round of a fight with a sparring bot and writes it up ({@link FightReport}). A round runs from the bot
 * being given its player (spawned, or the last round ending) until one of them dies, or {@code /hypercrown bot report}.
 * Then the player is told in chat how it went, with a button for the full report ({@code /fightreport}).
 *
 * <p>What it counts, for each side: hits (melee that did damage) with whether each was a crit, a sprint hit and how
 * charged; swings (a person's swing that hits nothing is a miss); hits taken on a shield and shields broken; the
 * longest run of hits without one back; damage by kind (melee, arrows, explosions, crown moves and the rest) and from
 * falls; items used (golden apples, and whether eaten in reach; pearls, wind charges, rockets, carts, totems); the
 * crown's moves used. Health is sampled twice a second, and how far apart they were every tick.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class FightTracker {
    private FightTracker() {}

    static final class Round {
        final UUID bot, player;
        final FightReport report = new FightReport();
        boolean playerShield, botShield;
        Round(UUID bot, UUID player) { this.bot = bot; this.player = player; }

        /** 0 for the player's side, 1 for the bot's, -1 for neither. */
        int side(@Nullable Entity entity) {
            if (entity == null) return -1;
            return entity.getUUID().equals(player) ? 0 : entity.getUUID().equals(bot) ? 1 : -1;
        }
    }

    private record Pending(long tick, float charge, boolean sprinting) {}
    private record Blast(long tick, @Nullable UUID by) {}

    private static final List<Round> ROUNDS = new ArrayList<>();
    private static final Map<UUID, FightReport> LAST = new HashMap<>();
    private static final Map<UUID, Pending> SWINGS = new HashMap<>();
    private static final Map<UUID, Long> CRITS = new HashMap<>();
    private static final Map<Integer, Blast> BLASTS = new HashMap<>();

    /** The last report of a fight this player (or bot) was in. */
    public static @Nullable FightReport last(UUID id) { return LAST.get(id); }

    /** The round this bot is in, if any. */
    static @Nullable Round round(SparringBot bot) {
        for (Round round : ROUNDS) if (round.bot.equals(bot.getUUID())) return round;
        return null;
    }

    /** A new round for this bot against its player (a player only: a bot fighting a creature keeps no report). */
    static void begin(SparringBot bot, @Nullable Entity target) {
        Round old = round(bot);
        if (old != null) ROUNDS.remove(old);
        if (!(target instanceof Player player)) return;
        Round round = new Round(bot.getUUID(), player.getUUID());
        round.report.you.name = player.getGameProfile().getName();
        round.report.them.name = bot.getGameProfile().getName();
        ROUNDS.add(round);
    }

    /**
     * Ends the bot's round: {@code outcome} is the player's ({@link FightReport#WON}, LOST or ENDED), {@code cause} how it
     * ended. The player is told; a round in which nothing happened is dropped quietly when merely ended.
     */
    static @Nullable FightReport end(SparringBot bot, int outcome, Component cause) {
        Round round = round(bot);
        if (round == null) return null;
        ROUNDS.remove(round);
        FightReport r = round.report;
        // Ended (not won or lost) almost before it began: nothing worth a report.
        if (outcome == FightReport.ENDED && r.ticks < 100 && r.you.hits + r.them.hits < 3) return null;
        r.outcome = outcome;
        r.cause = cause.getString();
        sample(bot.getServer(), round, true);
        LAST.put(round.player, r);
        LAST.put(round.bot, r);
        ServerPlayer player = bot.getServer().getPlayerList().getPlayer(round.player);
        if (player != null && !(player instanceof SparringBot)) summary(player, r);
        return r;
    }

    private static void summary(ServerPlayer player, FightReport r) {
        String key = r.outcome == FightReport.WON ? "won" : r.outcome == FightReport.LOST ? "lost" : "ended";
        player.sendSystemMessage(Component.literal("⚔ ").append(Component.translatable("chat.hypercrown.fight." + key, r.them.name, FightReport.time(r.ticks)))
                .withStyle(r.outcome == FightReport.WON ? ChatFormatting.GREEN : r.outcome == FightReport.LOST ? ChatFormatting.RED : ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("chat.hypercrown.fight.numbers", r.you.hits, String.format("%.1f", r.you.damage), r.you.crits,
                r.them.name, r.them.hits, String.format("%.1f", r.them.damage), r.them.crits).withStyle(ChatFormatting.GRAY));
        List<FightReport.Advice> tips = r.tips();
        Component report = Component.translatable("chat.hypercrown.fight.report").withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/fightreport"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.hypercrown.fight.report_tip"))));
        player.sendSystemMessage(Component.literal(" ").append(tips.isEmpty() ? Component.empty() : tips.get(0).text().copy().withStyle(tips.get(0).good() ? ChatFormatting.GREEN : ChatFormatting.YELLOW))
                .append(" ").append(report));
    }

    /** {@code /fightreport}: the last report, on the player's screen. */
    public static boolean show(ServerPlayer player) {
        FightReport r = LAST.get(player.getUUID());
        if (r == null) return false;
        PacketDistributor.sendToPlayer(player, new FightReportPayload(r.save()));
        return true;
    }

    // ------------------------------------------------------------------ what happens in a round

    private static void mark(Round round, int side, int kind, MinecraftServer server) {
        if (round.report.marks.size() < 2000) round.report.marks.add(new FightReport.Mark(round.report.ticks, side, kind));
    }

    /** A swing of a person's arm (from their game), hit or miss; a bot's swings are its hits. */
    public static void swing(ServerPlayer player) {
        for (Round round : ROUNDS) {
            int side = round.side(player);
            if (side >= 0) round.report.side(side).swings++;
        }
    }

    /** One of the crown's moves used (pressed and taken: it started its cooldown, or did its thing). */
    public static void move(ServerPlayer player, Ability ability) {
        for (Round round : ROUNDS) {
            int side = round.side(player);
            if (side < 0) continue;
            round.report.side(side).moves.merge(ability.langKey(), 1, Integer::sum);
            mark(round, side, FightReport.MOVE, player.getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        if (ROUNDS.isEmpty() || event.isCanceled() || event.getEntity().level().isClientSide) return;
        Player attacker = event.getEntity();
        for (Round round : ROUNDS) {
            int side = round.side(attacker);
            if (side < 0) continue;
            round.report.side(side).attacks++;
            if (attacker instanceof SparringBot) round.report.side(side).swings++;
        }
        SWINGS.put(attacker.getUUID(), new Pending(attacker.level().getGameTime(), attacker.getAttackStrengthScale(0.5f), attacker.isSprinting()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCrit(CriticalHitEvent event) {
        if (event.isCriticalHit() && !event.getEntity().level().isClientSide) CRITS.put(event.getEntity().getUUID(), event.getEntity().level().getGameTime());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onShield(LivingShieldBlockEvent event) {
        if (ROUNDS.isEmpty() || !event.getBlocked() || event.getEntity().level().isClientSide) return;
        LivingEntity victim = event.getEntity();
        Entity attacker = event.getDamageSource().getEntity();
        for (Round round : ROUNDS) {
            int side = round.side(victim);
            if (side < 0 || round.side(attacker) != 1 - side) continue;
            round.report.side(side).blocked++;
            mark(round, side, FightReport.BLOCK, victim.getServer());
        }
    }

    /** Who an explosion hurts, and whose it was, so its damage is put down as an explosion and to the right side. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlast(ExplosionEvent.Detonate event) {
        if (ROUNDS.isEmpty() || event.getLevel().isClientSide) return;
        Entity direct = event.getExplosion().getDirectSourceEntity();
        UUID by = BotCarts.owner(direct);
        if (by == null && event.getExplosion().getIndirectSourceEntity() != null) by = event.getExplosion().getIndirectSourceEntity().getUUID();
        long now = event.getLevel().getGameTime();
        for (Entity entity : event.getAffectedEntities()) BLASTS.put(entity.getId(), new Blast(now, by));
        if (direct instanceof MinecartTNT) for (Round round : ROUNDS) {
            if (by == null) continue;
            int side = by.equals(round.player) ? 0 : by.equals(round.bot) ? 1 : -1;
            if (side >= 0) mark(round, side, FightReport.BLAST, event.getLevel().getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Post event) {
        if (ROUNDS.isEmpty() || event.getEntity().level().isClientSide) return;
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        float damage = event.getNewDamage();
        if (damage <= 0) return;
        long now = victim.level().getGameTime();
        Blast blast = BLASTS.get(victim.getId());
        boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION) || (blast != null && blast.tick() == now);
        UUID attacker = blast != null && blast.tick() == now && blast.by() != null ? blast.by()
                : source.getEntity() != null ? source.getEntity().getUUID() : null;
        for (Round round : ROUNDS) {
            int vs = round.side(victim);
            if (vs < 0) continue;
            FightReport.Side hurt = round.report.side(vs);
            if (source.is(DamageTypeTags.IS_FALL)) {
                hurt.fall += damage;
                continue;
            }
            int as = attacker == null ? -1 : attacker.equals(round.player) ? 0 : attacker.equals(round.bot) ? 1 : -1;
            if (as != 1 - vs) continue;
            FightReport.Side by = round.report.side(as);
            by.damage += damage;
            boolean melee = !explosion && source.getDirectEntity() != null && source.getDirectEntity().getUUID().equals(attacker)
                    && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK));
            if (explosion) {
                by.blast += damage;
            } else if (melee) {
                by.melee += damage;
                by.hits++;
                Long crit = CRITS.get(attacker);
                boolean critical = crit != null && crit == now;
                if (critical) by.crits++;
                Pending swing = SWINGS.get(attacker);
                if (swing != null && swing.tick() == now) {
                    by.chargeSum += swing.charge();
                    if (swing.charge() >= 0.9f) by.fullHits++;
                    if (swing.sprinting()) by.sprintHits++;
                }
                by.combo++;
                by.longestCombo = Math.max(by.longestCombo, by.combo);
                hurt.combo = 0;
                mark(round, as, critical ? FightReport.CRIT : FightReport.HIT, victim.getServer());
            } else if (source.is(DamageTypeTags.IS_PROJECTILE)) {
                by.ranged += damage;
                mark(round, as, FightReport.HIT, victim.getServer());
            } else {
                by.other += damage;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTotem(LivingUseTotemEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide) return;
        for (Round round : ROUNDS) {
            int side = round.side(event.getEntity());
            if (side < 0) continue;
            round.report.side(side).totems++;
            mark(round, side, FightReport.TOTEM, event.getEntity().getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEaten(LivingEntityUseItemEvent.Finish event) {
        if (ROUNDS.isEmpty() || !(event.getItem().is(Items.GOLDEN_APPLE) || event.getItem().is(Items.ENCHANTED_GOLDEN_APPLE))) return;
        LivingEntity eater = event.getEntity();
        if (eater.level().isClientSide || eater.getServer() == null) return;
        for (Round round : ROUNDS) {
            int side = round.side(eater);
            if (side < 0) continue;
            FightReport.Side s = round.report.side(side);
            s.gapples++;
            Entity other = other(eater.getServer(), round, side);
            if (other != null && other.level() == eater.level() && other.distanceTo(eater) <= 4) s.ateInReach++;
            mark(round, side, FightReport.ITEM, eater.getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (ROUNDS.isEmpty() || event.isCanceled() || event.getLevel().isClientSide) return;
        var stack = event.getItemStack();
        for (Round round : ROUNDS) {
            int side = round.side(event.getEntity());
            if (side < 0) continue;
            FightReport.Side s = round.report.side(side);
            if (stack.is(Items.ENDER_PEARL) && !event.getEntity().getCooldowns().isOnCooldown(Items.ENDER_PEARL)) s.pearls++;
            else if (stack.is(Items.WIND_CHARGE) && !event.getEntity().getCooldowns().isOnCooldown(Items.WIND_CHARGE)) s.windCharges++;
            else if (stack.is(Items.FIREWORK_ROCKET) && event.getEntity().isFallFlying()) s.rockets++;
            else continue;
            mark(round, side, FightReport.ITEM, event.getEntity().getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseOn(PlayerInteractEvent.RightClickBlock event) {
        if (ROUNDS.isEmpty() || event.isCanceled() || event.getLevel().isClientSide || !event.getItemStack().is(Items.TNT_MINECART)) return;
        for (Round round : ROUNDS) {
            int side = round.side(event.getEntity());
            if (side >= 0) round.report.side(side).carts++;
        }
    }

    // ------------------------------------------------------------------ every tick

    private static @Nullable Entity other(MinecraftServer server, Round round, int side) {
        return entity(server, side == 0 ? round.bot : round.player);
    }

    private static @Nullable LivingEntity entity(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) return player;
        for (SparringBot bot : SparringBots.all()) if (bot.getUUID().equals(id)) return bot;
        return null;
    }

    private static void sample(MinecraftServer server, Round round, boolean force) {
        LivingEntity player = entity(server, round.player), bot = entity(server, round.bot);
        FightReport r = round.report;
        if (player == null || bot == null) return;
        if (!force && r.ticks % 10 != 0) return;
        r.maxYou = player.getMaxHealth();
        r.maxThem = bot.getMaxHealth();
        if (r.health.size() >= 1200) { // ten minutes: thin it out
            List<FightReport.Sample> kept = new ArrayList<>();
            for (int i = 0; i < r.health.size(); i += 2) kept.add(r.health.get(i));
            r.health.clear();
            r.health.addAll(kept);
        }
        r.health.add(new FightReport.Sample(r.ticks, Math.max(0, player.getHealth()), Math.max(0, bot.getHealth())));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (ROUNDS.isEmpty()) {
            if (!BLASTS.isEmpty()) BLASTS.clear();
            return;
        }
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        BLASTS.values().removeIf(b -> now - b.tick() > 2);
        for (Round round : List.copyOf(ROUNDS)) {
            LivingEntity player = entity(server, round.player), bot = entity(server, round.bot);
            if (player == null || bot == null || !player.isAlive() || !bot.isAlive() || player.level() != bot.level()) continue;
            FightReport r = round.report;
            sample(server, round, false);
            r.ticks++;
            double dist = player.distanceTo(bot);
            if (dist <= 3.5) r.close++;
            else if (dist <= 8) r.mid++;
            else r.far++;
            // A shield put on cooldown: an axe broke it.
            boolean playerShield = player instanceof Player p && p.getCooldowns().isOnCooldown(Items.SHIELD);
            boolean botShield = bot instanceof Player p && p.getCooldowns().isOnCooldown(Items.SHIELD);
            if (playerShield && !round.playerShield) r.them.shieldsBroken++;
            if (botShield && !round.botShield) r.you.shieldsBroken++;
            round.playerShield = playerShield;
            round.botShield = botShield;
        }
    }
}
