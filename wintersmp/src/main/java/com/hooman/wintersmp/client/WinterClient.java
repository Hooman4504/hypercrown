package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.AuctionStatePayload;
import com.hooman.wintersmp.network.CombatStatePayload;
import com.hooman.wintersmp.network.CrashNotePayload;
import com.hooman.wintersmp.network.DivineFx;
import com.hooman.wintersmp.network.DivineMove;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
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

    public static void crownRemark(String text) { AuctionWisp.remark(text); }

    public static void auction(AuctionStatePayload p) {
        auction = p;
        auctionAt = Combat.ClientClock.now();
        if (Minecraft.getInstance().screen instanceof AuctionScreen screen) screen.liveUpdate();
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

    private static boolean useHeld, attackHeld, pendingParry, mining;
    private static @Nullable InteractionHand pendingChain;
    private static int linkTicks;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chainClick(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || p.isSpectator() || !p.isAlive() || DivineScene.inRitual()) return;
        if(p.isHolding(WinterRegistries.ARATIX.get()) && !p.isHolding(WinterRegistries.DIVINITAS.get())) {
            if(event.isUseItem() && p.isHolding(WinterRegistries.CRIMSON_RELIQUARY.get())) return;
            boolean dash=event.isAttack() && mc.options.keyShift.isDown();
            if(!dash && !event.isUseItem()) return;
            if(event.isUseItem() && !p.getMainHandItem().is(WinterRegistries.ARATIX.get())
                    && event.getHand()==InteractionHand.MAIN_HAND) return;
            if(dash ? !attackHeld && !mining : !useHeld) {
                PacketDistributor.sendToServer(new com.hooman.wintersmp.network.AratixMove(dash));
                if(dash) attackHeld=true;
                else useHeld=true;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        var gem = WinterRegistries.DIVINITAS.get();
        if (!p.isHolding(gem)) return;

        // Key mappings update before LocalPlayer refreshes its crouch flag this tick.
        boolean crouch = mc.options.keyShift.isDown();
        if (event.isAttack()) {
            if (!attackHeld) {
                // Vanilla also sends this event every tick while mining. Never turn an
                // existing swing into a parry when Shift goes down or the ward recharges.
                if (!mining && linkTicks>0) {
                    PacketDistributor.sendToServer(new DivineMove(false));
                    attackHeld=true;
                    event.setCanceled(true);
                    event.setSwingHand(false);
                    return;
                }
                if (mining || !crouch || !DivineHud.wardReady()) {
                    mining = true;
                    return;
                }
                pendingParry = attackHeld = true;
            }
        } else if (event.isUseItem()) {
            if (!useHeld) {
                // The main hand normally goes first. Reserve the click for the gem during
                // a combo, even when the main hand could place a block or fire a rocket.
                if (!crouch && !pendingParry && linkTicks == 0) {
                    if (p.getItemInHand(event.getHand()).is(gem)) useHeld = true;
                    return;
                }
                if ((linkTicks > 0 || pendingParry) && p.isHolding(net.minecraft.world.item.Items.WIND_CHARGE)) {
                    pendingChain = p.getMainHandItem().is(net.minecraft.world.item.Items.WIND_CHARGE)
                            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                } else pendingChain = p.getMainHandItem().is(gem) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                useHeld = true;
            }
        } else return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    // Send after vanilla's crouch and rotation packets. Simultaneous presses always
    // send parry before use. The server still validates both casts and their order.
    private static void flushMoves(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.gameMode == null || !p.isAlive() || p.isSpectator()
                || !p.isHolding(WinterRegistries.DIVINITAS.get()) || DivineScene.inRitual()) {
            linkTicks = 0;
        } else {
            if (linkTicks > 0) linkTicks--;
            if (pendingParry && p.isShiftKeyDown()) {
                PacketDistributor.sendToServer(new DivineMove(true));
                linkTicks = DivineFx.WARD_ACTIVE;
            }
            if (pendingChain != null && (p.getItemInHand(pendingChain).is(WinterRegistries.DIVINITAS.get())
                    || p.getItemInHand(pendingChain).is(net.minecraft.world.item.Items.WIND_CHARGE))) {
                mc.gameMode.useItem(p, pendingChain);
                linkTicks = 0;
            }
        }
        pendingParry = false;
        pendingChain = null;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        flushMoves(Minecraft.getInstance());
        var options=Minecraft.getInstance().options;
        if(!options.keyUse.isDown()) useHeld=false;
        if (!options.keyAttack.isDown()) attackHeld = mining = false;
        while (JournalScreen.KEY.consumeClick()) {
            if (Minecraft.getInstance().screen==null && Minecraft.getInstance().player!=null) JournalScreen.request(0);
        }
        if (Minecraft.getInstance().level != null && !Minecraft.getInstance().isPaused()) Combat.ClientClock.ticks++;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        useHeld = attackHeld = pendingParry = mining = false;
        pendingChain = null;
        linkTicks = 0;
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
                @Override public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose,
                        net.minecraft.client.player.LocalPlayer player,net.minecraft.world.entity.HumanoidArm arm,
                        net.minecraft.world.item.ItemStack stack,float partial,float equip,float swing) {
                    // Vanilla's resting hand offset, independent of attack strength and swing.
                    pose.translate(arm==net.minecraft.world.entity.HumanoidArm.RIGHT?.56f:-.56f,-.52f,-.72f);
                    return true;
                }

                @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    return DivineGemRenderer.get();
                }
            };
            event.registerItem(renderer,WinterRegistries.DIVINITAS.get(),WinterRegistries.ARATIX.get());
        }

        @SubscribeEvent
        public static void onGuiLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(WinterSmp.id("combat"), CombatHud::render);
            event.registerAboveAll(WinterSmp.id("camera_lock"), CameraLock::render);
            event.registerAboveAll(WinterSmp.id("manifest"), DivineScene::render);
        }
    }
}
