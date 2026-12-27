package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The sparring bots there are, and {@code /hypercrown bot}:
 *
 * <ul>
 * <li>{@code spawn [kit] [gems] [skill]}: a bot a few blocks in front of you that fights you. Kits: {@link BotKit}
 * (all_round by default). Gems: {@code random} (one of the five with a full moveset, the default), {@code none}, or gems
 * joined with {@code +} ({@code apocalyptic_ruby+frost_topaz}; a part of a name is enough: {@code ruby+frost}). Skill:
 * {@link BotSkill} (normal by default).</li>
 * <li>{@code duel [kit] [gems] [skill]}: two bots that fight each other, to watch.</li>
 * <li>{@code remove [all]}: the bots fighting you (or every bot). {@code list}.</li>
 * </ul>
 *
 * Each player sees a bot as a player (its name over its head) but not in the tab list. A bot fighting a player who dies
 * is healed and given its kit again, for the next round; one whose player leaves goes too.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class SparringBots {
    private SparringBots() {}

    private static final List<SparringBot> BOTS = new ArrayList<>();
    /** The gems a random bot may get: those with a full moveset in the crown. */
    private static final List<CatastropheGem> FULL = List.of(CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.FROST_TOPAZ,
            CatastropheGem.VOID_EMERALD, CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.SHADOW_AMETHYST);

    public static List<SparringBot> all() { return List.copyOf(BOTS); }

    public static boolean isBot(@Nullable Entity entity) { return entity instanceof SparringBot; }

    // ------------------------------------------------------------------ in and out of the world

    /** Puts a bot into the world at {@code at}, facing {@code yaw}, fighting {@code target} (if any). */
    public static SparringBot spawn(ServerLevel level, Vec3 at, float yaw, BotSkill skill, BotKit kit, List<CatastropheGem> gems,
                                    @Nullable ServerPlayer copyFrom, @Nullable Entity target) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), freeName());
        SparringBot bot = new SparringBot(level, profile, skill, kit, gems);
        bot.moveTo(at.x, at.y, at.z, yaw, 0);
        ((com.hooman.hypercrown.mixin.ServerPlayerAccessor) bot).hypercrown$setSpawnInvulnerableTime(0); // no respawn protection: it is there to be fought
        bot.setYHeadRot(yaw);
        kit.give(bot, copyFrom, gems);
        bot.setTarget(target);
        // Everyone's game has to know of a player before it can show one: known, but not listed (no tab list entry).
        broadcast(level.getServer(), new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), List.of(bot)));
        level.addNewPlayer(bot);
        BOTS.add(bot);
        return bot;
    }

    /** Takes a bot out of the world (it died, its player left, or it was removed). */
    public static void remove(SparringBot bot) {
        if (bot.gone) return;
        bot.gone = true;
        FightTracker.end(bot, FightReport.ENDED, Component.translatable("chat.hypercrown.fight.removed"));
        bot.brain.stop();
        BOTS.remove(bot);
        if (!bot.isRemoved()) bot.serverLevel().removePlayerImmediately(bot, Entity.RemovalReason.DISCARDED);
        broadcast(bot.getServer(), new ClientboundPlayerInfoRemovePacket(List.of(bot.getUUID())));
    }

    /** A bot has died: whoever it fought, and anyone near, is told how. */
    static void died(SparringBot bot, Component how) {
        Component line = Component.literal("⚔ ").append(how).withStyle(ChatFormatting.GRAY);
        for (ServerPlayer player : bot.getServer().getPlayerList().getPlayers())
            if (player.getUUID().equals(bot.target) || (player.level() == bot.level() && player.distanceToSqr(bot) < 64 * 64))
                player.sendSystemMessage(line);
    }

    private static String freeName() {
        for (int n = 1; ; n++) {
            String name = n == 1 ? "Sparring Bot" : "Sparring Bot " + n;
            if (BOTS.stream().noneMatch(b -> b.getGameProfile().getName().equals(name))) return name;
        }
    }

    private static void broadcast(MinecraftServer server, Packet<?> packet) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) player.connection.send(packet);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (BOTS.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        player.connection.send(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), List.copyOf(BOTS)));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        for (SparringBot bot : all()) if (event.getEntity().getUUID().equals(bot.target)) remove(bot);
    }

    /** Its player died: the round is over, and the bot is made ready for the next. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof SparringBot) return;
        for (SparringBot bot : all()) {
            if (!player.getUUID().equals(bot.target) || !bot.isAlive()) continue;
            FightTracker.end(bot, FightReport.LOST, player.getCombatTracker().getDeathMessage());
            FightTracker.begin(bot, player);
            bot.removeAllEffects();
            bot.setHealth(bot.getMaxHealth());
            bot.setAbsorptionAmount(0);
            List<CatastropheGem> gems = bot.gems;
            var crown = CrownHelper.wornCrown(bot).copy();
            bot.kit.give(bot, bot.kit == BotKit.COPY ? player : null, gems);
            if (!gems.isEmpty()) bot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, crown); // its crown, cooldowns and all
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (SparringBot bot : all()) remove(bot);
        BOTS.clear();
    }

    // ------------------------------------------------------------------ /hypercrown bot

    private static final SuggestionProvider<CommandSourceStack> KITS = (ctx, b) ->
            SharedSuggestionProvider.suggest(java.util.Arrays.stream(BotKit.values()).map(BotKit::id), b);
    private static final SuggestionProvider<CommandSourceStack> SKILLS = (ctx, b) ->
            SharedSuggestionProvider.suggest(java.util.Arrays.stream(BotSkill.values()).map(BotSkill::id), b);
    private static final SuggestionProvider<CommandSourceStack> GEMS = (ctx, b) -> {
        List<String> all = new ArrayList<>(List.of("random", "none"));
        for (CatastropheGem gem : FULL) all.add(gem.id());
        for (CatastropheGem gem : CatastropheGem.values()) if (!FULL.contains(gem)) all.add(gem.id());
        return SharedSuggestionProvider.suggest(all, b);
    };

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("bot")
                        .then(options(Commands.literal("spawn"), false))
                        .then(options(Commands.literal("duel"), true))
                        .then(Commands.literal("remove")
                                .executes(ctx -> removeMine(ctx.getSource()))
                                .then(Commands.literal("all").executes(ctx -> {
                                    int n = BOTS.size();
                                    for (SparringBot bot : all()) remove(bot);
                                    ctx.getSource().sendSuccess(() -> Component.translatable("command.hypercrown.bot.removed", n), true);
                                    return n;
                                })))
                        .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                        .then(Commands.literal("report").executes(ctx -> report(ctx.getSource())))));
        // Anyone: their last fight report.
        event.getDispatcher().register(Commands.literal("fightreport").executes(ctx -> {
            if (FightTracker.show(ctx.getSource().getPlayerOrException())) return 1;
            ctx.getSource().sendFailure(Component.translatable("command.hypercrown.bot.no_report"));
            return 0;
        }));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> options(ArgumentBuilder<CommandSourceStack, ?> node, boolean duel) {
        return node.executes(ctx -> spawn(ctx, duel, "all_round", "random", "normal"))
                .then(Commands.argument("kit", StringArgumentType.word()).suggests(KITS)
                        .executes(ctx -> spawn(ctx, duel, StringArgumentType.getString(ctx, "kit"), "random", "normal"))
                        .then(Commands.argument("gems", StringArgumentType.word()).suggests(GEMS)
                                .executes(ctx -> spawn(ctx, duel, StringArgumentType.getString(ctx, "kit"), StringArgumentType.getString(ctx, "gems"), "normal"))
                                .then(Commands.argument("skill", StringArgumentType.word()).suggests(SKILLS)
                                        .executes(ctx -> spawn(ctx, duel, StringArgumentType.getString(ctx, "kit"),
                                                StringArgumentType.getString(ctx, "gems"), StringArgumentType.getString(ctx, "skill"))))));
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, boolean duel, String kitId, String gemsText, String skillId) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BotKit kit = BotKit.byId(kitId);
        BotSkill skill = BotSkill.byId(skillId);
        if (kit == null) {
            source.sendFailure(Component.translatable("command.hypercrown.bot.unknown_kit", kitId));
            return 0;
        }
        if (skill == null) {
            source.sendFailure(Component.translatable("command.hypercrown.bot.unknown_skill", skillId));
            return 0;
        }
        int max = HypercrownConfig.BOT_MAX.get();
        if (BOTS.size() + (duel ? 2 : 1) > max) {
            source.sendFailure(Component.translatable("command.hypercrown.bot.too_many", max));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        if (duel) {
            Vec3 middle = player.position().add(look.scale(8));
            Vec3 side = new Vec3(-look.z, 0, look.x).scale(4);
            Vec3 a = ground(level, middle.add(side), player.position()), b = ground(level, middle.subtract(side), player.position());
            List<CatastropheGem> gemsA = gems(source, gemsText, player, kit), gemsB = gems(source, gemsText, player, kit);
            if (gemsA == null || gemsB == null) return 0;
            SparringBot first = spawn(level, a, yawToward(a, b), skill, kit, gemsA, player, null);
            SparringBot second = spawn(level, b, yawToward(b, a), skill, kit, gemsB, player, first);
            first.setTarget(second);
            source.sendSuccess(() -> Component.translatable("command.hypercrown.bot.duel", first.getName(), describe(first), second.getName(), describe(second)), true);
            return 2;
        }
        List<CatastropheGem> gems = gems(source, gemsText, player, kit);
        if (gems == null) return 0;
        Vec3 at = ground(level, player.position().add(look.scale(6)), player.position());
        SparringBot bot = spawn(level, at, yawToward(at, player.position()), skill, kit, gems, player, player);
        source.sendSuccess(() -> Component.translatable("command.hypercrown.bot.spawned", bot.getName(), describe(bot)), true);
        return 1;
    }

    /** The gems the command asks for, or null (having said why) if it names one there isn't. */
    private static @Nullable List<CatastropheGem> gems(CommandSourceStack source, String text, ServerPlayer player, BotKit kit) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.equals("none")) return List.of();
        if (lower.equals("random")) {
            if (kit == BotKit.COPY && CrownHelper.isHypercrown(player)) {
                List<CatastropheGem> theirs = CrownGems.of(CrownHelper.wornCrown(player)).stream().map(CrownGems.Socketed::gem).toList();
                if (!theirs.isEmpty()) return theirs;
            }
            return List.of(FULL.get(player.getRandom().nextInt(FULL.size())));
        }
        List<CatastropheGem> gems = new ArrayList<>();
        for (String part : lower.split("\\+")) {
            CatastropheGem gem = CatastropheGem.byId(part);
            if (gem == null) for (CatastropheGem g : CatastropheGem.values()) if (g.id().contains(part)) { gem = g; break; }
            if (gem == null || part.isEmpty()) {
                source.sendFailure(Component.translatable("command.hypercrown.bot.unknown_gem", part));
                return null;
            }
            if (!gems.contains(gem)) gems.add(gem);
        }
        return gems;
    }

    /** Somewhere to stand at (or near) {@code at}: on a block, with room; else {@code fallback}. */
    static Vec3 ground(ServerLevel level, Vec3 at, Vec3 fallback) {
        BlockPos base = BlockPos.containing(at);
        for (int dy = 3; dy >= -6; dy--) {
            BlockPos feet = base.above(dy);
            if (level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty())
                return new Vec3(at.x, feet.getY(), at.z);
        }
        return fallback;
    }

    private static float yawToward(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90;
    }

    private static Component describe(SparringBot bot) {
        Component gems = bot.gems.isEmpty() ? Component.translatable("command.hypercrown.bot.no_crown")
                : Component.literal(String.join(" + ", bot.gems.stream().map(g -> Component.translatable("item.hypercrown." + g.id()).getString()).toList()));
        return Component.translatable("command.hypercrown.bot.describe", Component.translatable("command.hypercrown.bot.skill." + bot.skill.id()),
                Component.translatable("command.hypercrown.bot.kit." + bot.kit.id()), gems);
    }

    private static int removeMine(CommandSourceStack source) {
        UUID me = source.getEntity() == null ? null : source.getEntity().getUUID();
        int n = 0;
        for (SparringBot bot : all()) {
            if (me != null && !me.equals(bot.target)) continue;
            remove(bot);
            n++;
        }
        int removed = n;
        source.sendSuccess(() -> Component.translatable("command.hypercrown.bot.removed", removed), true);
        return n;
    }

    /** Ends the round with the bot fighting you now (it carries on with a fresh round) and shows its report. */
    private static int report(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        FightReport made = null;
        for (SparringBot bot : all()) {
            if (!player.getUUID().equals(bot.target)) continue;
            FightReport r = FightTracker.end(bot, FightReport.ENDED, Component.translatable("chat.hypercrown.fight.stopped"));
            if (r != null) made = r;
            FightTracker.begin(bot, player);
        }
        if (made == null && FightTracker.last(player.getUUID()) == null) {
            source.sendFailure(Component.translatable("command.hypercrown.bot.no_report"));
            return 0;
        }
        FightTracker.show(player);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        if (BOTS.isEmpty()) source.sendSuccess(() -> Component.translatable("command.hypercrown.bot.none"), false);
        for (SparringBot bot : BOTS) {
            Entity target = bot.target();
            Component against = target == null ? Component.translatable("command.hypercrown.bot.nobody") : target.getDisplayName();
            source.sendSuccess(() -> Component.translatable("command.hypercrown.bot.line", bot.getName(), describe(bot), against,
                    Math.round(bot.getHealth())), false);
        }
        return BOTS.size();
    }
}
