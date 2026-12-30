package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.crown.Hyperswap;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.network.ClientCrownState;
import com.hooman.hypercrown.network.CrownGemPayload;
import com.hooman.hypercrown.network.CrownStylePayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;

/**
 * The Hypercrown's gem bar: a second hotbar down the left edge of the screen, one slot for each gem set in the crown,
 * in the crown's order, with the gem it is switched to framed. Beside that slot stand its four moves on their keys:
 * each lit in the gem's colour when ready, filling back up while it recovers, and named for a few seconds after you
 * switch or use one (or while you hold the switch key). Hold the gem switch key (Left Alt) and scroll to switch gems;
 * with the reorder key (Left Ctrl) held too, scrolling moves the gem up or down the crown's order instead. Shift is
 * left alone, so sneaking while switching never reorders. A crown with a Hyperswap Module has one more slot after its
 * gems, the module's own ({@link Hyperswap}): switched to it, its tiles are the moves put on its keys, each in its own
 * gem's colour, and its glow goes round the rainbow.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class CrownBar {
    private CrownBar() {}

    private static final ResourceLocation HOTBAR = ResourceLocation.withDefaultNamespace("hud/hotbar");
    private static final ResourceLocation SELECTION = ResourceLocation.withDefaultNamespace("hud/hotbar_selection");
    /** The bar is a vanilla hotbar stood on end: 22 across, 20 a slot and a pixel of frame at each end. */
    private static final int BAR = 22, SLOT = 20;
    /** The move tiles beside the selected slot, two by two. */
    private static final int TILE = 10;
    /** How long the moves' names stay out after a switch or a use, in ms, and how long they take to fade. */
    private static final long NAMES_MS = 3500, FADE_MS = 400;
    private static final int TEXT = 0xFFE8E2F3, MUTED = 0xFF8E87A6, READY = 0xFF84EDB4, COOLING = 0xFFC9A7FF;

    private static long namesAt = Long.MIN_VALUE / 2, switchedAt = Long.MIN_VALUE / 2;
    private static final long[] PRESSED_AT = new long[CrownMoves.COUNT];
    /** The longest each ability's cooldown has been since it was last ready (the client only hears what is left). */
    private static final int[] LONGEST = new int[Ability.values().length];
    /** Where the selection frame is drawn, sliding toward the active slot. */
    private static float shownSlot = -1;
    private static long lastFrame;

    /** Whether the bar is on screen for this player: a working Hypercrown with gems in it, and the bar not turned off. */
    public static boolean visible(LocalPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == null || mc.options.hideGui || p.isSpectator() || mc.getDebugOverlay().showDebugScreen()) return false;
        if (!HypercrownClientConfig.get(HypercrownClientConfig.CROWN_GEM_BAR, true)) return false;
        return CrownHelper.isHypercrown(p) && CrownHelper.isCrownActive(p) && CrownGems.count(CrownHelper.wornCrown(p)) > 0;
    }

    /** A move key was pressed: its tile flashes and the names come out. */
    static void pressed(int slot) {
        PRESSED_AT[slot] = System.currentTimeMillis();
        namesAt = PRESSED_AT[slot];
    }

    // ------------------------------------------------------------------ switching

    /** Hold the switch key and scroll: switch gems (or, with the reorder key, move the gem). The hotbar doesn't scroll meanwhile. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (mc.screen != null || p == null || !ClientSetup.GEM_SWITCH.isDown() || !CrownHelper.isHypercrown(p) || !CrownHelper.isCrownActive(p)) return;
        ItemStack crown = CrownHelper.wornCrown(p);
        if (CrownGems.count(crown) == 0) return;
        event.setCanceled(true);
        double delta = event.getScrollDeltaY();
        if (delta == 0) return;
        int steps = delta < 0 ? 1 : -1; // down the bar, as the hotbar goes right
        if (ClientSetup.held(ClientSetup.GEM_REORDER)) move(p, steps);
        else {
            CrownGems.Socketed next = CrownGems.step(crown, steps);
            if (next == null) selectHyperswap(p);
            else select(p, next.gem());
        }
    }

    /** Switches the worn crown to one of its gems: at once here (the bar, the aura), and on the server. */
    public static void select(LocalPlayer p, CatastropheGem gem) {
        ItemStack crown = CrownHelper.wornCrown(p);
        CrownGems.Socketed before = CrownGems.active(crown);
        if (before != null && before.gem() == gem && !Hyperswap.on(crown)) return;
        if (com.hooman.hypercrown.ability.Shadowstalk.localPhased) { // the server would refuse it too
            p.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.no_switch"), true);
            return;
        }
        if (!CrownGems.select(crown, gem)) return;
        PacketDistributor.sendToServer(new CrownGemPayload(CrownGemPayload.SELECT, gem.ordinal(), 0));
        switched(crown);
    }

    /** Switches the worn crown to its Hyperswap slot, if it has the module: at once here, and on the server. */
    public static void selectHyperswap(LocalPlayer p) {
        ItemStack crown = CrownHelper.wornCrown(p);
        if (!Hyperswap.installed(crown) || Hyperswap.on(crown)) return;
        if (com.hooman.hypercrown.ability.Shadowstalk.localPhased) {
            p.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.no_switch"), true);
            return;
        }
        if (!Hyperswap.select(crown)) return;
        PacketDistributor.sendToServer(new CrownGemPayload(CrownGemPayload.HYPERSWAP, 0, 0));
        switched(crown);
    }

    private static void switched(ItemStack crown) {
        ClientEvents.dropBeam();
        long now = System.currentTimeMillis();
        namesAt = now;
        switchedAt = now;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME,
                1.15f + 0.07f * CrownGems.activeIndex(crown), 0.7f));
    }

    /** Moves the active gem {@code steps} places along the crown's order (not round the ends). */
    private static void move(LocalPlayer p, int steps) {
        ItemStack crown = CrownHelper.wornCrown(p);
        CrownGems.Socketed active = CrownGems.active(crown);
        if (active == null || Hyperswap.on(crown)) return; // the Hyperswap slot stays after the gems
        int from = CrownGems.activeIndex(crown), to = Mth.clamp(from + steps, 0, CrownGems.count(crown) - 1);
        if (to == from) return;
        reorder(active.gem(), to);
        namesAt = System.currentTimeMillis();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_CLUSTER_STEP, 1.4f, 0.8f));
    }

    /** Puts one of the worn crown's gems at another place in its order, here and on the server. */
    public static void reorder(CatastropheGem gem, int to) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !CrownHelper.isHypercrown(p)) return;
        if (CrownGems.move(CrownHelper.wornCrown(p), gem, to))
            PacketDistributor.sendToServer(new CrownGemPayload(CrownGemPayload.MOVE, gem.ordinal(), to));
    }

    /** The blades key: turns the blades on the wearer's back between a ring and wings (and back on, if they were off). */
    static void toggleBlades(LocalPlayer p) {
        ItemStack crown = CrownHelper.wornCrown(p);
        CrownStyle style = CrownStyle.of(crown);
        CrownStyle.Blades next = style.bladesKind() == CrownStyle.Blades.RING ? CrownStyle.Blades.WINGS : CrownStyle.Blades.RING;
        CrownStyle changed = style.withBlades(next.ordinal()).sanitized();
        if (changed.equals(CrownStyle.DEFAULT)) crown.remove(ModRegistries.CROWN_STYLE.get());
        else crown.set(ModRegistries.CROWN_STYLE.get(), changed);
        PacketDistributor.sendToServer(new CrownStylePayload(changed));
        p.displayClientMessage(Component.translatable("message.hypercrown.blades." + next.name().toLowerCase(Locale.ROOT)), true);
    }

    /** The chat moves over to clear the bar (only while the chat isn't open: open, it is drawn by its own screen). */
    @SubscribeEvent
    public static void onChat(CustomizeGuiOverlayEvent.Chat event) {
        if (visible(Minecraft.getInstance().player)) event.setPosX(event.getPosX() + BAR + 2);
    }

    // ------------------------------------------------------------------ drawing

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!visible(p)) {
            shownSlot = -1;
            return;
        }
        ItemStack crown = CrownHelper.wornCrown(p);
        List<CrownGems.Socketed> gems = CrownGems.of(crown);
        CrownGems.Socketed active = CrownGems.active(crown);
        int selected = CrownGems.activeIndex(crown);
        long now = System.currentTimeMillis();
        float dt = Mth.clamp((now - lastFrame) / 1000f, 0, 0.1f);
        lastFrame = now;
        shownSlot = shownSlot < 0 ? selected : shownSlot + (selected - shownSlot) * Math.min(1, dt * 18);
        if (Math.abs(shownSlot - selected) < 0.01f) shownSlot = selected;
        if (ClientSetup.GEM_SWITCH.isDown() || ClientEvents.isBeamCharging()) namesAt = Math.max(namesAt, now);

        boolean hyperswap = Hyperswap.on(crown);
        int slots = gems.size() + (Hyperswap.installed(crown) ? 1 : 0);
        int screenH = g.guiHeight();
        int length = 2 + SLOT * slots;
        // Shrunk to fit a short screen, and set in the middle of the left edge.
        float scale = Math.min(1f, (screenH - 16f) / length);
        int top = Math.round((screenH - length * scale) / 2f);
        g.pose().pushPose();
        g.pose().translate(0, top, 0);
        g.pose().scale(scale, scale, 1);

        bar(g, slots);
        int color = hyperswap ? rainbow(now, 0) : 0xFF000000 | CrownGems.tint(active.gem());
        float pulse = 0.5f + 0.5f * Mth.sin(now * 0.004f);
        float bump = 1 - Mth.clamp((now - switchedAt) / 220f, 0, 1);
        // The active gem glows in its own colour behind its slot.
        float cy = 1 + SLOT * shownSlot + SLOT / 2f;
        GuiShapes.glow(g, BAR / 2f, cy, 15 + 3 * pulse + 6 * bump, GuiShapes.fade(color, 0.35f + 0.15f * pulse), color & 0xFFFFFF);
        selection(g, shownSlot);
        for (int i = 0; i < gems.size(); i++) {
            ItemStack icon = icon(gems.get(i));
            int x = 3, y = 3 + SLOT * i;
            if (i == selected && bump > 0) {
                g.pose().pushPose();
                float s = 1 + 0.22f * bump;
                g.pose().translate(x + 8, y + 8, 0);
                g.pose().scale(s, s, 1);
                g.renderItem(icon, -8, -8);
                g.pose().popPose();
            } else {
                g.renderItem(icon, x, y);
            }
            // A banned gem's power is off in the crown too: crossed out like any banned item.
            if (com.hooman.hypercrown.ban.BanBook.client().gem(gems.get(i).gem()) != null) BanClient.drawCross(g, x, y);
        }
        if (slots > gems.size()) {
            // The Hyperswap Module's own slot, after the gems.
            ItemStack module = new ItemStack(ModRegistries.HYPERSWAP_MODULE.get());
            int x = 3, y = 3 + SLOT * gems.size();
            if (hyperswap && bump > 0) {
                g.pose().pushPose();
                float s = 1 + 0.22f * bump;
                g.pose().translate(x + 8, y + 8, 0);
                g.pose().scale(s, s, 1);
                g.renderFakeItem(module, -8, -8);
                g.pose().popPose();
            } else {
                g.renderFakeItem(module, x, y);
            }
        }
        if (hyperswap) moves(g, mc.font, p, null, Hyperswap.keys(crown), shownSlot, now, scale, top);
        else {
            Ability[] keys = new Ability[CrownMoves.COUNT];
            for (int i = 0; i < keys.length; i++) keys[i] = CrownMoves.move(active.gem(), i);
            moves(g, mc.font, p, active.gem(), keys, shownSlot, now, scale, top);
        }
        g.pose().popPose();
    }

    /** A gem's icon: the gem as it was set (enhanced or not). */
    private static ItemStack icon(CrownGems.Socketed socketed) {
        var item = socketed.enhanced() ? ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(socketed.gem()) : ModRegistries.CATASTROPHE_GEMS.get(socketed.gem());
        return new ItemStack(item.get());
    }

    /** The bar itself: the hotbar's sprite turned on end (its bottom edge against the edge of the screen), a slot a gem. */
    private static void bar(GuiGraphics g, int slots) {
        g.pose().pushPose();
        g.pose().translate(BAR, 0, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(90));
        g.blitSprite(HOTBAR, 182, 22, 0, 0, 0, 0, 1, 22);
        for (int i = 0; i < slots; i++) g.blitSprite(HOTBAR, 182, 22, 1 + SLOT * (i % 9), 0, 1 + SLOT * i, 0, SLOT, 22);
        g.blitSprite(HOTBAR, 182, 22, 181, 0, 1 + SLOT * slots, 0, 1, 22);
        g.pose().popPose();
    }

    /** The selection frame over a slot (in between two while it slides). */
    private static void selection(GuiGraphics g, float slot) {
        g.pose().pushPose();
        g.pose().translate(BAR, SLOT * slot, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(90));
        g.blitSprite(SELECTION, -1, -1, 24, 23);
        g.pose().popPose();
    }

    /** A colour going slowly round the rainbow ({@code offset} a fraction of the way round), for the Hyperswap slot. */
    private static int rainbow(long now, float offset) {
        return 0xFF000000 | Mth.hsvToRgb(((now % 6000L) / 6000f + offset) % 1f, 0.5f, 1f);
    }

    /**
     * The four moves on the keys: a two-by-two block of tiles beside the active slot, and while the names are out, a card
     * beside that with the gem's name (or the Hyperswap slot's) and each move's key, name and state. On the Hyperswap slot
     * ({@code gem} null), each tile is in its own move's gem's colour.
     */
    private static void moves(GuiGraphics g, Font font, LocalPlayer p, CatastropheGem gem, Ability[] keys, float slot, long now, float scale, int top) {
        int color = gem == null ? rainbow(now, 0) : 0xFF000000 | CrownGems.tint(gem);
        int gx = BAR + 2, gy = Math.round(SLOT * slot);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (int i = 0; i < CrownMoves.COUNT; i++) {
            CatastropheGem source = keys[i] == null ? null : CrownGems.source(keys[i]);
            int tileColor = gem != null ? color : source != null ? 0xFF000000 | CrownGems.tint(source) : rainbow(now, i * 0.25f);
            tile(g, font, p, keys[i], i, gx + (i % 2) * (TILE + 1), gy + (i / 2) * (TILE + 1), tileColor, now);
        }
        float names = 1 - Mth.clamp((now - namesAt - NAMES_MS) / (float) FADE_MS, 0, 1);
        if (names > 0.02f) card(g, font, p, gem, keys, gx + 2 * TILE + 5, gy + TILE, names, color, scale, top);
        g.pose().popPose();
    }

    /** One move's tile: its key, lit in the gem's colour when ready, dark and filling back up while it recovers. */
    private static void tile(GuiGraphics g, Font font, LocalPlayer p, Ability ability, int slot, int x, int y, int color, long now) {
        float flash = 1 - Mth.clamp((now - PRESSED_AT[slot]) / 250f, 0, 1);
        boolean wip = ability == null;
        int remaining = wip ? 0 : ClientCrownState.remaining(ability);
        if (!wip) {
            if (remaining <= 0) LONGEST[ability.ordinal()] = 0;
            else LONGEST[ability.ordinal()] = Math.max(LONGEST[ability.ordinal()], remaining);
        }
        boolean charging = ClientEvents.isCharging(ability);
        boolean ready = !wip && remaining <= 0 && CrownHelper.has(p, ability);
        boolean stalking = ability == Ability.SHADOWSTALK && com.hooman.hypercrown.ability.Shadowstalk.localPhased;
        // Pressing it again now does something: more dashes, or Overdrive's shot.
        boolean again = ability == Ability.LIGHTNING_RUSH && com.hooman.hypercrown.client.fx.ThunderClient.dashesLeft() > 0
                || ability == Ability.OVERDRIVE && com.hooman.hypercrown.client.fx.ThunderClient.overdriveLeft(0) >= 0;
        g.fill(x, y, x + TILE, y + TILE, 0xE00B0A12);
        if (again) {
            g.fill(x + 1, y + 1, x + TILE - 1, y + TILE - 1, GuiShapes.fade(color, 0.55f + 0.4f * Mth.sin(now * 0.012f)));
        } else if (stalking) {
            // In the shadows: the tile pulses, and drains from the top as the time left runs out.
            float left = Mth.clamp((com.hooman.hypercrown.ability.Shadowstalk.localEndsAt - p.level().getGameTime())
                    / (float) com.hooman.hypercrown.ability.Shadowstalk.localTotal, 0, 1);
            int filled = Math.max(1, Math.round((TILE - 2) * left));
            float pulse = 0.45f + 0.25f * Mth.sin(now * 0.008f);
            g.fill(x + 1, y + TILE - 1 - filled, x + TILE - 1, y + TILE - 1, GuiShapes.fade(color, pulse));
        } else if (ready) {
            float glow = charging ? 0.5f + 0.5f * Mth.sin(now * 0.02f) : 0.6f;
            g.fill(x + 1, y + 1, x + TILE - 1, y + TILE - 1, GuiShapes.fade(color, glow * 0.6f));
        } else if (!wip && remaining > 0) {
            // Fills back up from the bottom as it recovers.
            float left = LONGEST[ability.ordinal()] <= 0 ? 1 : remaining / (float) LONGEST[ability.ordinal()];
            int filled = Math.round((TILE - 2) * (1 - left));
            g.fill(x + 1, y + TILE - 1 - filled, x + TILE - 1, y + TILE - 1, GuiShapes.fade(color, 0.4f));
        }
        int edge = again ? 0xFFFFFFFF : wip ? 0xFF2C2838 : ready ? color : 0xFF4A4460;
        g.fill(x, y, x + TILE, y + 1, edge);
        g.fill(x, y + TILE - 1, x + TILE, y + TILE, edge);
        g.fill(x, y, x + 1, y + TILE, edge);
        g.fill(x + TILE - 1, y, x + TILE, y + TILE, edge);
        if (flash > 0) g.fill(x, y, x + TILE, y + TILE, GuiShapes.fade(0xFFFFFFFF, 0.6f * flash));
        if (wip) {
            // A move still to come: a dot, not a key.
            g.fill(x + TILE / 2 - 1, y + TILE / 2 - 1, x + TILE / 2 + 1, y + TILE / 2 + 1, 0xFF4A4460);
            return;
        }
        if (CrownHelper.locked(p, ability)) {
            // A move still to be unlocked: a small padlock, not a key.
            int lx = x + 2, ly = y + 1, lock = 0xFF8E87A6;
            g.fill(lx + 1, ly, lx + 5, ly + 1, lock);
            g.fill(lx + 1, ly, lx + 2, ly + 3, lock);
            g.fill(lx + 4, ly, lx + 5, ly + 3, lock);
            g.fill(lx, ly + 3, lx + 6, ly + 8, lock);
            g.fill(lx + 2, ly + 5, lx + 4, ly + 6, 0xFF0B0A12);
            return;
        }
        String key = keyName(ClientSetup.MOVE_KEYS.get(slot), 1);
        g.drawString(font, key, x + (TILE - font.width(key) + 1) / 2, y + 1, ready ? 0xFFFFFFFF : 0xFFB8B0CC, false);
    }

    /**
     * The card of names: the gem's (or the Hyperswap slot's, for {@code gem} null), then each move's key, name and state,
     * {@code alpha} 0 to 1 as they fade.
     */
    private static void card(GuiGraphics g, Font font, LocalPlayer p, CatastropheGem gem, Ability[] keys, int x, int centerY, float alpha, int color,
                             float scale, int top) {
        int a = Math.max(5, Math.round(255 * alpha));
        Component title = gem == null ? Component.translatable("hud.hypercrown.hyperswap") : Component.translatable("item.hypercrown." + gem.id());
        Component hint = Component.translatable("hud.hypercrown.switch_hint", ClientSetup.GEM_SWITCH.getTranslatedKeyMessage());
        int width = Math.max(font.width(title), font.width(hint)) + 6;
        Component[] names = new Component[CrownMoves.COUNT], states = new Component[CrownMoves.COUNT];
        int[] stateColors = new int[CrownMoves.COUNT];
        for (int i = 0; i < CrownMoves.COUNT; i++) {
            Ability ability = keys[i];
            if (ability == null) {
                names[i] = gem == null ? Component.translatable("hud.hypercrown.hyperswap.empty") : Component.translatable(CrownMoves.langKey(gem, i));
                states[i] = Component.empty();
            } else {
                names[i] = Component.translatable(ability.langKey());
                int remaining = ClientCrownState.remaining(ability);
                if (ClientEvents.isCharging(ability)) {
                    states[i] = Component.translatable("hud.hypercrown.charging_short", Math.round(ClientEvents.beamChargeProgress() * 100));
                    stateColors[i] = 0xFFD978;
                } else if (ability == Ability.SHADOWSTALK && com.hooman.hypercrown.ability.Shadowstalk.localPhased) {
                    states[i] = Component.translatable("hud.hypercrown.stalking_short", com.hooman.hypercrown.ability.Shadowstalk.clock(
                            Math.max(0, com.hooman.hypercrown.ability.Shadowstalk.localEndsAt - p.level().getGameTime())));
                    stateColors[i] = 0xC9A7FF;
                } else if (CrownHelper.locked(p, ability)) {
                    states[i] = Component.translatable("hud.hypercrown.locked");
                    stateColors[i] = MUTED & 0xFFFFFF;
                } else if (ability == Ability.GUIDING_LIGHT && com.hooman.hypercrown.ability.GuidingLight.active(p)) {
                    states[i] = Component.translatable("hud.hypercrown.guiding_short", com.hooman.hypercrown.ability.Shadowstalk.clock(
                            Math.max(0, com.hooman.hypercrown.ability.GuidingLight.localUntil - p.level().getGameTime())));
                    stateColors[i] = 0xA8D4FF;
                } else if (ability == Ability.LIGHTNING_RUSH && com.hooman.hypercrown.client.fx.ThunderClient.dashesLeft() > 0) {
                    states[i] = Component.translatable("hud.hypercrown.rush.left", com.hooman.hypercrown.client.fx.ThunderClient.dashesLeft());
                    stateColors[i] = 0x58DEFF;
                } else if (ability == Ability.SPEEDBLITZ && com.hooman.hypercrown.client.fx.ThunderClient.blitzLeft(0) >= 0) {
                    states[i] = Component.translatable("hud.hypercrown.blitz_short", com.hooman.hypercrown.client.fx.ThunderClient.blitzHits(),
                            com.hooman.hypercrown.crown.CrownTuning.BLITZ_HITS);
                    stateColors[i] = 0x58DEFF;
                } else if (ability == Ability.OVERDRIVE && com.hooman.hypercrown.client.fx.ThunderClient.overdriveLeft(0) >= 0) {
                    states[i] = Component.translatable("hud.hypercrown.fire_short");
                    stateColors[i] = 0xFFFFFF;
                } else if (remaining > 0) {
                    // A minute or more (Shadowstalk's run to half an hour) reads better as m:ss.
                    states[i] = remaining >= 1200 ? Component.literal(com.hooman.hypercrown.ability.Shadowstalk.clock(remaining))
                            : Component.translatable("hud.hypercrown.cooldown_short", String.format(Locale.ROOT, "%.1f", remaining / 20.0f));
                    stateColors[i] = COOLING & 0xFFFFFF;
                } else if (!CrownHelper.has(p, ability)) {
                    states[i] = Component.translatable("hud.hypercrown.unavailable");
                    stateColors[i] = MUTED & 0xFFFFFF;
                } else if (ability == Ability.ZERO_HOOK) {
                    // Two throws: how many are ready.
                    states[i] = Component.translatable("hud.hypercrown.ready_count", ClientCrownState.hookThrows());
                    stateColors[i] = READY & 0xFFFFFF;
                } else {
                    states[i] = Component.translatable("hud.hypercrown.ready");
                    stateColors[i] = READY & 0xFFFFFF;
                }
            }
            width = Math.max(width, 14 + font.width(names[i]) + (states[i].getString().isEmpty() ? 0 : 6 + font.width(states[i])) + 4);
        }
        // The Shadow Amethyst's card also says what the shadows hold, next out first.
        Component held = null;
        boolean summon = gem == CatastropheGem.SHADOW_AMETHYST || gem == null && java.util.Arrays.asList(keys).contains(Ability.SHADOW_SUMMON);
        if (summon && !ClientCrownState.shadows().isEmpty()) {
            net.minecraft.network.chat.MutableComponent list = Component.empty();
            List<Component> shadows = ClientCrownState.shadows();
            for (int i = 0; i < shadows.size(); i++) {
                if (i > 0) list.append(Component.translatable("hud.hypercrown.shadows.then"));
                list.append(shadows.get(i));
            }
            held = Component.translatable("hud.hypercrown.shadows.next", list);
            width = Math.max(width, font.width(held) + 10);
        }
        int rows = 1 + CrownMoves.COUNT + (held == null ? 0 : 1), height = 4 + rows * 11 + 10;
        // Kept on screen, whichever slot it is beside.
        int minY = Math.round((2 - top) / scale), maxY = Math.round((g.guiHeight() - 2 - top) / scale) - height;
        int y = Mth.clamp(centerY - height / 2, minY, Math.max(minY, maxY));
        g.fill(x, y, x + width, y + height, GuiShapes.fade(0xE00B0A12, alpha));
        g.fill(x, y, x + 1, y + height, GuiShapes.fade(color, alpha));
        g.drawString(font, title, x + 5, y + 4, (a << 24) | (color & 0xFFFFFF), true);
        for (int i = 0; i < CrownMoves.COUNT; i++) {
            int ry = y + 4 + (i + 1) * 11;
            Ability ability = keys[i];
            String key = keyName(ClientSetup.MOVE_KEYS.get(i), 3);
            int keyColor = ability == null ? 0x5E5872 : 0xFFE9A5;
            g.drawString(font, key, x + 5, ry, (a << 24) | keyColor, false);
            int nx = x + 5 + Math.max(9, font.width(key) + 4);
            g.drawString(font, names[i], nx, ry, (a << 24) | (ability == null ? 0x6E6884 : TEXT & 0xFFFFFF), false);
            if (!states[i].getString().isEmpty())
                g.drawString(font, states[i], x + width - 4 - font.width(states[i]), ry, (a << 24) | stateColors[i], false);
        }
        if (held != null) g.drawString(font, held, x + 5, y + 4 + (CrownMoves.COUNT + 1) * 11, (a << 24) | 0xC9A7FF, false);
        g.drawString(font, hint, x + 5, y + height - 11, (Math.max(5, Math.round(170 * alpha)) << 24) | (MUTED & 0xFFFFFF), false);
    }

    /** A key's name, short: up to {@code max} characters of it. */
    private static String keyName(KeyMapping mapping, int max) {
        String name = mapping.getTranslatedKeyMessage().getString();
        return name.length() <= max ? name.toUpperCase(Locale.ROOT) : name.substring(0, max);
    }
}
