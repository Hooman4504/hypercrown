package com.hooman.hypercrown.client.map;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.client.FittedScreen;
import com.hooman.hypercrown.client.GuiShapes;
import com.hooman.hypercrown.client.fx.GemPalette;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.network.CrownMapPayload;
import com.hooman.hypercrown.network.CrownMapTargetPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The crown's map, opened by an ultimate's key to pick its target: what this game has seen of the world
 * ({@link CrownMap}), drawn from above. Click a place to pick it, or type its X and Z (and, for Hyperwarp, a height);
 * drag to move about, scroll to zoom, right-click to put down a mark or take one up. It shows the player, their respawn
 * point, where they last died and their marks; never anyone else. Hyperwarp's reach is drawn as a square about the
 * middle of the world, everything beyond it dimmed.
 */
public final class CrownMapScreen extends FittedScreen {
    private static final int BG = 0xFF07060C, PANEL = 0xF0100E18, EDGE = 0xFF3A3550, TEXT = 0xFFE8E2F3, MUTED = 0xFF9C94B4;
    private static final int RED = 0xFFFF5A52, GOLD = 0xFFE9B95E, GREEN = 0xFF5FD38A;
    private static final int TOP = 24, BOTTOM = 30;
    private static final double MIN_ZOOM = 1 / 256.0, MAX_ZOOM = 8;

    /** The zoom last used, kept between openings. */
    private static double lastZoom = 1;

    private final Ability ability;
    private final CatastropheGem gem;
    private final int limit;
    private final int @Nullable [] respawn;
    private double viewX, viewZ, zoom;
    private @Nullable Integer targetX, targetZ;
    private EditBox xBox, zBox;
    private @Nullable EditBox yBox;
    private double pressX, pressY;
    private boolean pressed, dragged, typing;
    private @Nullable Component warning;
    private long warningUntil;

    public static void open(CrownMapPayload payload) {
        if (payload.ability() < 0 || payload.ability() >= Ability.values().length || Minecraft.getInstance().player == null) return;
        Minecraft.getInstance().setScreen(new CrownMapScreen(Ability.values()[payload.ability()], payload.limit(),
                payload.respawn() ? new int[]{payload.respawnX(), payload.respawnZ()} : null));
    }

    private CrownMapScreen(Ability ability, int limit, int @Nullable [] respawn) {
        super(Component.translatable("screen.hypercrown.map." + ability.key()));
        this.ability = ability;
        CatastropheGem source = CrownGems.source(ability);
        this.gem = source == null ? CatastropheGem.VOID_EMERALD : source;
        this.limit = limit;
        this.respawn = respawn;
        Player player = Minecraft.getInstance().player;
        this.viewX = player == null ? 0 : player.getX();
        this.viewZ = player == null ? 0 : player.getZ();
        this.zoom = lastZoom;
        CrownMap.ready();
    }

    @Override protected int minWidth() { return 340; }
    @Override protected int minHeight() { return 220; }
    @Override public boolean isPauseScreen() { return false; }

    private boolean warp() { return ability == Ability.HYPERWARP; }

    private int accent() { return GemPalette.light(gem, 0.35, 255); }

