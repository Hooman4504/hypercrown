package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.CraterProfile;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.GemVisualPayload;
import net.minecraft.world.phys.Vec3;

/** One active gem effect on this client, built from a server visual event. */
final class FxEffect {
    final int id;
    final GemVisuals.Kind kind;
    final CatastropheGem gem;
    final int flags;
    final Vec3 aux;
    final float radius, radius2;
    final int duration;
    final long startTick;
    final long seed;
    final float[] extra;
    private Vec3 position, previous;
    private long movedAt;
    private CraterProfile crater;
    /** What its painter worked out once and keeps (the slam's ice: where each spray stands, see HookFxPainters). */
    Object cache;

    FxEffect(GemVisualPayload p, GemVisuals.Kind kind, CatastropheGem gem) {
        this.id = p.id();
        this.kind = kind;
        this.gem = gem;
        this.flags = p.flags();
        this.position = new Vec3(p.x(), p.y(), p.z());
        this.previous = position;
        this.aux = new Vec3(p.ax(), p.ay(), p.az());
        this.radius = finite(p.radius());
        this.radius2 = finite(p.radius2());
        this.duration = Math.max(1, Math.min(24_000, p.duration()));
        this.startTick = p.startTick();
        this.seed = p.seed();
        this.extra = p.extra();
    }

    private static float finite(float v) { return Float.isFinite(v) ? Math.max(0, Math.min(512, v)) : 0; }

    void moveTo(Vec3 target, long now) {
        previous = position(now, 0);
        position = target;
        movedAt = now;
    }

    /** Position, smoothed over the 5 ticks between server updates for moving effects. */
    Vec3 position(long now, float partial) {
        double t = Math.max(0, Math.min(1, (now - movedAt + partial) / 5.0));
        return previous.lerp(position, t);
    }

    float age(long now, float partial) { return now - startTick + partial; }

    boolean expired(long now) { return now - startTick > duration + 2 || now < startTick - 200; }

    boolean has(int flag) { return (flags & flag) != 0; }

    float extra(int index, float fallback) { return extra != null && index < extra.length && Float.isFinite(extra[index]) ? extra[index] : fallback; }

    /** The crater shape the server carved (same profile, same seed), or null if no crater was carved. */
    CraterProfile crater() {
        if (crater == null && radius2 > 0) {
            int r = Math.round(extra(0, radius2));
            int d = Math.round(extra(1, 3));
            if (r > 0 && r <= 25 && d > 0 && d <= 12) crater = new CraterProfile(r, d, seed);
        }
        return crater;
    }
}
