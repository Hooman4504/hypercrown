package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Overdrive;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * What the Thunder Diamond's moves need on each player's own game beyond what is drawn in the world ({@link ThunderFx}):
 * a wearer brought to a stop (the server can't do that to a real player), or gone from sight, the trail of afterimages an
 * Overdrive's wearer leaves, where its cannon points, and what the HUD shows of all of it ({@code client.ThunderHud}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class ThunderClient {
    private ThunderClient() {}

    /** Where an Overdrive's wearer was, and how they stood, for an afterimage. */
    record Mark(Vec3 at, Afterimages.Pose pose, long time) {}

    static final int TRAIL_TICKS = 16;
    private static final Map<Integer, Deque<Mark>> TRAILS = new HashMap<>();
    /** Where the cannon of each charge under way points now and a tick ago, by effect. */
    private static final Map<Integer, Vec3[]> AIMS = new HashMap<>();
    /** The last blow of a speedblitz whose impact frame has been shown. */
    private static int lastBlow = -1;

    /** This player's own run of dashes: how many are left, and until when. */
    private static int dashes;
    private static long dashesUntil;
    /** This player's own Speedblitz: hits in a row, and when the last was. */
    private static int hits;
    private static long hitAt;

    private static boolean is(FxEffect e, int mode) {
        return e.kind == GemVisuals.Kind.CROWN && Math.round(e.extra(0, -1)) == mode;
    }

    static int wearer(FxEffect e) { return Math.round(e.extra(CrownVisuals.HEADER, -1)); }

    /** The effect of a mode that belongs to a player, or null. */
    private static FxEffect of(Player player, int mode) {
        if (player == null) return null;
        for (FxEffect e : GemFxClient.effects()) if (is(e, mode) && wearer(e) == player.getId()) return e;
        return null;
    }

    private static float age(FxEffect e, float partial) {
        return e.age(Minecraft.getInstance().level.getGameTime(), partial);
    }

    /** A new effect has come in. */
    static void received(FxEffect e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.kind != GemVisuals.Kind.CROWN || mc.player == null || mc.level == null) return;
        boolean own = wearer(e) == mc.player.getId();
        long now = mc.level.getGameTime();
        switch (Math.round(e.extra(0, -1))) {
            case CrownVisuals.MODE_RUSH -> {
                if (!own) return;
                dashes = Math.round(e.extra(CrownVisuals.HEADER + 1, 0));
                dashesUntil = now + Math.round(e.extra(CrownVisuals.HEADER + 2, 0));
            }
            case CrownVisuals.MODE_BLITZ -> { if (own) hits = 0; }
            case CrownVisuals.MODE_ECHO -> {
                if (!own) return;
                hits = Math.round(e.extra(CrownVisuals.HEADER + 2, 0));
                hitAt = now;
            }
            case CrownVisuals.MODE_OVERBEAM -> GemFxPost.overdriven(e.position(now, 0), e.aux, ThunderFx.BLUE);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ what the HUD asks

    /** Dashes left in this player's run (0: none is under way). */
    public static int dashesLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getGameTime() < dashesUntil ? dashes : 0;
    }

    /** How much of the time for them is left, 0 to 1. */
    public static float dashTime(float partial) {
        return Mth.clamp((dashesUntil - Minecraft.getInstance().level.getGameTime() - partial) / CrownTuning.RUSH_WINDOW, 0, 1);
    }

    /** How much of this player's Speedblitz is left, 0 to 1; -1 if it isn't on. */
    public static float blitzLeft(float partial) {
        FxEffect e = of(Minecraft.getInstance().player, CrownVisuals.MODE_BLITZ);
        return e == null ? -1 : Mth.clamp(1 - age(e, partial) / e.duration, 0, 1);
    }

    public static int blitzHits() { return hits; }

    /** How soon the count lapses: 1 just after a hit, 0 when it is lost. */
    public static float blitzCount(float partial) {
        return hits == 0 ? 0 : Mth.clamp(1 - (Minecraft.getInstance().level.getGameTime() + partial - hitAt) / CrownTuning.BLITZ_LAPSE, 0, 1);
    }

    /** How much of this player's Overdrive is left to call for its shot in, 0 to 1; -1 if there is none. */
    public static float overdriveLeft(float partial) {
        FxEffect e = of(Minecraft.getInstance().player, CrownVisuals.MODE_OVERDRIVE);
        return e == null ? -1 : Mth.clamp(1 - age(e, partial) / e.duration, 0, 1);
    }

    /** How far this player's shot is charged, 0 to 1; -1 if they aren't charging it. */
    public static float overcharge(float partial) {
        FxEffect e = of(Minecraft.getInstance().player, CrownVisuals.MODE_OVERCHARGE);
        return e == null ? -1 : Mth.clamp(age(e, partial) / CrownTuning.OVERCHARGE_TICKS, 0, 1);
    }

    /** Where this player's cannon points on their screen (0 to 1 across and down), or null if that is out of sight. */
    public static float[] aimOnScreen(float partial) {
        LocalPlayer player = Minecraft.getInstance().player;
        FxEffect e = of(player, CrownVisuals.MODE_OVERCHARGE);
        return e == null ? null : GemFxRenderer.toScreen(player.getEyePosition(partial).add(aim(e, partial).scale(60)));
    }

    // ------------------------------------------------------------------ the wearer

    /** Whether a player is gone from sight in a speedblitz. */
    public static boolean hidden(Player player) {
        FxEffect e = of(player, CrownVisuals.MODE_BLITZ_FINISH);
        return e != null && age(e, 0) < CrownTuning.BLITZ_FINISH_AT;
    }

    /** How much of this player's movement is taken from them, 0 to 1. */
    private static double held(LocalPlayer player) {
        if (hidden(player)) return 1;
        FxEffect e = of(player, CrownVisuals.MODE_OVERCHARGE);
        return e == null ? 0 : Overdrive.held(age(e, 0));
    }

    /** Where a charge's cannon points. */
    static Vec3 aim(FxEffect e, float partial) {
        Vec3[] aim = AIMS.get(e.id);
        return aim == null ? e.aux.normalize() : aim[0].lerp(aim[1], partial).normalize();
    }

    static Iterable<Mark> trail(int wearer) {
        Deque<Mark> trail = TRAILS.get(wearer);
        return trail == null ? java.util.List.of() : trail;
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        double held = held(player);
        if (held <= 0) return;
        event.getInput().forwardImpulse *= (float) (1 - held);
        event.getInput().leftImpulse *= (float) (1 - held);
        event.getInput().jumping = false;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            TRAILS.clear();
            AIMS.clear();
            return;
        }
        if (mc.isPaused()) return;
        double held = held(player);
        if (held > 0) player.setDeltaMovement(player.getDeltaMovement().scale(1 - held));
        if (Overdrive.fast(player)) player.getCooldowns().tick(); // twice as fast, as on the server
        long now = mc.level.getGameTime();
        TRAILS.values().forEach(trail -> trail.removeIf(mark -> now - mark.time() > TRAIL_TICKS || mark.time() > now));
        TRAILS.values().removeIf(Deque::isEmpty);
        AIMS.keySet().removeIf(id -> !GemFxClient.has(id));
        for (FxEffect e : GemFxClient.effects()) {
            if (is(e, CrownVisuals.MODE_OVERDRIVE)) mark(mc, e, now);
            else if (is(e, CrownVisuals.MODE_OVERCHARGE) && mc.level.getEntity(wearer(e)) instanceof Player who) {
                Vec3[] aim = AIMS.computeIfAbsent(e.id, id -> new Vec3[]{e.aux.normalize(), e.aux.normalize()});
                aim[0] = aim[1];
                aim[1] = Overdrive.turn(aim[1], who.getLookAngle().normalize());
            } else if (is(e, CrownVisuals.MODE_BLITZ_FINISH) && e.id != lastBlow && e.age(now, 0) >= CrownTuning.BLITZ_FINISH_AT) {
                lastBlow = e.id;
                GemFxPost.impactFrame(ThunderFx.target(e, 1).add(0, 1, 0), ThunderFx.BLUE);
            }
        }
    }

    /** One more afterimage of an Overdrive's wearer, if they have moved on from the last. */
    private static void mark(Minecraft mc, FxEffect e, long now) {
        if (!(mc.level.getEntity(wearer(e)) instanceof AbstractClientPlayer who) || who.isInvisible() || hidden(who)) return;
        Deque<Mark> trail = TRAILS.computeIfAbsent(who.getId(), id -> new ArrayDeque<>());
        Mark last = trail.peekLast();
        if (last != null && (now - last.time() < 2 || last.at().distanceToSqr(who.position()) < 0.5)) return;
        trail.addLast(new Mark(who.position(), new Afterimages.Pose(who.yBodyRot, who.getXRot(), who.walkAnimation.position(), Math.min(1, who.walkAnimation.speed()),
                who.getAttackAnim(1)), now));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (hidden(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && hidden(player)) event.setCanceled(true);
    }

    /** The view closes in a little as the shot charges. */
    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        if (event.getPlayer() != Minecraft.getInstance().player || Minecraft.getInstance().level == null) return;
        float charge = overcharge(0);
        if (charge > 0) event.setNewFovModifier(event.getNewFovModifier() * (1 - 0.14f * charge * charge));
    }
}