    @Override
    protected void layout() {
        int y = height - BOTTOM + 8;
        int x = 8;
        String oldX = xBox == null ? targetX == null ? "" : String.valueOf(targetX) : xBox.getValue();
        String oldZ = zBox == null ? targetZ == null ? "" : String.valueOf(targetZ) : zBox.getValue();
        String oldY = yBox == null ? "" : yBox.getValue();
        xBox = box(x + 10, y, 58, oldX, Component.literal("X"));
        x += 10 + 58 + 8;
        if (warp()) {
            yBox = box(x + 10, y, 40, oldY, Component.literal("Y"));
            yBox.setHint(Component.translatable("screen.hypercrown.map.ground").withStyle(s -> s.withColor(0x6A6380)));
            x += 10 + 40 + 8;
        } else yBox = null;
        zBox = box(x + 10, y, 58, oldZ, Component.literal("Z"));
        int right = width - 8;
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.map.cancel"), b -> onClose())
                .bounds(right - 58, y - 2, 58, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.map.go." + ability.key()), b -> confirm())
                .bounds(right - 58 - 6 - 64, y - 2, 64, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.map.me"), b -> centerOnMe())
                .bounds(right - 58 - 6 - 64 - 6 - 40, y - 2, 40, 18).build());
    }

    private EditBox box(int x, int y, int w, String value, Component name) {
        EditBox box = new EditBox(font, x, y, w, 14, name);
        box.setMaxLength(9);
        box.setFilter(s -> s.matches("-?\\d{0,8}"));
        box.setValue(value);
        box.setResponder(s -> typed());
        addRenderableWidget(box);
        return box;
    }

    private static @Nullable Integer parse(@Nullable EditBox box) {
        if (box == null) return null;
        try {
            return Integer.parseInt(box.getValue().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The X and Z typed: the target follows, and the map goes to it if it is out of sight. */
    private void typed() {
        if (typing || xBox == null || zBox == null) return;
        Integer x = parse(xBox), z = parse(zBox);
        if (x == null || z == null) {
            targetX = targetZ = null;
            return;
        }
        targetX = x;
        targetZ = z;
        double sx = toScreenX(x + 0.5), sy = toScreenY(z + 0.5);
        if (sx < 0 || sx > width || sy < TOP || sy > height - BOTTOM) {
            viewX = x + 0.5;
            viewZ = z + 0.5;
        }
    }

    private boolean inReach(int x, int z) {
        return limit <= 0 || Math.abs(x) <= limit && Math.abs(z) <= limit;
    }

    private void warn(Component message) {
        warning = message;
        warningUntil = System.currentTimeMillis() + 3500;
    }

    /** A place clicked on the map. */
    private void choose(int x, int z) {
        if (!inReach(x, z)) {
            warn(Component.translatable("screen.hypercrown.map.too_far", String.format(Locale.ROOT, "%,d", limit)));
            return;
        }
        targetX = x;
        targetZ = z;
        typing = true;
        xBox.setValue(String.valueOf(x));
        zBox.setValue(String.valueOf(z));
        typing = false;
    }

    private void confirm() {
        if (targetX == null || targetZ == null) {
            warn(Component.translatable("screen.hypercrown.map.pick"));
            return;
        }
        if (!inReach(targetX, targetZ)) {
            warn(Component.translatable("screen.hypercrown.map.too_far", String.format(Locale.ROOT, "%,d", limit)));
            return;
        }
        Integer y = warp() ? parse(yBox) : null;
        PacketDistributor.sendToServer(new CrownMapTargetPayload(ability.ordinal(), targetX, targetZ, y != null, y == null ? 0 : y));
        onClose();
    }

    private void centerOnMe() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        viewX = player.getX();
        viewZ = player.getZ();
    }

    // ------------------------------------------------------------------ where things are on screen

    private double centerX() { return width / 2.0; }
    private double centerY() { return (TOP + height - BOTTOM) / 2.0; }
    private double toScreenX(double x) { return centerX() + (x - viewX) * zoom; }
    private double toScreenY(double z) { return centerY() + (z - viewZ) * zoom; }
    private double toBlockX(double sx) { return viewX + (sx - centerX()) / zoom; }
    private double toBlockZ(double sy) { return viewZ + (sy - centerY()) / zoom; }
    private boolean onMap(double mx, double my) { return my >= TOP && my < height - BOTTOM; }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        CrownMap.loadBudget = 3;
        CrownMap.uploadBudget = 2;
        g.fill(0, 0, width, height, BG);
        scissor(g, 0, TOP, width, height - BOTTOM);
        regions(g);
        grid(g);
        if (limit > 0) reach(g);
        markers(g);
        target(g);
        g.disableScissor();

        // The bars, top and bottom.
        g.fill(0, 0, width, TOP, PANEL);
        g.fill(0, TOP - 1, width, TOP, EDGE);
        g.fill(0, height - BOTTOM, width, height, PANEL);
        g.fill(0, height - BOTTOM, width, height - BOTTOM + 1, EDGE);
        g.fill(0, 0, 3, TOP - 1, accent());
        g.drawString(font, title, 10, 8, accent(), false);
        Component hint = Component.translatable("screen.hypercrown.map.hint");
        int hintX = Math.max(10 + font.width(title) + 16, width - 8 - font.width(hint));
        g.drawString(font, hint, hintX, 8, MUTED, false);
        int labelY = height - BOTTOM + 11;
        g.drawString(font, "X", xBox.getX() - 9, labelY, TEXT, false);
        if (yBox != null) g.drawString(font, "Y", yBox.getX() - 9, labelY, TEXT, false);
        g.drawString(font, "Z", zBox.getX() - 9, labelY, TEXT, false);
        Component scope = limit > 0 ? Component.translatable("screen.hypercrown.map.reach", String.format(Locale.ROOT, "%,d", limit))
                : Component.translatable("screen.hypercrown.map.anywhere");
        int scopeX = zBox.getX() + zBox.getWidth() + 12;
        int buttonsLeft = width - 8 - 58 - 6 - 64 - 6 - 40;
        if (scopeX + font.width(scope) < buttonsLeft - 8) g.drawString(font, scope, scopeX, labelY, MUTED, false);
        for (Renderable renderable : renderables) renderable.render(g, mouseX, mouseY, partialTick);

        if (onMap(mouseX, mouseY) && !(pressed && dragged)) hover(g, mouseX, mouseY);
        if (warning != null && System.currentTimeMillis() < warningUntil) {
            int w = font.width(warning) + 12;
            int x = (width - w) / 2, y = height - BOTTOM - 22;
            g.fill(x, y, x + w, y + 16, 0xE0200A0A);
            g.fill(x, y, x + w, y + 1, RED);
            g.drawString(font, warning, x + 6, y + 4, RED, false);
        }
    }

    /** What has been seen, region by region: full size up close, the small pictures further out. */
    private void regions(GuiGraphics g) {
        double bx0 = toBlockX(0), bx1 = toBlockX(width), bz0 = toBlockZ(TOP), bz1 = toBlockZ(height - BOTTOM);
        int rx0 = Mth.floor(bx0) >> CrownMap.SHIFT, rx1 = Mth.floor(bx1) >> CrownMap.SHIFT;
        int rz0 = Mth.floor(bz0) >> CrownMap.SHIFT, rz1 = Mth.floor(bz1) >> CrownMap.SHIFT;
        boolean full = zoom >= 0.25;
        List<long[]> visible = new ArrayList<>();
        long cells = (long) (rx1 - rx0 + 1) * (rz1 - rz0 + 1);
        if (cells <= 600) {
            for (int rx = rx0; rx <= rx1; rx++) for (int rz = rz0; rz <= rz1; rz++) visible.add(new long[]{rx, rz});
        } else {
            for (long key : CrownMap.known()) {
                int rx = (int) key, rz = (int) (key >> 32);
                if (rx >= rx0 && rx <= rx1 && rz >= rz0 && rz <= rz1) visible.add(new long[]{rx, rz});
            }
        }
        // Nearest the middle first, so what is loaded a little at a time fills in from where the player is looking.
        double mx = viewX / CrownMap.REGION, mz = viewZ / CrownMap.REGION;
        visible.sort((a, b) -> Double.compare(Math.hypot(a[0] + 0.5 - mx, a[1] + 0.5 - mz), Math.hypot(b[0] + 0.5 - mx, b[1] + 0.5 - mz)));
        float span = (float) (CrownMap.REGION * zoom);
        for (long[] cell : visible) {
            int rx = (int) cell[0], rz = (int) cell[1];
            CrownMap.Region region = full ? fullRegion(rx, rz) : CrownMap.overview(rx, rz);
            if (region == null) continue;
            ResourceLocation id = full ? CrownMap.picture(region) : null;
            int size = CrownMap.REGION;
            if (id == null) {
                id = CrownMap.smallPicture(region);
                size = CrownMap.SMALL;
            }
            if (id == null) continue;
            float sx = (float) toScreenX((double) rx * CrownMap.REGION), sy = (float) toScreenY((double) rz * CrownMap.REGION);
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            g.pose().scale(span / size, span / size, 1);
            g.blit(id, 0, 0, 0, 0, size, size, size, size);
            g.pose().popPose();
        }
    }

    /** A region with its full colours, if it has something in it and there is room to load it this frame. */
    private @Nullable CrownMap.Region fullRegion(int rx, int rz) {
        CrownMap.Region region = CrownMap.overview(rx, rz);
        if (region == null || region.colors != null) return region;
        if (CrownMap.loadBudget <= 0) return region;
        CrownMap.loadBudget--;
        return CrownMap.region(rx, rz, false);
    }

    /** Faint lines every so many blocks, and brighter ones through the middle of the world. */
    private void grid(GuiGraphics g) {
        int[] steps = {16, 64, 256, 1024, 4096, 16384, 65536};
        int step = steps[steps.length - 1];
        for (int s : steps) if (s * zoom >= 56) { step = s; break; }
        int top = TOP, bottom = height - BOTTOM;
        long x0 = Math.floorDiv((long) Math.floor(toBlockX(0)), step) * step;
        for (long x = x0; toScreenX(x) <= width; x += step) {
            int sx = (int) Math.round(toScreenX(x));
            g.fill(sx, top, sx + 1, bottom, x == 0 ? 0x50FFFFFF : 0x14FFFFFF);
        }
        long z0 = Math.floorDiv((long) Math.floor(toBlockZ(top)), step) * step;
        for (long z = z0; toScreenY(z) <= bottom; z += step) {
            int sy = (int) Math.round(toScreenY(z));
            g.fill(0, sy, width, sy + 1, z == 0 ? 0x50FFFFFF : 0x14FFFFFF);
        }
    }

    /** Hyperwarp's reach: a square about the middle of the world, everything beyond it dimmed. */
    private void reach(GuiGraphics g) {
        int top = TOP, bottom = height - BOTTOM;
        int x0 = (int) Math.round(Mth.clamp(toScreenX(-limit), -10, width + 10)), x1 = (int) Math.round(Mth.clamp(toScreenX(limit + 1), -10, width + 10));
        int z0 = (int) Math.round(Mth.clamp(toScreenY(-limit), top - 10, bottom + 10)), z1 = (int) Math.round(Mth.clamp(toScreenY(limit + 1), top - 10, bottom + 10));
        int dim = 0x99000000;
        g.fill(0, top, width, Math.max(top, z0), dim);
        g.fill(0, Math.min(bottom, z1), width, bottom, dim);
        g.fill(0, Math.max(top, z0), Math.max(0, x0), Math.min(bottom, z1), dim);
        g.fill(Math.min(width, x1), Math.max(top, z0), width, Math.min(bottom, z1), dim);
        int edge = GemPalette.argb(gem, 200);
        g.fill(x0, z0, x1, z0 + 1, edge);
        g.fill(x0, z1 - 1, x1, z1, edge);
        g.fill(x0, z0, x0 + 1, z1, edge);
        g.fill(x1 - 1, z0, x1, z1, edge);
    }

    private void markers(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        for (CrownMap.Mark mark : CrownMap.marks()) {
            float x = (float) toScreenX(mark.x() + 0.5), y = (float) toScreenY(mark.z() + 0.5);
            GuiShapes.triangle(g, x - 4.5f, y, x, y - 4.5f, x + 4.5f, y, 0xFF2A1E08);
            GuiShapes.triangle(g, x - 4.5f, y, x, y + 4.5f, x + 4.5f, y, 0xFF2A1E08);
            GuiShapes.triangle(g, x - 3.2f, y, x, y - 3.2f, x + 3.2f, y, GOLD);
            GuiShapes.triangle(g, x - 3.2f, y, x, y + 3.2f, x + 3.2f, y, GOLD);
            label(g, Component.literal(mark.name()), x, y + 6, GOLD);
        }
        if (respawn != null) {
            float x = (float) toScreenX(respawn[0] + 0.5), y = (float) toScreenY(respawn[1] + 0.5);
            g.fill((int) x - 3, (int) y - 3, (int) x + 4, (int) y + 4, 0xFF0B2A18);
            g.fill((int) x - 2, (int) y - 2, (int) x + 3, (int) y + 3, GREEN);
            label(g, Component.translatable("screen.hypercrown.map.spawn"), x, y + 6, GREEN);
        }
        if (player != null && mc.level != null) {
            Optional<GlobalPos> death = player.getLastDeathLocation();
            if (death.isPresent() && death.get().dimension() == mc.level.dimension()) {
                float x = (float) toScreenX(death.get().pos().getX() + 0.5), y = (float) toScreenY(death.get().pos().getZ() + 0.5);
                GuiShapes.line(g, x - 3.5f, y - 3.5f, x + 3.5f, y + 3.5f, 2.2f, RED);
                GuiShapes.line(g, x - 3.5f, y + 3.5f, x + 3.5f, y - 3.5f, 2.2f, RED);
                label(g, Component.translatable("screen.hypercrown.map.death"), x, y + 6, RED);
            }
            // The player: an arrow the way they face.
            float x = (float) toScreenX(player.getX()), y = (float) toScreenY(player.getZ());
            double yaw = Math.toRadians(player.getYRot());
            float dx = (float) -Math.sin(yaw), dz = (float) Math.cos(yaw), px = -dz, pz = dx;
            GuiShapes.triangle(g, x + dx * 8.5f, y + dz * 8.5f, x - dx * 5f + px * 6f, y - dz * 5f + pz * 6f, x - dx * 5f - px * 6f, y - dz * 5f - pz * 6f, 0xFF000000);
            GuiShapes.triangle(g, x + dx * 6.5f, y + dz * 6.5f, x - dx * 3.5f + px * 4.2f, y - dz * 3.5f + pz * 4.2f, x - dx * 3.5f - px * 4.2f, y - dz * 3.5f - pz * 4.2f, 0xFFFFFFFF);
        }
    }

    /** The target: rings and a cross; True Orbital's crater and shockwave drawn to size once they would show. */
    private void target(GuiGraphics g) {
        if (targetX == null || targetZ == null) return;
        float x = (float) toScreenX(targetX + 0.5), y = (float) toScreenY(targetZ + 0.5);
        int color = inReach(targetX, targetZ) ? accent() : RED;
        if (ability == Ability.TRUE_ORBITAL) {
            float shock = (float) (CrownTuning.ORBITAL_SHOCK_RADIUS * zoom), crater = (float) (CrownTuning.ORBITAL_CRATER_RADIUS * zoom);
            if (shock > 10) GuiShapes.ring(g, x, y, shock - 1, shock, GuiShapes.fade(color, 0.5f), GuiShapes.fade(color, 0.5f));
            if (crater > 10) GuiShapes.ring(g, x, y, 0, crater, GuiShapes.fade(color, 0.18f), GuiShapes.fade(color, 0.3f));
        }
        GuiShapes.ring(g, x, y, 6, 7.5f, 0xC0000000, 0xC0000000);
        GuiShapes.ring(g, x, y, 6.5f, 7.2f, color, color);
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
            GuiShapes.line(g, x + cx * 9, y + cy * 9, x + cx * 14, y + cy * 14, 2.4f, 0xC0000000);
            GuiShapes.line(g, x + cx * 9, y + cy * 9, x + cx * 14, y + cy * 14, 1.2f, color);
        }
        g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, color);
    }

