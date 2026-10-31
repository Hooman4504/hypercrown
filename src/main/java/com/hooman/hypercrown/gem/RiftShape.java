package com.hooman.hypercrown.gem;

import net.minecraft.world.phys.Vec3;

/**
 * A rift's geometry, shared by the server (which blocks and entities it takes) and the client (what it draws), so the
 * damage always matches the visual. The rift is a crescent: tallest in the middle, tapering to sharp tips that trail
 * behind its center and droop below it. It starts narrow and tears wider over the {@link RiftProfile}'s opening
 * distance. It is level unless given a roll (the Void Reaper's slashes are angled). The taper must match
 * {@code gem_rift.fsh}.
 */
public final class RiftShape {
    private final Vec3 origin, axis, right, normal;
    private final RiftProfile profile;

    public RiftShape(Vec3 origin, Vec3 direction) {
        this(origin, direction, RiftProfile.GEM, 0);
    }

    public RiftShape(Vec3 origin, Vec3 direction, RiftProfile profile, double roll) {
        this.origin = origin;
        this.axis = direction.normalize();
        this.profile = profile;
        Vec3 level = rightOf(axis), up = level.cross(axis).normalize();
        this.right = level.scale(Math.cos(roll)).add(up.scale(Math.sin(roll))).normalize();
        this.normal = right.cross(axis).normalize();
    }

    /** The rift's horizontal span: level whatever the pitch, so looking up or down tilts it but never rolls it. */
    public static Vec3 rightOf(Vec3 axis) {
        Vec3 right = axis.cross(new Vec3(0, 1, 0));
        return right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
    }

    public RiftProfile profile() { return profile; }
    public Vec3 origin() { return origin; }
    public Vec3 axis() { return axis; }
    public Vec3 right() { return right; }
    public Vec3 normal() { return normal; }
    public Vec3 at(double s) { return origin.add(axis.scale(s)); }

    public double along(Vec3 point) { return point.subtract(origin).dot(axis); }

    /** How far along the axis the rift's center has travelled when its trailing edge reaches {@code point}. */
    public double arrival(Vec3 point) {
        Vec3 d = point.subtract(origin);
        double s = d.dot(axis);
        double x = Math.min(1, Math.abs(d.dot(right)) / profile.halfWidth(s));
        return s + profile.halfWidth(s) * GemTuning.VOID_TIP_SWEEP * x * x;
    }

    /** True if {@code point} is inside the crescent at its distance along the axis, grown by the given margins. */
    public boolean inLens(Vec3 point, double marginWidth, double marginHeight) {
        Vec3 d = point.subtract(origin);
        double s = d.dot(axis);
        double halfWidth = profile.halfWidth(s);
        double x = Math.max(0, Math.abs(d.dot(right)) - marginWidth) / halfWidth;
        if (x > 1) return false;
        double droop = halfWidth * GemTuning.VOID_TIP_DROOP * x * x;
        return Math.abs(d.dot(normal) + droop) <= profile.halfHeight(s) * Math.pow(1 - x * x, 1.2) + marginHeight;
    }
}
