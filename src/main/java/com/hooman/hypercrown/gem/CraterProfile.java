package com.hooman.hypercrown.gem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Deterministic, bounded impact-crater shape shared by the server (which carves it through {@link GemTerrain})
 * and the client (which draws the matching rim and fractures). Pure math: no Minecraft classes, safe on both sides.
 *
 * <p>The shape has a sharp central basin, an uneven bowl, a jagged rim whose radius varies with angle (never beyond
 * {@code radius}), and radial fracture spokes that run from the bowl out to the rim. The bowl depth is scaled so the
 * total number of blocks the crater may remove never exceeds the original uniform radial profile of the same radius
 * and depth, so the new shape is more violent without destroying more terrain.
 */
public final class CraterProfile {
    private static final int RIM_BINS = 72;
    /** Vertical search for the surface below the impact point; the carve never scans further than this. */
    public static final int SURFACE_SCAN = 12;

    public final int radius;
    public final int depth;
    public final long seed;
    private final double[] rim = new double[RIM_BINS];
    private final double[] spokes;
    private final double bowlScale;

    public CraterProfile(int radius, int depth, long seed) {
        this.radius = Math.max(1, radius);
        this.depth = Math.max(1, depth);
        this.seed = seed;
        // Jagged rim: two octaves of periodic noise plus occasional sharp notches, kept within [0.78R, R].
        double[] coarse = periodic(seed ^ 0x51ED2701L, 9);
        double[] fine = periodic(seed ^ 0x2F6B33C1L, 23);
        for (int i = 0; i < RIM_BINS; i++) {
            double a = (double) i / RIM_BINS;
            double jag = 0.62 * sample(coarse, a) + 0.38 * sample(fine, a);
            if (unit(seed, i, 911) > 0.86) jag = Math.min(1, jag + 0.45); // notch
            rim[i] = this.radius * (1.0 - 0.22 * jag);
        }
        int spokeCount = this.radius < 6 ? 0 : 5 + (int) Math.floor(unit(seed, 3, 7) * 4);
        spokes = new double[spokeCount];
        for (int i = 0; i < spokeCount; i++)
            spokes[i] = (i + 0.25 + 0.5 * unit(seed, i, 41)) * Math.PI * 2 / spokeCount;
        // Shrink the bowl until the profile removes no more than the legacy uniform crater would.
        long legacy = legacyVolume(this.radius, this.depth);
        double scale = 1.0;
        while (scale > 0.2 && volume(scale) > legacy) scale -= 0.05;
        bowlScale = scale;
    }

    /** Rim radius (in blocks from the center) at this angle in radians; always in (0.78R, R]. */
    public double rimRadius(double angle) {
        double a = angle / (Math.PI * 2);
        a -= Math.floor(a);
        double x = a * RIM_BINS;
        int i0 = (int) Math.floor(x) % RIM_BINS;
        int i1 = (i0 + 1) % RIM_BINS;
        double f = x - Math.floor(x);
        return rim[i0] * (1 - f) + rim[i1] * f;
    }

    /** Angles (radians) of the radial fracture spokes. */
    public double[] spokeAngles() { return spokes.clone(); }