    private void label(GuiGraphics g, Component text, float x, float y, int color) {
        if (zoom < 1 / 64.0) return;
        int w = font.width(text);
        g.drawString(font, text, (int) (x - w / 2f), (int) y, color, true);
    }

    /** Where the pointer is: the block, how far it is, and whether it is within reach. */
    private void hover(GuiGraphics g, int mouseX, int mouseY) {
        int bx = Mth.floor(toBlockX(mouseX)), bz = Mth.floor(toBlockZ(mouseY));
        Player player = Minecraft.getInstance().player;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(String.format(Locale.ROOT, "X %,d   Z %,d", bx, bz)));
        if (player != null) {
            long away = Math.round(Math.hypot(bx + 0.5 - player.getX(), bz + 0.5 - player.getZ()));
            lines.add(Component.translatable("screen.hypercrown.map.away", String.format(Locale.ROOT, "%,d", away)));
        }
        if (!inReach(bx, bz)) lines.add(Component.translatable("screen.hypercrown.map.out_of_reach"));
        else if (CrownMap.colorAt(bx, bz) == 0 && zoom >= 0.25) lines.add(Component.translatable("screen.hypercrown.map.unseen"));
        int w = 0;
        for (Component line : lines) w = Math.max(w, font.width(line));
        int x = mouseX + 12, y = mouseY + 10;
        if (x + w + 8 > width) x = mouseX - 12 - w - 8;
        if (y + lines.size() * 10 + 6 > height - BOTTOM) y = mouseY - 10 - lines.size() * 10 - 6;
        g.fill(x, y, x + w + 8, y + lines.size() * 10 + 5, 0xE0100E18);
        g.fill(x, y, x + 1, y + lines.size() * 10 + 5, accent());
        for (int i = 0; i < lines.size(); i++) {
            boolean out = i == lines.size() - 1 && !inReach(bx, bz);
            g.drawString(font, lines.get(i), x + 5, y + 3 + i * 10, out ? RED : i == 0 ? TEXT : MUTED, false);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (super.fittedMouseClicked(mouseX, mouseY, button)) return true;
        if (!onMap(mouseX, mouseY)) return false;
        setFocused(null);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressed = true;
            dragged = false;
            pressX = mouseX;
            pressY = mouseY;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            for (CrownMap.Mark mark : new ArrayList<>(CrownMap.marks())) {
                if (Math.hypot(toScreenX(mark.x() + 0.5) - mouseX, toScreenY(mark.z() + 0.5) - mouseY) <= 6) {
                    CrownMap.removeMark(mark);
                    return true;
                }
            }
            CrownMap.addMark(Mth.floor(toBlockX(mouseX)), Mth.floor(toBlockZ(mouseY)));
            return true;
        }
        return false;
    }

    @Override
    protected boolean fittedMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (pressed && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (!dragged && Math.hypot(mouseX - pressX, mouseY - pressY) > 3) dragged = true;
            if (dragged) {
                viewX -= dragX / zoom;
                viewZ -= dragY / zoom;
            }
            return true;
        }
        return super.fittedMouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected boolean fittedMouseReleased(double mouseX, double mouseY, int button) {
        if (pressed && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressed = false;
            if (!dragged && onMap(mouseX, mouseY)) choose(Mth.floor(toBlockX(mouseX)), Mth.floor(toBlockZ(mouseY)));
            dragged = false;
            return true;
        }
        return super.fittedMouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean fittedMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!onMap(mouseX, mouseY) || scrollY == 0) return super.fittedMouseScrolled(mouseX, mouseY, scrollX, scrollY);
        double bx = toBlockX(mouseX), bz = toBlockZ(mouseY);
        zoom = Mth.clamp(zoom * Math.pow(1.25, scrollY), MIN_ZOOM, MAX_ZOOM);
        viewX = bx - (mouseX - centerX()) / zoom;
        viewZ = bz - (mouseY - centerY()) / zoom;
        lastZoom = zoom;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------ for the screenshots

    /** Picks a place as a click would, and frames the map on it at a zoom. */
    public void show(int x, int z, double zoomTo) {
        zoom = Mth.clamp(zoomTo, MIN_ZOOM, MAX_ZOOM);
        viewX = x + 0.5;
        viewZ = z + 0.5;
        choose(x, z);
    }
}
