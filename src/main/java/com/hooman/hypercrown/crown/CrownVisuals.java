package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Tells nearby clients what a crown ability looked like. Like gem visuals, these are drawn by the client's shaders
 * from a small description: where, how big, how long, and the crown's own colours and design ({@link CrownStyle}), so
 * an ability looks the way its wearer set it up for everyone who sees it. Nothing here affects gameplay.
 *
 * <p>The numbers every crown visual starts with: {@code [mode, primary r g b, secondary r g b, design]}. A primary red
 * of -1 means "use the colour of the gem the ability comes from". Whatever follows is the mode's own.</p>
 */
public final class CrownVisuals {
    private CrownVisuals() {}

    public static final int HEADER = 8;
    /** A beam from the anchor along the vector: radius is its width, {@code [charge]}. */
    public static final int MODE_BEAM = 1;
    /** Space folding at a point: {@code [0 leaving | 1 arriving]}. */
    public static final int MODE_WARP = 2;
    /** A streak of shadow along the vector. */
    public static final int MODE_STREAK = 3;
    /** A blast ring out to the radius. */
    public static final int MODE_NOVA = 4;
    /** Lightning through the points that follow, relative to the anchor. */
    public static final int MODE_CHAIN = 5;
    /** Clock rings closing on the anchor from the radius. */
    public static final int MODE_SNARE = 6;
    /** Frost running along the ground out to the radius. */
    public static final int MODE_PERMAFROST = 7;
    /** A burning mantle around an entity: {@code [entity id]}. */
    public static final int MODE_CORONA = 8;
    /** A sigil on the ground where an anchor was set. */
    public static final int MODE_SIGIL = 9;
    /** Storm strikes at the points that follow, relative to the anchor. */
    public static final int MODE_TEMPEST = 10;
    /** A gem being set in the crown: a flourish around the head, in the gem's colour. */
    public static final int MODE_SOCKET = 11;
    /** REAP's chains on a target whose feet are at the position; aux is its width, height and how many chains; the tail
     *  is each chain's portal and what it holds, relative to the feet (x, y, z, x, y, z each). */
    public static final int MODE_REAP = 12;
    /** REAP's chains snapping at a target's middle; aux.z is 1 if the blow landed (0: held off). */
    public static final int MODE_REAP_SNAP = 13;
    /** Shadow Summon's box, low corner at the position, size aux: {@code [marking, owner id low, high, max size, reach,
     *  arriving]}. Marking: a corner's outline (its owner also sees the box to where they look); else ink wrapping
     *  something taken (or, arriving, summoned). */
    public static final int MODE_SHADOW_BOX = 14;
    /** A Pocket Dimension gateway standing at the position, facing aux, half its height the radius: {@code [closing,
     *  ticks it stays open]}. Not closing: space cracks and tears open into it, it stays, and it closes at the end;
     *  closing: an open one shutting (closed early). */
    public static final int MODE_POCKET_GATE = 15;
    /** Shooting Star's glow about a flier, drawn while they fly fast: {@code [entity id]}. */
    public static final int MODE_STAR = 16;
    /** A shooting star breaking the sound barrier at the position, flying along aux: {@code [entity id]}. */
    public static final int MODE_STAR_BOOM = 17;
    /** A shooting star's crash into a surface at the position, aux its normal, the radius its shockwave's; the tail is
     *  the blocks the crater took (x, y, z from the position, block state id, each). */
    public static final int MODE_STAR_CRASH = 18;
    /** A REAP miss: a chain lashing out of a portal and back, at nothing: {@code [portal xyz, end xyz]} from the position. */
    public static final int MODE_REAP_MISS = 19;
    /** Hyperwarp's cracking about a wearer, held still at the position: {@code [entity id, ticks to the shatter]}. Cracks of
     *  light spread through the air around them, deepening, and pieces of space start to come loose. */
    public static final int MODE_WARP_CRACK = 20;
    /** Space shattering at the position, the radius how far its shards fly: {@code [arriving]}. Leaving, a hole of void
     *  hangs where they were for a moment and closes; arriving, a bigger burst and a ring of light along the ground. */
    public static final int MODE_WARP_SHATTER = 21;
    /** True Orbital's call: a column of light rising from a wearer into the sky: {@code [entity id]}. */
    public static final int MODE_ORBITAL_CALL = 22;
    /** True Orbital's beam on the ground at the position, from the sky (aux, up) down {@code depth} blocks:
     *  {@code [depth, crater radius, beam radius]}; the radius is its shockwave's. */
    public static final int MODE_ORBITAL_STRIKE = 23;
    /** A grand Hyperwarp's far end while space cracks there: cracks spreading from the position across the sky, the
     *  radius the hole they will open: {@code [ticks to the shatter]}. Aux only widens who sees it. */
    public static final int MODE_WARP_RIFT = 24;
    /** A grand Hyperwarp's far end as it shatters (seeded as its rift was, so it breaks along the same cracks): shards
     *  flying out and a hole into the End, jagged glass about its edge: {@code [ticks it stays open]}. */
    public static final int MODE_WARP_HOLE = 25;
    /** Guiding Light about its wearer while it lasts: light gathered about their weapon hand: {@code [entity id]}. It opens
     *  with a shaft of light down onto them. */
    public static final int MODE_GUIDE = 26;
    /** A guided blow landing at the position: a streak of light from aux (the wearer's hand) and a star flashing there. */
    public static final int MODE_GUIDE_HIT = 27;
    /**
     * Zero Hook's hook and chain, from the wearer's hand (tail: wearer's id, flight ticks, caught creature's id or -1, what
     * it caught: 0 nothing, 1 a creature, 2 terrain) to the position, where it is going or where it holds.
     */
    public static final int MODE_HOOK = 28;
    /** Zero Hook's chain going back to the wearer's hand from the position, breaking up as it goes (tail: wearer's id). */
    public static final int MODE_HOOK_BACK = 29;
    /** Zero Hook's wave: ice spikes bursting out of the ground in rings out to the radius, then shattering. */
    public static final int MODE_HOOK_WAVE = 30;
    /** Glaciate's ice weapon or shield breaking at the position (radius: how big it was): shards flying out and falling. */
    public static final int MODE_ICE_BREAK = 31;
    /** Glaciate's ice forming at the position (radius: how big): spikes of ice growing together, then gone. */
    public static final int MODE_ICE_FORM = 32;
    /** The Permafrost Bow's great shot let go (pos: the bow's mouth; aux: the way it flies). */
    public static final int MODE_BOW_LAUNCH = 33;
    /** The Permafrost Bow's great shot landing (pos: where; aux: the way it flew; radius: the blast's). */
    public static final int MODE_BOW_IMPACT = 34;
    /** Whiteout's blizzard (pos: the wearer, moved as they go; radius: its reach; tail: the wearer's entity id). */
    public static final int MODE_WHITEOUT = 35;
    /** A great icicle falling in Whiteout's storm (pos: where it lands; radius: 1 if it will stand as a spire, 0 if it blasts). */
    public static final int MODE_ICEFALL = 36;

