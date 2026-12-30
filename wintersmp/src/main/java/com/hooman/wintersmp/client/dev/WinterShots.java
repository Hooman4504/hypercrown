package com.hooman.wintersmp.client.dev;

import com.hooman.hypercrown.client.dev.UiShots;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.combat.Lunge;
import com.hooman.wintersmp.network.OpenAuctionPayload;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.TeamChat;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import com.hooman.wintersmp.WinterRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Winter SMP's screenshots, through Hypercrown's UI shots tool ({@code gradlew :wintersmp:runUiShots}): the auction
 * while bidding and between players, team chat, the Team Chest and its stash, the combat HUD, the tablet's team and
 * season cards, a closed Nether, and the combat log.
 */
public final class WinterShots {
    private WinterShots() {}

    private static final String[] NAMES = {"Frostbyte", "Kestrel", "Ashgrove", "Moonwick", "Tallow", "Brinefox", "Corvid", "Juniper"};
    private static final int[] VALUES = {450, 300, 250, 200, 400, 150, 350, 100};
    private static final UUID[] IDS = new UUID[NAMES.length];

    public static void register() {
        UiShots.addSection("winter", WinterShots::plan);
        UiShots.addSection("honored", DivineShots::plan);
        UiShots.addSection("trials", DivineShots::trials);
        UiShots.addSection("vow", DivineShots::vow);
        UiShots.addSection("watch", DivineShots::watch);
        UiShots.addSection("dialogue", DivineShots::dialogue);
        UiShots.addSection("ruin", DivineShots::land);
    }

