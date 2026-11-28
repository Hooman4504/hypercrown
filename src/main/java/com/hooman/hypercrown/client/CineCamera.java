package com.hooman.hypercrown.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hooman.hypercrown.HypercrownMod;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A camera for filming the moves, on this client only (it works on any server; nothing is sent). Its commands:
 * <ul>
 * <li>{@code /cam point} sets a point where you stand, looking where you look; {@code /cam undo} and {@code /cam clear}
 * take them back. {@code /cam play [seconds]} flies the view smoothly through them, at an even speed, easing in and out;
 * one point holds a still shot.</li>
 * <li>{@code /cam orbit [radius] [secondsPerTurn] [height]} circles you, looking at you, while you play on;
 * {@code /cam follow [distance] [height]} chases you from behind, smoothly, keeping up at any speed.</li>
 * <li>{@code /cam stop} ends any shot. {@code /cam fov <degrees>} or {@code /cam fov reset} sets the field of view;
 * {@code /cam hud} switches whether the HUD is hidden during shots (it is, at first).</li>
 * <li>{@code /cam save <name>}, {@code /cam load <name>} and {@code /cam list} keep paths in
 * {@code hypercrown_camera/} in the game's folder, for retakes.</li>
 * </ul>
 * The view is an invisible marker the game is told to look from, moved every tick and drawn between ticks, so it is
 * smooth at any frame rate. Your player stays where you are and still takes your keys: during an orbit or a chase you
 * fly and use moves as usual. For slow motion, the server's own {@code /tick rate} slows everything, the camera too.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class CineCamera {
    private CineCamera() {}

    private enum Mode { NONE, PATH, ORBIT, FOLLOW }

    /** A point of a path: where the camera is and which way it looks. */
    public record Key(double x, double y, double z, float yaw, float pitch) {
        Vec3 pos() { return new Vec3(x, y, z); }
    }

    private static final List<Key> KEYS = new ArrayList<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Mode mode = Mode.NONE;
    private static @Nullable Marker eye;
    private static boolean hideHud = true, hudWas;
    private static @Nullable Double fov;
    // A path: its points made continuous in yaw, the distance along it to each, and how long it takes.
    private static List<Key> path = List.of();
    private static double[] distanceTo = new double[0];
    private static int tick, length;
    // An orbit, or a chase.
    private static double radius, height, turnTicks, angle, distance;

    // ------------------------------------------------------------------ commands

    @SubscribeEvent
    public static void onCommands(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> cam = Commands.literal("cam")
                .then(Commands.literal("point").executes(ctx -> point(ctx)))
                .then(Commands.literal("undo").executes(ctx -> {
                    if (!KEYS.isEmpty()) KEYS.remove(KEYS.size() - 1);
                    return say(ctx, "Points left: " + KEYS.size() + ".");
                }))
                .then(Commands.literal("clear").executes(ctx -> {
                    KEYS.clear();
                    return say(ctx, "Path cleared.");
                }))
                .then(Commands.literal("play").executes(ctx -> play(ctx, 8))
                        .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.5, 600))
                                .executes(ctx -> play(ctx, DoubleArgumentType.getDouble(ctx, "seconds")))))
                .then(Commands.literal("orbit").executes(ctx -> orbit(ctx, 5, 10, 1.5))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1, 64)).executes(ctx -> orbit(ctx, d(ctx, "radius"), 10, 1.5))
                                .then(Commands.argument("secondsPerTurn", DoubleArgumentType.doubleArg(1, 600)).executes(ctx -> orbit(ctx, d(ctx, "radius"), d(ctx, "secondsPerTurn"), 1.5))
                                        .then(Commands.argument("height", DoubleArgumentType.doubleArg(-32, 64))
                                                .executes(ctx -> orbit(ctx, d(ctx, "radius"), d(ctx, "secondsPerTurn"), d(ctx, "height")))))))
                .then(Commands.literal("follow").executes(ctx -> follow(ctx, 6, 2))
                        .then(Commands.argument("distance", DoubleArgumentType.doubleArg(1, 64)).executes(ctx -> follow(ctx, d(ctx, "distance"), 2))
                                .then(Commands.argument("height", DoubleArgumentType.doubleArg(-32, 64))
                                        .executes(ctx -> follow(ctx, d(ctx, "distance"), d(ctx, "height"))))))
                .then(Commands.literal("stop").executes(ctx -> {
                    stop();
                    return say(ctx, "Camera back on you.");
                }))
                .then(Commands.literal("fov")
                        .then(Commands.literal("reset").executes(ctx -> {
                            fov = null;
                            return say(ctx, "Field of view back to your setting.");
                        }))
                        .then(Commands.argument("degrees", DoubleArgumentType.doubleArg(5, 170)).executes(ctx -> {
                            fov = d(ctx, "degrees");
                            return say(ctx, "Field of view " + Math.round(fov) + " degrees.");
                        })))
                .then(Commands.literal("hud").executes(ctx -> {
                    hideHud = !hideHud;
                    if (mode != Mode.NONE) Minecraft.getInstance().options.hideGui = hideHud || hudWas;
                    return say(ctx, hideHud ? "The HUD is hidden during shots." : "The HUD stays during shots.");
                }))
                .then(Commands.literal("save").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> save(ctx))))
                .then(Commands.literal("load").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(saved(), builder)).executes(ctx -> load(ctx))))
                .then(Commands.literal("list").executes(ctx -> say(ctx, "Saved paths: " + (saved().isEmpty() ? "none" : String.join(", ", saved())) + ".")));
        event.getDispatcher().register(cam);
    }

    private static double d(CommandContext<CommandSourceStack> ctx, String name) {
        return DoubleArgumentType.getDouble(ctx, name);
    }

    private static int say(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int point(CommandContext<CommandSourceStack> ctx) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return 0;
        Vec3 at = player.getEyePosition();
        KEYS.add(new Key(at.x, at.y, at.z, player.getYRot(), player.getXRot()));
        return say(ctx, "Point " + KEYS.size() + " set.");
    }

    // ------------------------------------------------------------------ shots

    private static int play(CommandContext<CommandSourceStack> ctx, double seconds) {
        if (KEYS.isEmpty()) return say(ctx, "No points yet: /cam point where the shot should go.");
        // Yaw made continuous (no spinning the long way round at ±180), and the path's length up to each point.
        List<Key> keys = new ArrayList<>();
        float yaw = KEYS.get(0).yaw();
        for (Key key : KEYS) {
            yaw += Mth.wrapDegrees(key.yaw() - yaw);
            keys.add(new Key(key.x(), key.y(), key.z(), yaw, key.pitch()));
        }
        path = keys;
        distanceTo = new double[keys.size()];
        for (int i = 1; i < keys.size(); i++) distanceTo[i] = distanceTo[i - 1] + keys.get(i).pos().distanceTo(keys.get(i - 1).pos());
        length = Math.max(1, (int) Math.round(seconds * 20));
        tick = 0;
        start(Mode.PATH, keys.get(0).pos(), keys.get(0).yaw(), keys.get(0).pitch());
        return say(ctx, "Playing " + keys.size() + " point" + (keys.size() == 1 ? "" : "s") + " over " + seconds + " s. /cam stop to end it.");
    }

    private static int orbit(CommandContext<CommandSourceStack> ctx, double r, double secondsPerTurn, double h) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return 0;
        radius = r;
        height = h;
        turnTicks = secondsPerTurn * 20;
        angle = Math.toRadians(player.getYRot() + 90); // starts behind you
        start(Mode.ORBIT, orbitPoint(player), player.getYRot(), 10);
        return say(ctx, "Orbiting you. /cam stop to end it.");
    }

    private static int follow(CommandContext<CommandSourceStack> ctx, double dist, double h) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return 0;
        distance = dist;
        height = h;
        start(Mode.FOLLOW, chasePoint(player), player.getYRot(), 10);
        return say(ctx, "Following you. /cam stop to end it.");
    }

    private static void start(Mode next, Vec3 at, float yaw, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mode == Mode.NONE) hudWas = mc.options.hideGui;
        if (eye == null || eye.level() != mc.level) eye = EntityType.MARKER.create(mc.level);
        if (eye == null) return;
        eye.moveTo(at.x, at.y, at.z, yaw, pitch);
        eye.setOldPosAndRot();
        mode = next;
        mc.setCameraEntity(eye);
        if (hideHud) mc.options.hideGui = true;
    }

    /** Ends any shot: the view goes back to the player, and the HUD back to how it was. */
    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (mode == Mode.NONE) return;
        mode = Mode.NONE;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        mc.options.hideGui = hudWas;
    }

    public static boolean active() {
        return mode != Mode.NONE;
    }

    // ------------------------------------------------------------------ each tick

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mode == Mode.NONE || eye == null) return;
        if (mc.player == null || mc.level == null || eye.level() != mc.level) {
            stop();
            return;
        }
        eye.setOldPosAndRot();
        switch (mode) {
            case PATH -> {
                if (tick > length) {
                    stop();
                    return;
                }
                place(pathAt(tick / (double) length));
                tick++;
            }
            case ORBIT -> {
                angle += Math.PI * 2 / turnTicks;
                Vec3 at = orbitPoint(mc.player);
                lookFrom(at, mc.player.getPosition(1).add(0, mc.player.getBbHeight() * 0.6, 0));
            }
            case FOLLOW -> {
                Vec3 target = chasePoint(mc.player);
                // Carried along with the player, then eased toward its place behind them: smooth at any speed.
                Vec3 carried = eye.position().add(mc.player.getDeltaMovement());
                Vec3 at = carried.lerp(target, 0.2);
                Vec3 ahead = mc.player.position().add(0, mc.player.getBbHeight() * 0.6, 0).add(mc.player.getDeltaMovement().scale(4));
                lookFrom(at, ahead);
            }
            default -> { }
        }
    }

    private static Vec3 orbitPoint(Player player) {
        Vec3 center = player.position().add(0, player.getBbHeight() * 0.6, 0);
        return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static Vec3 chasePoint(Player player) {
        Vec3 heading = player.getDeltaMovement().lengthSqr() > 0.04 ? player.getDeltaMovement() : player.getLookAngle();
        Vec3 flat = new Vec3(heading.x, 0, heading.z);
        flat = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
        return player.position().add(0, player.getBbHeight() * 0.6 + height, 0).subtract(flat.scale(distance));
    }

    /** Puts the view at a point looking at another, turning the short way round. */
    private static void lookFrom(Vec3 at, Vec3 target) {
        Vec3 to = target.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        yaw = eye.getYRot() + Mth.wrapDegrees(yaw - eye.getYRot());
        place(new Key(at.x, at.y, at.z, yaw, pitch));
    }

    private static void place(Key key) {
        eye.setPos(key.x(), key.y(), key.z());
        eye.setYRot(key.yaw());
        eye.setXRot(Mth.clamp(key.pitch(), -90, 90));
    }

    /**
     * Where the path is {@code u} (0 to 1) of the way along: eased in and out, at an even speed along its length, through
     * each point on a smooth curve (Catmull-Rom), its turning as smooth.
     */
    private static Key pathAt(double u) {
        if (path.size() == 1) return path.get(0);
        double eased = u * u * (3 - 2 * u);
        double total = distanceTo[distanceTo.length - 1];
        int i = 0;
        double f;
        if (total < 1e-6) {
            // Points in one place, only turning: an even share of the time each.
            double scaled = eased * (path.size() - 1);
            i = Math.min(path.size() - 2, (int) scaled);
            f = scaled - i;
        } else {
            double along = eased * total;
            while (i < path.size() - 2 && distanceTo[i + 1] < along) i++;
            double span = distanceTo[i + 1] - distanceTo[i];
            f = span < 1e-6 ? 0 : (along - distanceTo[i]) / span;
        }
        Key a = path.get(Math.max(0, i - 1)), b = path.get(i), c = path.get(i + 1), d = path.get(Math.min(path.size() - 1, i + 2));
        return new Key(spline(a.x(), b.x(), c.x(), d.x(), f), spline(a.y(), b.y(), c.y(), d.y(), f), spline(a.z(), b.z(), c.z(), d.z(), f),
                (float) spline(a.yaw(), b.yaw(), c.yaw(), d.yaw(), f), (float) spline(a.pitch(), b.pitch(), c.pitch(), d.pitch(), f));
    }

    private static double spline(double a, double b, double c, double d, double f) {
        double f2 = f * f, f3 = f2 * f;
        return 0.5 * (2 * b + (-a + c) * f + (2 * a - 5 * b + 4 * c - d) * f2 + (-a + 3 * b - 3 * c + d) * f3);
    }

    // ------------------------------------------------------------------ the field of view, and leaving

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (fov != null && event.usedConfiguredFov()) event.setFOV(fov);
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        mode = Mode.NONE;
        eye = null;
    }

    // ------------------------------------------------------------------ saved paths

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("hypercrown_camera");
    }

    private static List<String> saved() {
        try (Stream<Path> files = Files.list(folder())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static int save(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "name");
        if (KEYS.isEmpty()) return say(ctx, "No points to save.");
        try {
            Files.createDirectories(folder());
            try (Writer out = Files.newBufferedWriter(folder().resolve(name + ".json"), StandardCharsets.UTF_8)) {
                GSON.toJson(KEYS, out);
            }
            return say(ctx, "Saved " + KEYS.size() + " points as " + name + ".");
        } catch (IOException e) {
            return say(ctx, "Couldn't save: " + e.getMessage());
        }
    }

    private static int load(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "name");
        try (Reader in = Files.newBufferedReader(folder().resolve(name + ".json"), StandardCharsets.UTF_8)) {
            List<Key> loaded = GSON.fromJson(in, new TypeToken<List<Key>>() {}.getType());
            KEYS.clear();
            if (loaded != null) KEYS.addAll(loaded);
            return say(ctx, "Loaded " + KEYS.size() + " points from " + name + ".");
        } catch (IOException | RuntimeException e) {
            return say(ctx, "Couldn't load " + name + ": " + e.getMessage());
        }
    }
}