    /** The Energy Beam gathering before a wearer's brow (pos: where they were; tail: their entity id, the ticks to a full charge). */
    public static final int MODE_BEAM_CHARGE = 37;
    /** ATOMIC gathering about its wearer (pos: where they are, moved as they rise; radius: how far it pulls): {@code [entity id]}. */
    public static final int MODE_ATOMIC_CHARGE = 38;
    /** ATOMIC going off (pos: the ground under it; radius: its reach): {@code [crater radius, how high over pos its middle is]}. */
    public static final int MODE_ATOMIC_BLAST = 39;
    /** A dash of Lightning Rush (pos: where from; aux: the way; radius: how wide it strikes): {@code [entity id, dashes left, ticks left for them, yaw]}. */
    public static final int MODE_RUSH = 40;
    /** Speedblitz switched on (pos: its wearer, moved with them): {@code [entity id]}. */
    public static final int MODE_BLITZ = 41;
    /** Afterimages striking a target one after another (pos: the target; radius: how far off they stand): {@code [entity id, target's id, how many]}. */
    public static final int MODE_ECHO = 42;
    /** The speedblitz itself (pos: the target; radius: how far off the afterimages stand): {@code [entity id, target's id]}. */
    public static final int MODE_BLITZ_FINISH = 43;
    /** Overdrive (pos: its wearer, moved with them; radius: how far it reaches): {@code [entity id]}. */
    public static final int MODE_OVERDRIVE = 44;
    /** Overdrive going into its shot (pos: its wearer; aux: where the cannon points at first; radius: the area's reach before): {@code [entity id]}. */
    public static final int MODE_OVERCHARGE = 45;
    /** Overdrive's shot (pos: the muzzle; aux: the beam; radius: how wide it strikes): {@code [entity id, 1 if it ends on something solid]}. */
    public static final int MODE_OVERBEAM = 46;

