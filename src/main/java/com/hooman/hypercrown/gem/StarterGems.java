package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.config.HypercrownConfig.StarterMode;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.StarterGemOfferPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.List;

/**
 * Every player's first gem, once per player per world. The grant is recorded in the world's data
 * ({@link CrownWorldData#starterGranted}) before the gem is handed over, so a reconnect, a death, a restart, a second
 * click or a forged packet can never give a second one. With {@code starterGemMode = ROLL} (the default) the player
 * reads about the gems on a screen and then awakens one: the server picks it at random and tells the screen which, so
 * it can reveal it. With PICK the player chooses (only an offered gem is accepted); with RANDOM the server gives one on
 * join; with OFF there are none. A starter gem is bound to its player and Pristine. Gems found in deepslate and
 * structures are still found exactly as before, so a gem the dice didn't give can still be found.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class StarterGems {
    private StarterGems() {}

    public static StarterMode mode() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.GEMS_ENABLED.get() ? HypercrownConfig.STARTER_GEM.get() : StarterMode.OFF;
    }

    /** The gems a starter may be. */
    public static List<CatastropheGem> pool() {
        return Arrays.stream(CatastropheGem.values())
                .filter(gem -> gem != CatastropheGem.TIME_QUARTZ || HypercrownConfig.STARTER_TIME_QUARTZ.get()).toList();
    }

    /** Whether this player still has a starter gem to receive. */
    public static boolean owed(ServerPlayer player) {
        return mode() != StarterMode.OFF && !(player instanceof FakePlayer) && !CrownWorldData.get(player.getServer()).starterGranted(player.getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) offer(player);
    }

    /** Offers the choice, or gives a random gem, if this player is still owed one. */
    public static void offer(ServerPlayer player) {
        if (!owed(player)) return;
        if (mode() == StarterMode.RANDOM) {
            List<CatastropheGem> pool = pool();
            grant(player, pool.get(player.getRandom().nextInt(pool.size())));
            return;
        }
        PacketDistributor.sendToPlayer(player, new StarterGemOfferPayload(pool().stream().map(Enum::ordinal).toList(), mode() == StarterMode.PICK));
    }

    /**
     * The player awakened their gem. With ROLL, the server picks it at random (the ordinal sent is ignored); with PICK,
     * it must be one that was on offer. Returns the gem given, or null if none was (not owed one, a bad pick, or another
     * mode). The screen is told either way.
     */
    public static @org.jetbrains.annotations.Nullable CatastropheGem choose(ServerPlayer player, int ordinal) {
        CatastropheGem gem = null;
        List<CatastropheGem> pool = pool();
        if (mode() == StarterMode.ROLL && !CrownWorldData.get(player.getServer()).starterGranted(player.getUUID()))
            gem = pool.get(player.getRandom().nextInt(pool.size()));
        else if (mode() == StarterMode.PICK && ordinal >= 0 && ordinal < CatastropheGem.values().length && pool.contains(CatastropheGem.values()[ordinal]))
            gem = CatastropheGem.values()[ordinal];
        CatastropheGem given = gem != null && grant(player, gem) ? gem : null;
        if (!(player instanceof FakePlayer))
            PacketDistributor.sendToPlayer(player, new com.hooman.hypercrown.network.StarterGemResultPayload(given == null ? -1 : given.ordinal()));
        return given;
    }

    /**
     * Gives this player their starter gem, bound to them: into the offhand if it is empty, else the inventory, else it
     * waits for them. False if they already had one (or starter gems are off), in which case nothing is given.
     */
    public static boolean grant(ServerPlayer player, CatastropheGem gem) {
        if (mode() == StarterMode.OFF) return false;
        if (!CrownWorldData.get(player.getServer()).recordStarter(player.getUUID())) return false; // recorded first: one per player
        ItemStack stack = gem.stack();
        if (GemBinding.enabled()) {
            stack.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
            GemDuplicates.stamp(player.getServer(), stack);
        }
        if (player.getOffhandItem().isEmpty()) player.setItemInHand(InteractionHand.OFF_HAND, stack);
        else if (!(player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(stack))) {
            if (GemBinding.enabled()) GemBinding.sendHome(player.getServer(), stack);
            else player.drop(stack, false);
        }
        player.displayClientMessage(Component.translatable("message.hypercrown.starter.granted", gem.stack().getHoverName(),
                Component.keybind("key.hypercrown.gem_ability"), Component.keybind("key.hypercrown.gem_ultimate")).withStyle(ChatFormatting.GOLD), false);
        return true;
    }

    /** /startergem reopens the choice; /hypercrown startergem reset &lt;players&gt; lets them have another (operators). */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("startergem").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!owed(player)) {
                ctx.getSource().sendFailure(Component.translatable("message.hypercrown.starter.none"));
                return 0;
            }
            offer(player);
            return 1;
        }));
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("startergem").then(Commands.literal("reset").then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                    var players = EntityArgument.getPlayers(ctx, "players");
                    for (ServerPlayer player : players) CrownWorldData.get(ctx.getSource().getServer()).clearStarter(player.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal("Starter gem can be received again by " + players.size() + " player(s)."), true);
                    return players.size();
                })))));
    }

    /** The reminder shown when a player closes the choice without picking. */
    public static Component reminder() {
        return Component.translatable("message.hypercrown.starter.later").withStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/startergem")));
    }
}
