package com.hooman.hypercrown.pocket;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where everything in the pocket dimension is (the Void Emerald's third move; see {@link PocketGateways}). Every
 * player's pocket is in the one dimension, {@code hypercrown:pocket}, each in its own cell along the x axis
 * {@link #SPACING} blocks from the next: a floor {@link #SIZE} blocks square around x = cell × SPACING, z = 0, with an
 * invisible wall standing at its edge all the way up. The floor itself is the dimension's only layer of terrain
 * ({@code pocket_floor}, drawn as nothing), so it is everywhere; only the walls make a pocket. Client and server both
 * work these out from a position alone, so nothing about the layout is ever sent.
 *
 * <p>In each pocket, near its middle, stands its way out: a gateway that is always open, facing south, with the
 * arrival spot a few blocks in front of it.</p>
 */
public final class PocketDimension {
    private PocketDimension() {}

    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, HypercrownMod.id("pocket"));

    /** How far apart pockets are, middle to middle. */
    public static final int SPACING = 4096;
    /** How wide a pocket's floor is, each way. */
    public static final int SIZE = 256, HALF = SIZE / 2;
    /** The top of the floor (the floor block is at y 0, the bottom of the dimension). */
    public static final double FLOOR = 1;
    /** Half a gateway's height (tip to tip) and half its width at the middle, fully open. */
    public static final double GATE_HALF_HEIGHT = 1.5, GATE_HALF_WIDTH = 0.75;
    /** Which way the way out faces: south, toward the arrival spot. */
    public static final Vec3 EXIT_FACING = new Vec3(0, 0, 1);
    private static final double EXIT_Z = -2.5, ARRIVE_Z = 1.5;

    /** The dimension pockets are in: {@link #LEVEL}, except while a test has another stand in for it. */
    private static ResourceKey<Level> key = LEVEL;

    public static ResourceKey<Level> key() {
        return key;
    }

    /**
     * Tests only: the test server makes only the vanilla dimensions (it leaves out those added as data, as this one is),
     * so one of them stands in for the pocket dimension while a test runs. Null puts the real one back.
     */
    public static void standIn(@Nullable ResourceKey<Level> level) {
        key = level == null ? LEVEL : level;
    }

    public static boolean is(@Nullable Level level) {
        return level != null && level.dimension() == key;
    }

    /** The pocket a point is in (or nearest to). */
    public static int cellAt(double x) {
        return (int) Math.floorDiv((long) Math.floor(x) + SPACING / 2, (long) SPACING);
    }

    public static double middleX(int cell) {
        return (double) cell * SPACING;
    }

    /** Whether a box lies within a pocket's walls. */
    public static boolean within(AABB box, int cell) {
        double x = middleX(cell);
        return box.minX >= x - HALF && box.maxX <= x + HALF && box.minZ >= -HALF && box.maxZ <= HALF;
    }

    public static boolean within(double px, double pz, int cell) {
        double x = middleX(cell);
        return px >= x - HALF && px < x + HALF && pz >= -HALF && pz < HALF;
    }

    /** The middle of a pocket's way out. */
    public static Vec3 exit(int cell) {
        return new Vec3(middleX(cell) + 0.5, FLOOR + GATE_HALF_HEIGHT + 0.1, EXIT_Z);
    }

    /** Where those who come into a pocket arrive, facing away from its way out. */
    public static Vec3 arrival(int cell) {
        return new Vec3(middleX(cell) + 0.5, FLOOR, ARRIVE_Z);
    }

    /** The space a gateway takes up: what touches it goes through. */
    public static AABB gateBox(Vec3 middle, Vec3 facing) {
        Vec3 across = across(facing);
        double x = Math.abs(across.x) * GATE_HALF_WIDTH + Math.abs(facing.x) * 0.3;
        double z = Math.abs(across.z) * GATE_HALF_WIDTH + Math.abs(facing.z) * 0.3;
        return new AABB(middle.x - x, middle.y - GATE_HALF_HEIGHT, middle.z - z, middle.x + x, middle.y + GATE_HALF_HEIGHT, middle.z + z);
    }

    /** The level direction along a gateway's face, across its opening. */
    public static Vec3 across(Vec3 facing) {
        Vec3 flat = new Vec3(facing.x, 0, facing.z);
        if (flat.lengthSqr() < 1e-6) flat = EXIT_FACING;
        flat = flat.normalize();
        return new Vec3(-flat.z, 0, flat.x);
    }

    // ------------------------------------------------------------------ the walls

    private static final Map<Integer, VoxelShape> WALLS = new ConcurrentHashMap<>();

    /** Everything outside a pocket's walls, as one collision shape (as the world border's is). */
    private static VoxelShape wall(int cell) {
        return WALLS.computeIfAbsent(cell, c -> {
            double x = middleX(c);
            return Shapes.join(Shapes.INFINITY, Shapes.box(x - HALF, Double.NEGATIVE_INFINITY, -HALF, x + HALF, Double.POSITIVE_INFINITY, HALF),
                    BooleanOp.ONLY_FIRST);
        });
    }

    /**
     * What an entity moving in the pocket dimension collides with: as well as the blocks and the rest, the walls of the
     * pocket it is in, once it is reaching for one (from {@code mixin.EntityMixin}, on both sides). Something already
     * outside its walls isn't trapped there; {@link PocketGateways} brings it back.
     */
    public static List<VoxelShape> withWalls(@Nullable Entity entity, Level level, AABB reach, List<VoxelShape> colliders) {
        if (entity == null || !is(level)) return colliders;
        AABB own = entity.getBoundingBox();
        int cell = cellAt((own.minX + own.maxX) / 2);
        if (!within(own, cell) || within(reach, cell)) return colliders;
        List<VoxelShape> with = new ArrayList<>(colliders.size() + 1);
        with.addAll(colliders);
        with.add(wall(cell));
        return with;
    }
}
