package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.AuctionStatePayload;
import com.hooman.wintersmp.network.CombatStatePayload;
import com.hooman.wintersmp.network.CrashNotePayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The client's side: the timers the server sent, the auction's state, and telling the server about crashes. */
@EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT)
public final class WinterClient {
    private WinterClient() {}

    static long combatUntil, lungeUntil;
    static int combatTotal = 1, lungeTotal = 1;
    static @Nullable AuctionStatePayload auction;
    /** When the auction's state arrived (client ticks), to count its clock down between updates. */
    static long auctionAt;

    public static void combat(CombatStatePayload p) {
        long now = Combat.ClientClock.now();
        combatUntil = now + p.combat();
        lungeUntil = now + p.lunge();
        combatTotal = Math.max(1, p.combatTotal());
        lungeTotal = Math.max(1, p.lungeTotal());
        Combat.clientReceive(p.combat(), now);
    }

    public static void auction(AuctionStatePayload p) {
        auction = p;
        auctionAt = Combat.ClientClock.now();
        if (Minecraft.getInstance().screen instanceof AuctionScreen screen) screen.refresh();
    }

    public static void openAuction() {
        Minecraft.getInstance().setScreen(new AuctionScreen());
    }

    static int combatLeft() {
        return (int) Math.max(0, combatUntil - Combat.ClientClock.now());
    }

    static int lungeLeft() {
        return (int) Math.max(0, lungeUntil - Combat.ClientClock.now());
    }

    @SubscribeEvent public static void chainClick(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        var p=net.minecraft.client.Minecraft.getInstance().player;
        if(event.isAttack() && p!=null && DivineScene.shown(p)
                && DivineScene.tick()>=com.hooman.wintersmp.honored.Manifestation.END
                && (p.getMainHandItem().is(com.hooman.wintersmp.WinterRegistries.DIVINITAS.get())
                  || p.getMainHandItem().isEmpty() && p.getOffhandItem().is(com.hooman.wintersmp.WinterRegistries.DIVINITAS.get()))) {
            event.setCanceled(true);
            PacketDistributor.sendToServer(new com.hooman.wintersmp.network.DivineMove(false));
        }
    }

    private static boolean chainDown,wardDown;
    private static boolean move(net.minecraft.client.KeyMapping key,boolean down,boolean parry) {
        boolean pressed=false;
        while(key.consumeClick()) pressed=true;
        if(pressed && !down)
            PacketDistributor.sendToServer(new com.hooman.wintersmp.network.DivineMove(parry));
        return key.isDown();
    }

    // Route the existing, rebindable Hypercrown move keys before the normal gem handler.
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGH)
    public static void divineKeys(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(p==null || mc.screen!=null || DivineScene.tick()<com.hooman.wintersmp.honored.Manifestation.END
                || !p.isHolding(com.hooman.wintersmp.WinterRegistries.DIVINITAS.get())) {
            chainDown=wardDown=false;
            return;
        }
        chainDown=move(com.hooman.hypercrown.client.ClientSetup.MOVE_1,chainDown,false);
        wardDown=move(com.hooman.hypercrown.client.ClientSetup.MOVE_4,wardDown,true);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        while (JournalScreen.KEY.consumeClick()) {
            if (Minecraft.getInstance().screen==null && Minecraft.getInstance().player!=null) JournalScreen.request(0);
        }
        if (Minecraft.getInstance().level != null && !Minecraft.getInstance().isPaused()) Combat.ClientClock.ticks++;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        combatUntil = lungeUntil = 0;
        Combat.clientReceive(0, Combat.ClientClock.now());
        auction = null;
        DivineScene.clear();
    }

    /** Mentions the newest crash report, if there is one this client hasn't mentioned yet. */
    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isLocalServer()) return;
        long newest = newestCrash(new File(mc.gameDirectory, "crash-reports"));
        Path seen = mc.gameDirectory.toPath().resolve("config").resolve("wintersmp-crash-seen.txt");
        long last = 0;
        try { if (Files.exists(seen)) last = Long.parseLong(Files.readString(seen).trim()); } catch (IOException | NumberFormatException ignored) {}
        if (newest <= last) return;
        try {
            Files.createDirectories(seen.getParent());
            Files.writeString(seen, Long.toString(newest));
        } catch (IOException ignored) {}
        if (event.getPlayer().connection.hasChannel(CrashNotePayload.TYPE)) PacketDistributor.sendToServer(new CrashNotePayload(newest));
    }

    static long newestCrash(File dir) {
        File[] files = dir.listFiles((d, name) -> name.startsWith("crash-") && name.endsWith(".txt"));
        long newest = 0;
        if (files != null) for (File file : files) newest = Math.max(newest, file.lastModified());
        return newest;
    }

    @SuppressWarnings("removal")
    @EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) {
            e.register(JournalScreen.KEY);
        }
        @SubscribeEvent
        public static void onSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
            com.hooman.wintersmp.client.dev.WinterShots.register();
        }

        @SubscribeEvent
        public static void onGemRenderer(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            var renderer = new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    return DivineGemRenderer.get();
                }
            };
            event.registerItem(renderer,com.hooman.wintersmp.WinterRegistries.DIVINITAS.get());
        }

        @SubscribeEvent
        public static void onGuiLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(WinterSmp.id("combat"), CombatHud::render);
            event.registerAboveAll(WinterSmp.id("camera_lock"), CameraLock::render);
            event.registerAboveAll(WinterSmp.id("manifest"), DivineScene::render);
        }
    }
}
