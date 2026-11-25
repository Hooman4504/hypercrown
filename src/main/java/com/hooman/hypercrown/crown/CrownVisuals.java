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

    public static int send(ServerPlayer caster, Ability ability, int mode, Vec3 pos, @Nullable Vec3 aux, float radius, int duration, float... tail) {
        return send(caster.serverLevel(), caster, CrownGems.source(ability), mode, pos, aux, radius, duration, tail);
    }

    public static int send(ServerLevel level, ServerPlayer caster, @Nullable CatastropheGem gem, int mode, Vec3 pos, @Nullable Vec3 aux,
                           float radius, int duration, float... tail) {
        CrownStyle style = CrownStyle.of(CrownHelper.wornCrown(caster));
        float[] extra = new float[HEADER + tail.length];
        extra[0] = mode;
        if (style.primary() == CrownStyle.GEM_COLORS) extra[1] = -1;
        else rgb(extra, 1, style.primary());
        rgb(extra, 4, style.secondary());
        extra[7] = style.beam();
        System.arraycopy(tail, 0, extra, HEADER, tail.length);
        return GemVisuals.send(level, GemVisuals.Kind.CROWN, gem == null ? CatastropheGem.CELESTIAL_SAPPHIRE : gem, pos, aux, radius, 0, duration,
                level.getRandom().nextLong(), 0, extra);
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