    public static int send(ServerPlayer caster, Ability ability, int mode, Vec3 pos, @Nullable Vec3 aux, float radius, int duration, float... tail) {
        return send(caster.serverLevel(), caster, CrownGems.source(ability), mode, pos, aux, radius, duration, tail);
    }

    /** As {@link #send}, and it slams the screen with an impact frame for those near (see {@code GemVisuals.FLAG_IMPACT}). */
    public static int sendImpact(ServerPlayer caster, Ability ability, int mode, Vec3 pos, @Nullable Vec3 aux, float radius, int duration, float... tail) {
        return send(caster.serverLevel(), caster, CrownGems.source(ability), mode, pos, aux, radius, duration, GemVisuals.FLAG_IMPACT, tail);
    }

    public static int send(ServerLevel level, ServerPlayer caster, @Nullable CatastropheGem gem, int mode, Vec3 pos, @Nullable Vec3 aux,
                           float radius, int duration, float... tail) {
        return send(level, caster, gem, mode, pos, aux, radius, duration, 0, level.getRandom().nextLong(), tail);
    }

    /** As {@link #send}, with a seed of the caller's, so two visuals can be drawn from the same random pattern. */
    public static int sendSeeded(ServerPlayer caster, Ability ability, int mode, Vec3 pos, @Nullable Vec3 aux, float radius, int duration,
                                 int flags, long seed, float... tail) {
        return send(caster.serverLevel(), caster, CrownGems.source(ability), mode, pos, aux, radius, duration, flags, seed, tail);
    }

    private static int send(ServerLevel level, ServerPlayer caster, @Nullable CatastropheGem gem, int mode, Vec3 pos, @Nullable Vec3 aux,
                            float radius, int duration, int flags, float[] tail) {
        return send(level, caster, gem, mode, pos, aux, radius, duration, flags, level.getRandom().nextLong(), tail);
    }

    private static int send(ServerLevel level, ServerPlayer caster, @Nullable CatastropheGem gem, int mode, Vec3 pos, @Nullable Vec3 aux,
                            float radius, int duration, int flags, long seed, float[] tail) {
        CrownStyle style = CrownStyle.of(CrownHelper.wornCrown(caster));
        float[] extra = new float[HEADER + tail.length];
        extra[0] = mode;
        if (style.primary() == CrownStyle.GEM_COLORS) extra[1] = -1;
        else rgb(extra, 1, style.primary());
        rgb(extra, 4, style.secondary());
        extra[7] = style.beam();
        System.arraycopy(tail, 0, extra, HEADER, tail.length);
        return GemVisuals.send(level, GemVisuals.Kind.CROWN, gem == null ? CatastropheGem.CELESTIAL_SAPPHIRE : gem, pos, aux, radius, 0, duration,
                seed, flags, extra);
    }

    private static void rgb(float[] out, int at, int color) {
        out[at] = ((color >> 16) & 0xFF) / 255f;
        out[at + 1] = ((color >> 8) & 0xFF) / 255f;
        out[at + 2] = (color & 0xFF) / 255f;
    }

    /** Points relative to an origin, for chains and strikes (at most 24 points). */
    public static float[] points(Vec3 origin, java.util.List<Vec3> points) {
        int count = Math.min(24, points.size());
        float[] tail = new float[count * 3];
        for (int i = 0; i < count; i++) {
            Vec3 p = points.get(i).subtract(origin);
            tail[i * 3] = (float) p.x;
            tail[i * 3 + 1] = (float) p.y;
            tail[i * 3 + 2] = (float) p.z;
        }
        return tail;
    }
}