    private static void plan() {
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            WinterData data = WinterData.get(server);
            data.reset();
            player.serverLevel().setDayTime(6000);
            Teams.lead(server, player.getUUID(), "UiShots", TeamId.RED);
            UUID blue = UUID.nameUUIDFromBytes("Glacier".getBytes());
            Teams.lead(server, blue, "Glacier", TeamId.BLUE);
            for (int i = 0; i < NAMES.length; i++) {
                IDS[i] = UUID.nameUUIDFromBytes(NAMES[i].getBytes());
                data.picks.put(IDS[i], new WinterData.Pick(NAMES[i], VALUES[i]));
            }
            Auction.open(server);
            // Two drafted already, then Frostbyte up with Blue ahead.
            Auction.putUp(server, IDS[1]);
            Auction.bid(server, player.getUUID(), 300);
            Auction.hammer(server);
            Auction.putUp(server, IDS[3]);
            Auction.bid(server, blue, 220);
            Auction.hammer(server);
            Auction.putUp(server, IDS[0]);
            Auction.bid(server, player.getUUID(), 450);
            Auction.bid(server, blue, 480);
            Auction.watch(player);
            PacketDistributor.sendToPlayer(player, new OpenAuctionPayload());
        }), 30);
        shot("winter_auction_bidding", mc -> {}, 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            Auction.bid(player.getServer(), player.getUUID(), 530);
            Auction.hammer(player.getServer());
        }), 20);
        shot("winter_auction_pool", mc -> {}, 1);
        UiShots.act(mc -> mc.setScreen(null), 5);

        // Team chat, and the drafted player's name on the board.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            Auction.close(player.getServer());
            player.getServer().getPlayerList().broadcastChatMessage(
                    net.minecraft.network.chat.PlayerChatMessage.system("Anyone seen the Blue base?"), player,
                    net.minecraft.network.chat.ChatType.bind(net.minecraft.network.chat.ChatType.CHAT, player));
            TeamChat.send(player, "Meet at the Team Chest, bring your pearls.");
            TeamChat.setTeamMode(player, true);
        }), 20);
        shot("winter_team_chat", mc -> mc.setScreen(new ChatScreen("")), 10);
        UiShots.act(mc -> mc.setScreen(null), 3);

        // The Team Chest, placed and opened.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            TeamChat.setTeamMode(player, false);
            BlockPos at = player.blockPosition().offset(0, 0, -3);
            player.serverLevel().setBlockAndUpdate(at, WinterRegistries.TEAM_CHEST.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH));
            player.connection.teleport(at.getX() + 0.5, at.getY(), at.getZ() + 3.5, 180, 25);
            var stash = Teams.of(player).stash;
            stash.setItem(0, new ItemStack(Items.ENDER_PEARL, 16));
            stash.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 6));
            stash.setItem(2, new ItemStack(Items.DIAMOND, 23));
            stash.setItem(9, new ItemStack(Items.NETHERITE_SCRAP, 3));
            stash.setItem(10, new ItemStack(Items.ARROW, 64));
        }), 30);
        shot("winter_team_chest", mc -> {}, 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            BlockPos at = player.blockPosition().offset(0, 0, -3);
            player.serverLevel().getBlockState(at).useWithoutItem(player.serverLevel(), player,
                    new BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.SOUTH, at, false));
        }), 15);
        shot("winter_team_stash", mc -> {}, 1);
        UiShots.act(mc -> UiShots.server(mc, ServerPlayer::closeContainer), 5);

        // In combat with a lunge just used: the HUD left of the hotbar, and the Elytra refusing.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            ServerPlayer foe = FakePlayerFactory.get(player.serverLevel(), new GameProfile(UUID.nameUUIDFromBytes("Glacier".getBytes()), "Glacier"));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            ItemStack spear = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace("iron_spear")));
            if (!spear.isEmpty()) {
                spear.enchant(player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Lunge.LUNGE), 2);
                player.setItemInHand(InteractionHand.MAIN_HAND, spear);
                player.getFoodData().setFoodLevel(20);
                Lunge.blockAfterJab(player);
            }
            Combat.tag(player, foe);
            player.tryToStartFallFlying();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.wintersmp.elytra_locked",
                    Combat.clock(Combat.ticksLeft(player))).withStyle(net.minecraft.ChatFormatting.RED), true);
        }), 30);
        shot("winter_combat_hud", mc -> {}, 1);

        // The season: day 3, and a closed Nether.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            Season.start(server, System.currentTimeMillis() - 2 * Season.DAY_MS - 5 * 3600_000L);
            Combat.clearAll();
            Combat.sync(player);
            Lunge.reset(player);
            Combat.sync(player);
            NeoForge.EVENT_BUS.post(new EntityTravelToDimensionEvent(player, Level.NETHER));
        }), 20);
        shot("winter_nether_closed", mc -> {}, 1);

        // The tablet: teammates and the season.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            WinterData data = WinterData.get(server);
            data.team(TeamId.RED).members.put(UUID.nameUUIDFromBytes("Tallow".getBytes()), "Tallow");
            ItemStack tablet = new ItemStack(com.hooman.hypercrown.registry.ModRegistries.TRACKER_TABLET.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tablet);
            tablet.use(player.serverLevel(), player, InteractionHand.MAIN_HAND);
        }), 20);
        shot("winter_tracker", mc -> {
            if (mc.screen != null) mc.screen.mouseScrolled(0, 0, 0, -6);
        }, 2);
        UiShots.act(mc -> mc.setScreen(null), 3);

        // The combat log, as a moderator reads it.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            long now = System.currentTimeMillis();
            CombatLog.record(server, IDS[1], new CombatLog.Entry(now - 50 * 60_000L, "Kestrel", CombatLog.How.ANNOUNCED, "Glacier", 134, ""));
            CombatLog.record(server, IDS[4], new CombatLog.Entry(now - 3 * 3600_000L, "Tallow", CombatLog.How.TIMED_OUT, "UiShots", 41, "disconnect.timeout"));
            CombatLog.record(server, IDS[6], new CombatLog.Entry(now - 26 * 3600_000L, "Corvid", CombatLog.How.CRASHED, "Kestrel", 172, ""));
            CombatLog.record(server, IDS[2], new CombatLog.Entry(now - 5 * 60_000L, "Ashgrove", CombatLog.How.CLOSED, "Moonwick", 88, "disconnect.endOfStream"));
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "combatlog");
        }), 20);
        shot("winter_combatlog", mc -> mc.setScreen(new ChatScreen("")), 10);
        UiShots.act(mc -> mc.setScreen(null), 3);
        stageTwo();
    }

    private static ServerPlayer fake(ServerPlayer near, int i) {
        return FakePlayerFactory.get(near.serverLevel(), new GameProfile(IDS[i], NAMES[i]));
    }

    private static void pins(ServerPlayer player, String... ids) {
        ItemStack tablet = com.hooman.hypercrown.event.Trackables.tabletInHand(player);
        if (!tablet.isEmpty()) tablet.set(com.hooman.hypercrown.registry.ModRegistries.TRACKER_PINS.get(), java.util.List.of(ids));
    }

    /** Stage 2: a betrayal window, the tablet's tabs and radar, king of the hill, the maces and The Final Verdict. */
    private static void stageTwo() {
        // A betrayal window: two defect together, a leader exiles one.
        UiShots.act(mc -> mc.gui.getChat().clearMessages(false), 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            var events = com.hooman.wintersmp.events.EventData.get(server);
            events.reset();
            for (com.hooman.wintersmp.mace.MaceKind kind : com.hooman.wintersmp.mace.MaceKind.values()) com.hooman.wintersmp.mace.Maces.forget(server, kind);
            Teams.assign(server, IDS[4], "Tallow", TeamId.RED);
            Teams.assign(server, IDS[6], "Corvid", TeamId.RED);
            long now = System.currentTimeMillis();
            com.hooman.wintersmp.betrayal.Betrayal.openNow(server, now, 60);
            WinterData.get(server).team(TeamId.BLUE).stash.setItem(0, new ItemStack(Items.DIAMOND, 32));
            ServerPlayer glacier = FakePlayerFactory.get(player.serverLevel(), new GameProfile(UUID.nameUUIDFromBytes("Glacier".getBytes()), "Glacier"));
            com.hooman.wintersmp.betrayal.Betrayal.offer(glacier, IDS[1], "Kestrel", 16);
            com.hooman.wintersmp.betrayal.Betrayal.defect(fake(player, 1));
            com.hooman.wintersmp.betrayal.Betrayal.defect(fake(player, 4));
            com.hooman.wintersmp.betrayal.Betrayal.tick(server, now + 11_000);
            com.hooman.wintersmp.betrayal.Betrayal.exile(player, IDS[6], "Corvid");
        }), 20);
        shot("winter_betrayal_chat", mc -> mc.setScreen(new ChatScreen("")), 10);
        UiShots.act(mc -> mc.setScreen(null), 3);

        // The tablet's Team tab, with the team pinned to the radar.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            ItemStack tablet = new ItemStack(com.hooman.hypercrown.registry.ModRegistries.TRACKER_TABLET.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tablet);
            pins(player, "crown", "team");
            PacketDistributor.sendToPlayer(player, com.hooman.hypercrown.event.Trackables.payload(player, true));
        }), 10);
        shot("winter_tablet_team", mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.TrackerTabletScreen screen) screen.showTab("team");
        }, 4);
        UiShots.act(mc -> mc.setScreen(null), 3);

        // King of the hill scheduled 70 blocks ahead: the World tab, and the radar on a tablet in the offhand.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            BlockPos ring = player.blockPosition().offset(-20, 0, -70);
            com.hooman.wintersmp.events.BigEvents.schedule(server, com.hooman.wintersmp.events.EventKind.KOTH,
                    System.currentTimeMillis() + 3 * 3600_000L + 60_000, player.level().dimension(), ring);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 0);
            pins(player, "crown", "event");
            PacketDistributor.sendToPlayer(player, com.hooman.hypercrown.event.Trackables.payload(player, true));
        }), 10);
        shot("winter_tablet_world", mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.TrackerTabletScreen screen) screen.showTab("world");
        }, 4);
        UiShots.act(mc -> mc.setScreen(null), 3);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            ItemStack tablet = player.getMainHandItem().copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, tablet);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 30);
        }), 45);
        shot("winter_offhand_radar", mc -> mc.gui.getChat().clearMessages(false), 2);

        // King of the hill under way, standing in the ring.
        UiShots.act(mc -> mc.gui.getChat().clearMessages(false), 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            var events = com.hooman.wintersmp.events.EventData.get(server);
            var event = events.event;
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.connection.teleport(event.x + 0.5, event.y, event.z + 6.5, 180, 30);
            com.hooman.wintersmp.events.BigEvents.start(server, event, System.currentTimeMillis());
            event.scores.put(TeamId.RED, 312);
            event.scores.put(TeamId.BLUE, 140);
        }), 50);
        shot("winter_koth", mc -> {}, 1);
        UiShots.act(mc -> UiShots.server(mc, player -> com.hooman.wintersmp.events.BigEvents.cancel(player.getServer())), 5);

        // The named maces on the hotbar: the Density mace cooling down after a smash.
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            player.getInventory().clearContent();
            int slot = 0;
            for (com.hooman.wintersmp.mace.MaceKind kind : com.hooman.wintersmp.mace.MaceKind.values())
                player.getInventory().setItem(slot++, com.hooman.wintersmp.mace.Maces.stack(kind, server.registryAccess()));
            player.getInventory().selected = 3;
            player.getCooldowns().addCooldown(WinterRegistries.mace(com.hooman.wintersmp.mace.MaceKind.DENSITY).get(), 60 * 20);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 10);
        }), 30);
        shot("winter_maces", mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.player.getInventory().selected = 3;
        }, 3);

        // The Final Verdict's ritual at the Forging Altar.
        UiShots.act(mc -> mc.gui.getChat().clearMessages(false), 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            BlockPos at = com.hooman.hypercrown.quest.WeaponQuestData.get(server).altar();
            if (at == null) at = com.hooman.hypercrown.block.ForgingAltarBlock.relocate(server, player.blockPosition().below().offset(0, 0, -10));
            player.getInventory().clearContent();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(at.getX() + 0.5, at.getY() - 1, at.getZ() + 5.5, 180, -8);
            for (com.hooman.wintersmp.mace.MaceKind kind : java.util.List.of(com.hooman.wintersmp.mace.MaceKind.WIND_BURST,
                    com.hooman.wintersmp.mace.MaceKind.DENSITY, com.hooman.wintersmp.mace.MaceKind.BREACH))
                player.drop(com.hooman.wintersmp.mace.Maces.make(server, kind), true);
            player.drop(new ItemStack(Items.DRAGON_EGG), true);
        }), 30);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            BlockPos at = com.hooman.hypercrown.quest.WeaponQuestData.get(player.getServer()).altar();
            if (at != null) player.connection.teleport(at.getX() + 0.5, at.getY() + 4, at.getZ() + 11.5, 180, 14);
        }), 560);
        shot("winter_verdict_ritual", mc -> {}, 1);
        UiShots.act(mc -> {}, 600);
        shot("winter_verdict_forged", mc -> mc.setScreen(new ChatScreen("")), 30);
        UiShots.act(mc -> mc.setScreen(null), 3);

        // The opening of the End: the team that hurt the dragon more claims the egg.
        UiShots.act(mc -> mc.gui.getChat().clearMessages(false), 1);
        UiShots.act(mc -> UiShots.server(mc, player -> {
            MinecraftServer server = player.getServer();
            com.hooman.wintersmp.events.Dragon.hit(server, player.getUUID(), "UiShots", 210);
            com.hooman.wintersmp.events.Dragon.hit(server, IDS[1], "Kestrel", 150);
            com.hooman.wintersmp.events.Dragon.hit(server, UUID.nameUUIDFromBytes("Glacier".getBytes()), "Glacier", 140);
            BlockPos egg = player.blockPosition().offset(2, 0, 0);
            player.serverLevel().setBlockAndUpdate(egg, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState());
            // Glacier, Blue's leader, is online to take it.
            UUID glacier = UUID.nameUUIDFromBytes("Glacier".getBytes());
            ServerPlayer taker = FakePlayerFactory.get(player.serverLevel(), new GameProfile(glacier, "Glacier"));
            com.hooman.wintersmp.events.Dragon.eggPlaced(player.serverLevel(), egg,
                    id -> id.equals(glacier) ? taker : server.getPlayerList().getPlayer(id));
        }), 20);
        shot("winter_end_chat", mc -> mc.setScreen(new ChatScreen("")), 10);
        UiShots.act(mc -> mc.setScreen(null), 3);
        // The camera lock: third person is left alone, a camera of its own is blacked out.
        shot("winter_camera_third", mc -> {
            com.hooman.wintersmp.client.CameraLock.always = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }, 5);
        shot("winter_camera_locked", mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(mc.level);
            stand.moveTo(mc.player.getX() + 12, mc.player.getY() + 6, mc.player.getZ(), 90, 20);
            mc.setCameraEntity(stand);
        }, 5);
        shot("winter_camera_back", mc -> mc.setCameraEntity(mc.player), 5);
        UiShots.act(mc -> com.hooman.wintersmp.client.CameraLock.always = false, 1);
        // Hypercrown's manual page for the tablet, with the pins and the radar.
        shot("winter_manual_tablet", mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(
                new ItemStack(com.hooman.hypercrown.registry.ModRegistries.TRACKER_TABLET.get()), null), 10);
        UiShots.act(mc -> mc.setScreen(null), 3);
    }

    /** A screenshot with the toasts (advancements, tutorial hints) cleared first. */
    private static void shot(String name, java.util.function.Consumer<Minecraft> setup, int ticks) {
        UiShots.act(mc -> mc.getToasts().clear(), 1);
        UiShots.step(name, setup, ticks);
    }
}
