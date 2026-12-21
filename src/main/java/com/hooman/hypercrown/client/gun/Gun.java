package com.hooman.hypercrown.client.gun;

import com.hooman.hypercrown.weapon.GunHandling;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * How each gun is held in first person. Points on a model are in its own pixels; places in view are in blocks, x right,
 * y up and z towards you (so forward is negative). Each gun is held by its {@code sight}: at the hip that point sits at
 * {@code hip}, and aiming brings it to {@code ads}, on the line of sight.
 */
public enum Gun {
    DIAMONDBACK(GunHandling.DIAMONDBACK, 0.36f, px(8, 16, 23), new Vector3f(0.25f, -0.2f, -0.44f), new Vector3f(0, 0, -0.26f),
            px(8, 3, 19.6f), px(8, 5.4f, -3.2f), px(8, 2, 13), px(8, 10, -16.6f), 6, 0x7FE8FF),
    // Sighted through the scope on the tube's upper left, so the tube sits off to the right when aimed.
    EVENT_HORIZON(GunHandling.EVENT_HORIZON, 0.42f, px(2.5f, 13, 17), new Vector3f(0.16f, -0.21f, -0.62f), new Vector3f(0, 0, -0.32f),
            px(8, 1.5f, 12.8f), px(8, 2.5f, 0.25f), px(8, 9, 32.5f), px(8, 9, -16.4f), 7, 0xC77BFF),
    // Not a gun to look at: a spyglass in one hand, held by its handle (rightGrip), with no off hand. Its sight is the
    // middle of the glass, brought before the eye so the frame fills the view (see GunView.helioTransform).
    HELIOSCOPE(GunHandling.HELIOSCOPE, 0.38f, px(8, 13, 8), new Vector3f(0.42f, -0.4f, -0.68f), new Vector3f(0, 0, -helioDistance()),
            px(8, 1.5f, 8), null, null, px(8, 13, 8), 6, 0xFFC34A);

    /** The Helioscope's frame and glass, half their width in the model's pixels (tools/texgen/weapon_models.py). */
    public static final float HELIO_FRAME_HALF = 6, HELIO_GLASS_HALF = 4.5f;
    /** How far the frame's corners reach when aimed, from the middle of the screen, as a share of half its height. */
    public static final float HELIO_REACH = 0.9f;
    /**
     * How far before the eye the Helioscope's glass is held when aimed, for its corners to reach HELIO_REACH. The hand is
     * drawn with a 70 degree field of view, whatever the game's is set to. (Called while the constants are made, before
     * the fields above are set, so it spells out their values: 6 pixels, 0.38 scale, 0.9 reach.)
     */
    private static float helioDistance() {
        double halfDiagonal = 6 / 16.0 * 0.38 * Math.sqrt(2);
        return (float) (halfDiagonal / (0.9 * Math.tan(Math.toRadians(35))));
    }

    public final int id;
    public final float scale;
    public final Vector3f sight, hip, ads, rightGrip, leftGrip, muzzle;
    /** Where the off hand goes to load the next round; null for a gun that doesn't reload. */
    public final Vector3f loadPort;
    public final int aimTicks, flash;

    Gun(int id, float scale, Vector3f sight, Vector3f hip, Vector3f ads, Vector3f rightGrip, Vector3f leftGrip, Vector3f loadPort,
        Vector3f muzzle, int aimTicks, int flash) {
        this.id = id;
        this.scale = scale;
        this.sight = sight;
        this.hip = hip;
        this.ads = ads;
        this.rightGrip = rightGrip;
        this.leftGrip = leftGrip;
        this.loadPort = loadPort;
        this.muzzle = muzzle;
        this.aimTicks = aimTicks;
        this.flash = flash;
    }

    private static Vector3f px(float x, float y, float z) { return new Vector3f(x, y, z); }

    public static Gun of(ItemStack stack) {
        int id = GunHandling.gun(stack);
        return id < 0 ? null : values()[id];
    }

    public static Gun byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : null;
    }
}