    /** True if this column lies on a radial fracture spoke (about 1.5 blocks wide). */
    public boolean onSpoke(int dx, int dz) {
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r < 1.5 || spokes.length == 0) return false;
        double angle = Math.atan2(dz, dx);
        for (double spoke : spokes) {
            double diff = Math.abs(wrap(angle - spoke));
            if (diff * r < 0.75) return true;
        }
        return false;
    }

    /** Blocks to remove below the surface in this column (0 = untouched). */
    public int depthAt(int dx, int dz) {
        return depthAt(dx, dz, bowlScale);
    }

    private int depthAt(int dx, int dz, double scale) {
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r > radius) return 0;
        double rim = rimRadius(Math.atan2(dz, dx));
        boolean spoke = onSpoke(dx, dz);
        if (r > rim) {
            if (!spoke) return 0;
            // A fracture continues past the bowl to the outer radius, shallower as it goes.
            double t = (r - rim) / Math.max(1.0, radius - rim + 1);
            return Math.max(1, (int) Math.round(depth * 0.35 * (1 - t)));
        }
        double t = r / rim;
        double bowl = (1 - t * t) * (0.8 + 0.4 * unit(seed, dx, dz));       // uneven bowl
        double basin = 0.8 * Math.pow(Math.max(0, 1 - t / 0.3), 2);          // sharp central basin
        double value = depth * (scale * bowl + basin) + (spoke ? 1 : 0);
        return Math.max(1, Math.min(maxDepth(), (int) Math.round(value)));
    }

    /** Blocks to clear above the impact level in this column (never more than the legacy profile cleared). */
    public int clearAbove(int dx, int dz) {
        int d = depthAt(dx, dz);
        if (d == 0) return 0;
        return Math.min(legacyDepth(radius, depth, dx, dz), d) + 3;
    }

    /** Deepest column the profile can produce. */
    public int maxDepth() { return (int) Math.ceil(depth * 2.0) + 1; }

    /** True if the column is inside the bowl (not a fracture outside the rim). */
    public boolean inBowl(int dx, int dz) {
        double r = Math.sqrt(dx * dx + dz * dz);
        return r <= radius && r <= rimRadius(Math.atan2(dz, dx));
    }

    /** Columns that can be touched, ordered from the center outward (so a block budget trims the edge first). */
    public List<int[]> columnsCenterOut() {
        List<int[]> list = new ArrayList<>();
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++)
                if (x * x + z * z <= radius * radius && depthAt(x, z) > 0) list.add(new int[]{x, z});
        list.sort(Comparator.<int[]>comparingInt(c -> c[0] * c[0] + c[1] * c[1])
                .thenComparingDouble(c -> Math.atan2(c[1], c[0])));
        return list;
    }

    /** Total blocks the profile may remove (below the surface plus clearance above the impact level). */
    public long volume() { return volume(bowlScale); }

    private long volume(double scale) {
        long total = 0;
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) {
                int d = depthAt(x, z, scale);
                if (d > 0) total += d + Math.min(legacyDepth(radius, depth, x, z), d) + 3;
            }
        return total;
    }

    /** Column depth of the original uniform radial crater, kept as the destruction ceiling. */
    public static int legacyDepth(int radius, int depth, int dx, int dz) {
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > radius) return 0;
        return Math.max(1, (int) Math.ceil(depth * (1 - distance / (radius + 1.0))));
    }

    /** Blocks the original crater could remove (column depth below plus depth + 3 above). */
    public static long legacyVolume(int radius, int depth) {
        long total = 0;
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) {
                int d = legacyDepth(radius, depth, x, z);
                if (d > 0) total += d + d + 3;
            }
        return total;
    }

    // ------------------------------------------------------------------ deterministic noise

    private static double[] periodic(long seed, int points) {
        double[] values = new double[points];
        for (int i = 0; i < points; i++) values[i] = unit(seed, i, 0);
        return values;
    }

    private static double sample(double[] values, double a) {
        double x = a * values.length;
        int i0 = (int) Math.floor(x) % values.length;
        int i1 = (i0 + 1) % values.length;
        double f = x - Math.floor(x);
        f = f * f * (3 - 2 * f);
        return values[i0] * (1 - f) + values[i1] * f;
    }

    /** Hash of (seed, a, b) to [0, 1). */
    public static double unit(long seed, int a, int b) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xC2B2AE3D27D4EB4FL + b * 0x165667B19E3779F9L;
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33; h *= 0xC4CEB9FE1A85EC53L; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static double wrap(double angle) {
        while (angle > Math.PI) angle -= Math.PI * 2;
        while (angle < -Math.PI) angle += Math.PI * 2;
        return angle;
    }
}
