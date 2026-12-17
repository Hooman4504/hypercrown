package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.network.GemVisualPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server-side sender for gem visuals. Gameplay never depends on anything here: it only tells nearby clients what to
 * draw. Effects that last longer than two seconds are remembered and re-announced every second to players in range,
 * so players who arrive late (or return from another dimension) still see them; clients treat a repeated start as
 * idempotent. Packets go only to players in the effect's level within its viewing range.
 */
public final class GemVisuals {
    /** Visual families; the client picks a gem-specific shader treatment for each. */
    public enum Kind { CHANNEL, RING, BURST, ZONE, ARC, PROC, SWALLOW, WEAPON, /** A crown ability (see CrownVisuals). */ CROWN }

    public static final byte START = 0, UPDATE = 1, END = 2;
    public static final int FLAG_ENHANCED = 1, FLAG_GLASS = 2, FLAG_ABSORBED = 4, FLAG_SUNLIT = 8;
    /** The effect slams the screen with an impact frame for viewers close enough. */
    public static final int FLAG_IMPACT = 16;
    /** The rift is a Void Reaper slash ({@link RiftProfile#SLASH}), not the Void Emerald's cut. */
    public static final int FLAG_SLASH = 32;
    /** The Apocalyptic Ruby's blast ({@link RubyBlast}), not its ultimate. */
    public static final int FLAG_BLAST = 64;
    private static final int RESYNC_INTERVAL = 20;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);
    private static final Map<Integer, Active> ACTIVE = new HashMap<>();

    private GemVisuals() {}

    /** Builder-free entry point: every field the client needs. Returns the instance id. */
    public static int send(ServerLevel level, Kind kind, CatastropheGem gem, Vec3 pos, @Nullable Vec3 aux,
                           float radius, float radius2, int duration, long seed, int flags, @Nullable float[] extra) {
        return send(level, kind, gem, pos, aux, radius, radius2, duration, seed, flags, extra, level.getGameTime());
    }

    /** As above, for an effect that clients should draw as already {@code level.getGameTime() - startTick} ticks old. */
    public static int send(ServerLevel level, Kind kind, CatastropheGem gem, Vec3 pos, @Nullable Vec3 aux,
                           float radius, float radius2, int duration, long seed, int flags, @Nullable float[] extra, long startTick) {
        int id = NEXT_ID.getAndIncrement();
        Vec3 a = aux == null ? Vec3.ZERO : aux;
        GemVisualPayload payload = new GemVisualPayload(id, (byte) kind.ordinal(), (byte) gem.ordinal(), START, (byte) flags,
                level.dimension().location(), pos.x, pos.y, pos.z, (float) a.x, (float) a.y, (float) a.z,
                radius, radius2, Math.max(1, duration), startTick, seed, extra == null ? new float[0] : extra);
        double range = viewRange(kind, pos, a, radius);
        PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, range, payload);
        if (duration > 40) ACTIVE.put(id, new Active(level, payload, range, startTick + duration));
        return id;
    }

    public static int channel(ServerLevel level, CatastropheGem gem, Vec3 pos, Vec3 aux, float radius, int ticks, boolean enhanced) {
        return channel(level, gem, pos, aux, radius, 0, ticks, enhanced);
    }

    /** A channel with one number for its painter: the Celestial Sapphire's reads it as the size of its falling star. */
    public static int channel(ServerLevel level, CatastropheGem gem, Vec3 pos, Vec3 aux, float radius, float radius2, int ticks, boolean enhanced) {
        return send(level, Kind.CHANNEL, gem, pos, aux, radius, radius2, ticks, level.getRandom().nextLong(),
                enhanced ? FLAG_ENHANCED : 0, null);
    }

    public static void ring(ServerLevel level, CatastropheGem gem, Vec3 center, float radius, int ticks) {
        send(level, Kind.RING, gem, center, null, radius, 0, ticks, 0, 0, null);
    }

    public static int zone(ServerLevel level, CatastropheGem gem, Vec3 center, float radius, int ticks, boolean enhanced,
                           @Nullable float[] extra) {
        return send(level, Kind.ZONE, gem, center, null, radius, 0, ticks, level.getRandom().nextLong(),
                enhanced ? FLAG_ENHANCED : 0, extra);
    }

    /** A small on-hit flash for socket and forged-weapon procs. */
    public static void proc(ServerLevel level, CatastropheGem gem, Vec3 pos, float size) {
        send(level, Kind.PROC, gem, pos, null, size, 0, 12, level.getRandom().nextLong(), 0, null);
    }

    /** Lightning between consecutive points (at most 32 points). */
    public static void arc(ServerLevel level, CatastropheGem gem, List<Vec3> points, boolean absorbed) {
        if (points.size() < 2) return;
        int count = Math.min(32, points.size());
        Vec3 origin = points.get(0);
        float[] extra = new float[count * 3];
        for (int i = 0; i < count; i++) {
            Vec3 p = points.get(i).subtract(origin);
            extra[i * 3] = (float) p.x; extra[i * 3 + 1] = (float) p.y; extra[i * 3 + 2] = (float) p.z;
        }
        double span = 0;
        for (Vec3 p : points) span = Math.max(span, p.distanceTo(origin));
        send(level, Kind.ARC, gem, origin, null, (float) span, 0, 10, level.getRandom().nextLong(),
                absorbed ? FLAG_ABSORBED : 0, extra);
    }

    /** Moves a persistent effect (the wandering tornado). */
    public static void move(int id, Vec3 center) {
        Active active = ACTIVE.get(id);
        if (active == null) return;
        GemVisualPayload start = active.start;
        active.start = new GemVisualPayload(start.id(), start.kind(), start.gem(), START, start.flags(), start.dimension(),
                center.x, center.y, center.z, start.ax(), start.ay(), start.az(), start.radius(), start.radius2(),
                start.duration(), start.startTick(), start.seed(), start.extra());
        GemVisualPayload update = new GemVisualPayload(start.id(), start.kind(), start.gem(), UPDATE, start.flags(), start.dimension(),
                center.x, center.y, center.z, 0, 0, 0, 0, 0, 0, 0, 0, new float[0]);
        PacketDistributor.sendToPlayersNear(active.level, null, center.x, center.y, center.z, active.range, update);
    }

    /** Ends an effect early (cancelled channel, dissipated tornado). Safe to call for unknown or expired ids. */
    public static void end(ServerLevel level, int id) {
        if (id <= 0) return;
        Active active = ACTIVE.remove(id);
        GemVisualPayload end = new GemVisualPayload(id, (byte) 0, (byte) 0, END, (byte) 0, level.dimension().location(),
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, new float[0]);
        if (active != null) {
            PacketDistributor.sendToPlayersNear(level, null, active.start.x(), active.start.y(), active.start.z(), active.range, end);
        } else {
            PacketDistributor.sendToPlayersInDimension(level, end);
        }
    }

    /** Re-announces long effects for late viewers and forgets expired ones. Called once per level per tick. */
    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Active> iterator = ACTIVE.values().iterator();
        while (iterator.hasNext()) {
            Active active = iterator.next();
            if (active.level != level) continue;
            if (now >= active.endTick) { iterator.remove(); continue; }
            if ((now - active.start.startTick()) % RESYNC_INTERVAL == 0 && now != active.start.startTick())
                PacketDistributor.sendToPlayersNear(level, null, active.start.x(), active.start.y(), active.start.z(),
                        active.range, active.start);
        }
    }

    public static void clear() { ACTIVE.clear(); }

    private static double viewRange(Kind kind, Vec3 pos, Vec3 aux, float radius) {
        double extent = radius;
        if (kind == Kind.BURST || kind == Kind.CHANNEL || kind == Kind.CROWN) extent = Math.max(extent, aux.length()); // line effects
        return Math.max(48, Math.min(320, extent + 128));
    }

    private static final class Active {
        private final ServerLevel level;
        private GemVisualPayload start;
        private final double range;
        private final long endTick;

        private Active(ServerLevel level, GemVisualPayload start, double range, long endTick) {
            this.level = level; this.start = start; this.range = range; this.endTick = endTick;
        }
    }
}
