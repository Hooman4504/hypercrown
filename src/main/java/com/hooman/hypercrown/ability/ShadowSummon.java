package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.block.CrownPedestalBlock;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.ForgedWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Shadow Summon, the Shadow Amethyst's third move (G while the crown is switched to it). The shadows keep three things
 * for the wearer, one of each kind: an item, a creature and a build. They are saved with the player and kept through
 * death.
 *
 * <ul>
 * <li><b>Sneak + G stores.</b> The creature you are looking at, within half the reach (a mob, an animal, a boat or a
 * minecart, with whatever rides it), else the item in your main hand, else, with an empty hand, the block you are
 * looking at is marked as a build's first corner; Sneak + G at a second block takes the box between them (at most
 * {@code maxSize} blocks a side), chests and all, and leaves air. G without sneaking drops a mark; a mark lasts a
 * minute.</li>
 * <li><b>G summons</b> what went in last (then the one before it): an item into your empty hand (else your inventory,
 * else at your feet), a creature where you are looking, a build standing on the face of the block you are looking at.
 * Only into empty space: air, or what a block placed there would replace.</li>
 * </ul>
 *
 * Never a player, a boss, someone else's pet or anything a player rides; never a crown, gem, forged weapon or the dragon
 * egg, nor anything carrying one (a shulker box, a chest in a build, a mob holding it). Builds can't take unbreakable
 * blocks, spawners, vaults, the crown pedestal or anything tagged {@code c:relocation_not_supported}, nor cut a door,
 * bed, double chest or piston in two. Nothing is taken from, or summoned into, a protected place. Storing and summoning
 * spend the cooldown; marking a corner doesn't.
 */
public final class ShadowSummon {
    private ShadowSummon() {}

    /** The three kinds of thing the shadows keep (their ordinals are saved in {@link CrownPlayerData#shadowOrder}). */
    public enum Kind { ITEM, CREATURE, BUILD }

    /** How long a build's first corner stays marked. */
    public static final int CORNER_TICKS = 1200;
    private static final String MSG = "message.hypercrown.shadow_summon.";

    /**
     * The move key. Returns true if something was stored or summoned (the cooldown is spent); false for a corner marked
     * or dropped, a refusal or a cooldown still running.
     */
    /** What a press of the move key came to: only summoning spends the cooldown. */
    public enum Result { NONE, STORED, SUMMONED }

    public static Result use(ServerPlayer p, boolean sneaking, long cooldownLeft) {
        CrownPlayerData d = CrownHelper.data(p);
        BlockPos corner = corner(p, d);
        if (!sneaking && corner != null) {
            dropCorner(p, d);
            tell(p, "corner_dropped");
            return Result.NONE;
        }
        if (!sneaking) {
            if (cooldownLeft > 0) {
                p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                        Component.translatable(Ability.SHADOW_SUMMON.langKey()), CrownHelper.timeLeft(cooldownLeft)), true);
                return Result.NONE;
            }
            return summon(p, d) ? Result.SUMMONED : Result.NONE;
        }
        // Storing is free, whatever the cooldown.
        if (corner != null) return storeBuild(p, d, corner) ? Result.STORED : Result.NONE;
        Entity creature = aimedCreature(p);
        if (creature != null) return storeCreature(p, d, creature) ? Result.STORED : Result.NONE;
        ItemStack held = p.getMainHandItem();
        if (!held.isEmpty()) return storeItem(p, d, held) ? Result.STORED : Result.NONE;
        BlockHitResult block = aimedBlock(p, ClipContext.Block.OUTLINE);
        if (block == null) {
            tell(p, "nothing");
            return Result.NONE;
        }
        if (d.shadowBuild != null) {
            tell(p, "build_full");
            return Result.NONE;
        }
        markCorner(p, d, block.getBlockPos());
        return Result.NONE;
    }

    /** What the shadows keep for a player, named, in the order it comes out (first is next). */
    public static List<Component> names(Player p) {
        CrownPlayerData d = CrownHelper.data(p);
        List<Component> out = new java.util.ArrayList<>();
        for (Kind kind : queue(p)) {
            switch (kind) {
                case ITEM -> {
                    if (d.shadowItem.isEmpty()) continue;
                    out.add(d.shadowItem.getCount() > 1
                            ? Component.translatable(MSG + "item_count", d.shadowItem.getHoverName(), d.shadowItem.getCount())
                            : d.shadowItem.getHoverName());
                }
                case CREATURE -> {
                    if (d.shadowCreature == null) continue;
                    out.add(EntityType.by(d.shadowCreature).<Component>map(EntityType::getDescription)
                            .orElse(Component.translatable(MSG + "something")));
                }
                case BUILD -> {
                    if (d.shadowBuild == null) continue;
                    ListTag size = d.shadowBuild.getList("size", Tag.TAG_INT);
                    out.add(Component.translatable(MSG + "build_named", size.getInt(0), size.getInt(1), size.getInt(2)));
                }
            }
        }
        return out;
    }

    /** "Next out: a sheep, then a sword." (or that the shadows are empty). */
    public static Component contents(Player p) {
        List<Component> names = names(p);
        if (names.isEmpty()) return Component.translatable(MSG + "now_empty");
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) list.append(Component.translatable("hud.hypercrown.shadows.then"));
            list.append(names.get(i));
        }
        return Component.translatable(MSG + "next", list);
    }

    /** What the shadows keep for a player, in the order it comes out (first is next). */
    public static List<Kind> queue(Player p) {
        List<Integer> order = CrownHelper.data(p).shadowOrder;
        java.util.ArrayList<Kind> out = new java.util.ArrayList<>();
        for (int i = order.size() - 1; i >= 0; i--) out.add(Kind.values()[Mth.clamp(order.get(i), 0, Kind.values().length - 1)]);
        return out;
    }

    // ------------------------------------------------------------------ aim

    private static int reach() {
        return HypercrownConfig.SHADOW_SUMMON_REACH.get();
    }

    /** The block the wearer is looking at, within reach, or null. */
    public static @Nullable BlockHitResult aimedBlock(ServerPlayer p, ClipContext.Block shape) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().normalize().scale(reach()));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, end, shape, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    /** The creature the wearer is looking at within half the reach (with a little leeway), nothing in the way, or null. */
    public static @Nullable Entity aimedCreature(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().normalize().scale(reach() / 2.0));
        BlockHitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() == HitResult.Type.BLOCK) end = wall.getLocation();
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : p.level().getEntities(p, new AABB(eye, end).inflate(1.5), ShadowSummon::creature)) {
            AABB box = entity.getBoundingBox().inflate(0.3);
            Optional<Vec3> at = box.contains(eye) ? Optional.of(eye) : box.clip(eye, end);
            if (at.isEmpty()) continue;
            double distance = eye.distanceToSqr(at.get());
            if (distance < bestDistance) {
                best = entity;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** What the creature slot can hold: anything alive, or a boat or minecart; never a player. */
    private static boolean creature(Entity entity) {
        return (entity instanceof LivingEntity || entity instanceof VehicleEntity) && !(entity instanceof Player)
                && entity.isAlive() && !entity.isSpectator();
    }

    // ------------------------------------------------------------------ the item

    private static boolean storeItem(ServerPlayer p, CrownPlayerData d, ItemStack held) {
        if (!d.shadowItem.isEmpty()) {
            tell(p, "item_full", d.shadowItem.getHoverName());
            return false;
        }
        if (forbidden(held.getItem()) || carriesForbidden(held.save(p.registryAccess()))) {
            tell(p, "forbidden", held.getHoverName());
            return false;
        }
        d.shadowItem = held.copy();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        push(d, Kind.ITEM);
        wrap(p, around(handPosition(p), 0.3), false);
        if (d.shadowItem.getCount() > 1) tellAll(p, "stored_items", d.shadowItem.getHoverName(), d.shadowItem.getCount());
        else tellAll(p, "stored_item", d.shadowItem.getHoverName());
        return true;
    }

    private static boolean summonItem(ServerPlayer p, CrownPlayerData d) {
        ItemStack stack = d.shadowItem;
        Component name = stack.getHoverName();
        d.shadowItem = ItemStack.EMPTY;
        pop(d, Kind.ITEM);
        if (p.getMainHandItem().isEmpty()) p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        else if (!p.getInventory().add(stack) && !stack.isEmpty()) {
            ItemEntity dropped = new ItemEntity(p.serverLevel(), p.getX(), p.getY() + 0.2, p.getZ(), stack, 0, 0, 0);
            dropped.setNoPickUpDelay();
            dropped.setTarget(p.getUUID());
            p.serverLevel().addFreshEntity(dropped);
        }
        wrap(p, around(handPosition(p), 0.3), true);
        tellAll(p, "summoned_item", name);
        return true;
    }

    private static Vec3 handPosition(ServerPlayer p) {
        return p.getEyePosition().add(p.getLookAngle().scale(0.6)).add(0, -0.45, 0);
    }

    // ------------------------------------------------------------------ the creature

    private static boolean storeCreature(ServerPlayer p, CrownPlayerData d, Entity entity) {
        if (d.shadowCreature != null) {
            tell(p, "creature_full", creatureName(d.shadowCreature));
            return false;
        }
        String refusal = refusal(p, entity);
        if (refusal != null) {
            tell(p, refusal, entity.getDisplayName());
            return false;
        }
        if (!new GemProtection(p.serverLevel(), p).allows(entity.blockPosition(), 0) || GemProtection.shields(p, entity)) {
            tell(p, "protected");
            return false;
        }
        if (entity.isPassenger()) entity.stopRiding();
        CompoundTag tag = new CompoundTag();
        if (!entity.saveAsPassenger(tag)) {
            tell(p, "refused", entity.getDisplayName());
            return false;
        }
        if (carriesForbidden(tag)) {
            tell(p, "forbidden", entity.getDisplayName());
            return false;
        }
        AABB outline = entity.getBoundingBox();
        for (Entity rider : entity.getPassengers()) outline = outline.minmax(rider.getBoundingBox());
        Component name = entity.getDisplayName();
        for (Entity part : entity.getSelfAndPassengers().toList()) part.discard();
        d.shadowCreature = tag;
        push(d, Kind.CREATURE);
        wrap(p, outline.inflate(0.1), false);
        tellAll(p, "stored_creature", name);
        return true;
    }

    /**
     * Why a creature can't be taken (a message key), or null: not a boss or anything that says it can't be captured,
     * not someone else's pet, nothing a player rides, and the same for whatever rides it.
     */
    private static @Nullable String refusal(ServerPlayer p, Entity entity) {
        for (Entity part : entity.getSelfAndPassengers().toList()) {
            if (part instanceof Player) return "ridden";
            if (GemTargeting.isBoss(part) || part.getType().is(Tags.EntityTypes.CAPTURING_NOT_SUPPORTED)) return "boss";
            if (part instanceof OwnableEntity pet && pet.getOwnerUUID() != null && !pet.getOwnerUUID().equals(p.getUUID())) return "not_yours";
        }
        return null;
    }

    private static boolean summonCreature(ServerPlayer p, CrownPlayerData d) {
        ServerLevel level = p.serverLevel();
        BlockHitResult hit = aimedBlock(p, ClipContext.Block.COLLIDER);
        if (hit == null) {
            tell(p, "no_place", reach());
            return false;
        }
        Entity entity = EntityType.loadEntityRecursive(d.shadowCreature, level, loaded -> loaded);
        if (entity == null) {
            tell(p, "lost", creatureName(d.shadowCreature));
            d.shadowCreature = null;
            pop(d, Kind.CREATURE);
            return false;
        }
        Direction face = hit.getDirection();
        BlockPos at = hit.getBlockPos().relative(face);
        double y = face == Direction.UP ? hit.getLocation().y : face == Direction.DOWN ? at.getY() + 1 - entity.getBbHeight() : at.getY();
        entity.moveTo(at.getX() + 0.5, y, at.getZ() + 0.5, p.getYRot() + 180, 0);
        entity.setYHeadRot(p.getYRot() + 180);
        if (!new GemProtection(level, p).allows(entity.blockPosition(), 0)) {
            tell(p, "protected");
            return false;
        }
        if (!level.noCollision(entity, entity.getBoundingBox())) {
            tell(p, "occupied");
            return false;
        }
        if (!level.tryAddFreshEntityWithPassengers(entity)) {
            // Its own id is somehow taken (a copy is in the world): it comes out as a new one.
            for (Entity part : entity.getSelfAndPassengers().toList()) part.setUUID(Mth.createInsecureUUID(level.getRandom()));
            if (!level.tryAddFreshEntityWithPassengers(entity)) {
                tell(p, "occupied");
                return false;
            }
        }
        d.shadowCreature = null;
        pop(d, Kind.CREATURE);
        AABB outline = entity.getBoundingBox();
        for (Entity rider : entity.getPassengers()) outline = outline.minmax(rider.getBoundingBox());
        wrap(p, outline.inflate(0.1), true);
        tellAll(p, "summoned_creature", entity.getDisplayName());
        return true;
    }

    private static Component creatureName(CompoundTag tag) {
        return EntityType.by(tag).map(EntityType::getDescription).orElse(Component.translatable(MSG + "something"));
    }

    // ------------------------------------------------------------------ the build

    /** The build's first corner, if one is marked in the wearer's dimension and still standing; otherwise drops it. */
    private static @Nullable BlockPos corner(ServerPlayer p, CrownPlayerData d) {
        if (d.shadowCorner == null) return null;
        if (d.shadowCornerDim != p.level().dimension() || CrownHelper.serverTime(p) > d.shadowCornerUntil) {
            dropCorner(p, d);
            return null;
        }
        return d.shadowCorner;
    }

    private static void markCorner(ServerPlayer p, CrownPlayerData d, BlockPos pos) {
        dropCorner(p, d);
        d.shadowCorner = pos.immutable();
        d.shadowCornerDim = p.level().dimension();
        d.shadowCornerUntil = CrownHelper.serverTime(p) + CORNER_TICKS;
        d.shadowCornerFx = box(p, pos, new Vec3i(1, 1, 1), true, CORNER_TICKS);
        p.serverLevel().playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 0.6f);
        tell(p, "corner", HypercrownConfig.SHADOW_SUMMON_MAX_SIZE.get());
    }

    private static void dropCorner(ServerPlayer p, CrownPlayerData d) {
        if (d.shadowCornerFx > 0) GemVisuals.end(p.serverLevel(), d.shadowCornerFx);
        d.shadowCorner = null;
        d.shadowCornerDim = null;
        d.shadowCornerFx = 0;
    }

    private static boolean storeBuild(ServerPlayer p, CrownPlayerData d, BlockPos corner) {
        ServerLevel level = p.serverLevel();
        BlockHitResult hit = aimedBlock(p, ClipContext.Block.OUTLINE);
        if (hit == null) {
            tell(p, "no_corner", reach());
            return false;
        }
        BlockPos other = hit.getBlockPos();
        BlockPos min = new BlockPos(Math.min(corner.getX(), other.getX()), Math.min(corner.getY(), other.getY()), Math.min(corner.getZ(), other.getZ()));
        BlockPos max = new BlockPos(Math.max(corner.getX(), other.getX()), Math.max(corner.getY(), other.getY()), Math.max(corner.getZ(), other.getZ()));
        Vec3i size = new Vec3i(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        int cap = HypercrownConfig.SHADOW_SUMMON_MAX_SIZE.get();
        if (size.getX() > cap || size.getY() > cap || size.getZ() > cap) {
            tell(p, "too_big", size.getX(), size.getY(), size.getZ(), cap);
            return false;
        }
        Component refusal = buildRefusal(p, level, min, max);
        if (refusal != null) {
            p.displayClientMessage(refusal, true);
            return false;
        }
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(level, min, size, true, null);
        CompoundTag tag = template.save(new CompoundTag());
        if (carriesForbidden(tag)) {
            tell(p, "forbidden", Component.translatable(MSG + "the_build"));
            return false;
        }
        take(level, min, max);
        d.shadowBuild = tag;
        push(d, Kind.BUILD);
        dropCorner(p, d);
        wrap(p, blocks(min, size), false);
        tellAll(p, "stored_build", size.getX(), size.getY(), size.getZ());
        return true;
    }

    /** Why the box between these corners can't be taken, or null. */
    private static @Nullable Component buildRefusal(ServerPlayer p, ServerLevel level, BlockPos min, BlockPos max) {
        GemProtection protection = new GemProtection(level, p);
        BoundingBox bounds = BoundingBox.fromCorners(min, max);
        boolean anything = false;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!protection.allows(pos, 0)) return Component.translatable(MSG + "protected");
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            anything = true;
            if (unmovable(level, pos, state)) return Component.translatable(MSG + "unmovable", state.getBlock().getName());
            BlockPos half = otherHalf(pos, state);
            if (half != null && !bounds.isInside(half)) return Component.translatable(MSG + "cut", state.getBlock().getName());
        }
        for (Entity entity : level.getEntitiesOfClass(Entity.class, AABB.encapsulatingFullBlocks(min, max), entity -> !(entity instanceof Player))) {
            anything = true;
            String why = refusal(p, entity);
            if (why == null && GemProtection.shields(p, entity)) why = "protected";
            if (why != null) return Component.translatable(MSG + why, entity.getDisplayName());
        }
        return anything ? null : Component.translatable(MSG + "empty");
    }

    /** Blocks a build can't take: unbreakable ones, spawners, vaults, the dragon egg, the crown pedestal, moving pistons. */
    private static boolean unmovable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getDestroySpeed(level, pos) < 0 || state.is(Tags.Blocks.RELOCATION_NOT_SUPPORTED)
                || state.is(Blocks.SPAWNER) || state.is(Blocks.TRIAL_SPAWNER) || state.is(Blocks.VAULT) || state.is(Blocks.DRAGON_EGG)
                || state.getBlock() instanceof MovingPistonBlock || state.getBlock() instanceof CrownPedestalBlock;
    }

    /** Where the other half of a two-block thing is (a door or tall plant, a bed, a double chest, a piston), or null. */
    private static @Nullable BlockPos otherHalf(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        if (state.hasProperty(BlockStateProperties.BED_PART) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return pos.relative(state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT ? facing : facing.getOpposite());
        }
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(BlockStateProperties.CHEST_TYPE)
                && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE)
            return pos.relative(ChestBlock.getConnectedDirection(state));
        if (state.getBlock() instanceof PistonHeadBlock && state.hasProperty(BlockStateProperties.FACING))
            return pos.relative(state.getValue(BlockStateProperties.FACING).getOpposite());
        if (state.getBlock() instanceof PistonBaseBlock && state.getValue(PistonBaseBlock.EXTENDED))
            return pos.relative(state.getValue(BlockStateProperties.FACING));
        return null;
    }

    /**
     * Takes a build out of the world once it is saved: what it holds is emptied first (so nothing spills), its creatures
     * and things go with it, its blocks become air from the top down without disturbing one another, and then the
     * blocks around it are told once.
     */
    private static void take(ServerLevel level, BlockPos min, BlockPos max) {
        for (Entity entity : level.getEntitiesOfClass(Entity.class, AABB.encapsulatingFullBlocks(min, max), entity -> !(entity instanceof Player)))
            entity.discard();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) Clearable.tryClear(blockEntity);
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = max.getY(); y >= min.getY(); y--)
            for (int x = min.getX(); x <= max.getX(); x++)
                for (int z = min.getZ(); z <= max.getZ(); z++)
                    level.setBlock(pos.set(x, y, z), air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        for (BlockPos edge : BlockPos.betweenClosed(min, max)) {
            boolean outside = edge.getX() == min.getX() || edge.getX() == max.getX() || edge.getY() == min.getY() || edge.getY() == max.getY()
                    || edge.getZ() == min.getZ() || edge.getZ() == max.getZ();
            if (!outside) continue;
            air.updateNeighbourShapes(level, edge, Block.UPDATE_ALL);
            level.blockUpdated(edge, Blocks.AIR);
        }
    }

    private static boolean summonBuild(ServerPlayer p, CrownPlayerData d) {
        ServerLevel level = p.serverLevel();
        BlockHitResult hit = aimedBlock(p, ClipContext.Block.COLLIDER);
        if (hit == null) {
            tell(p, "no_place", reach());
            return false;
        }
        StructureTemplate template = new StructureTemplate();
        template.load(level.holderLookup(Registries.BLOCK), d.shadowBuild);
        Vec3i size = template.getSize();
        BlockPos min = buildOrigin(hit, size);
        String refusal = placeRefusal(p, level, min, size);
        if (refusal != null) {
            tell(p, refusal);
            return false;
        }
        template.placeInWorld(level, min, min, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        d.shadowBuild = null;
        pop(d, Kind.BUILD);
        wrap(p, blocks(min, size), true);
        tellAll(p, "summoned_build");
        return true;
    }

    /**
     * Where a build of this size goes for this aim: standing on the face looked at, centred on the block in front of it
     * (on a wall, against it; on a ceiling, hanging from it).
     */
    public static BlockPos buildOrigin(BlockHitResult hit, Vec3i size) {
        Direction face = hit.getDirection();
        BlockPos at = hit.getBlockPos().relative(face);
        int x = at.getX() - size.getX() / 2, y = at.getY(), z = at.getZ() - size.getZ() / 2;
        switch (face) {
            case DOWN -> y = at.getY() - size.getY() + 1;
            case EAST -> x = at.getX();
            case WEST -> x = at.getX() - size.getX() + 1;
            case SOUTH -> z = at.getZ();
            case NORTH -> z = at.getZ() - size.getZ() + 1;
            default -> { }
        }
        return new BlockPos(x, y, z);
    }

    /** Why a build can't come out here (a message key), or null: it must all be empty space, in the world and unprotected. */
    private static @Nullable String placeRefusal(ServerPlayer p, ServerLevel level, BlockPos min, Vec3i size) {
        BlockPos max = min.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        if (!level.isInWorldBounds(min) || !level.isInWorldBounds(max)) return "occupied";
        GemProtection protection = new GemProtection(level, p);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!protection.allows(pos, 0)) return "protected";
            if (!level.getBlockState(pos).canBeReplaced()) return "occupied";
        }
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.getEntitiesOfClass(Entity.class, area, entity -> (entity instanceof LivingEntity || entity instanceof VehicleEntity)
                && !entity.isSpectator() && entity.isAlive()).isEmpty()) return "occupied";
        return null;
    }

    // ------------------------------------------------------------------ summoning

    /** G: what went in last comes out. */
    private static boolean summon(ServerPlayer p, CrownPlayerData d) {
        d.shadowOrder.removeIf(kind -> kind < 0 || kind >= Kind.values().length || empty(d, Kind.values()[kind]));
        if (d.shadowOrder.isEmpty()) {
            tell(p, "empty_shadows");
            return false;
        }
        return switch (Kind.values()[d.shadowOrder.get(d.shadowOrder.size() - 1)]) {
            case ITEM -> summonItem(p, d);
            case CREATURE -> summonCreature(p, d);
            case BUILD -> summonBuild(p, d);
        };
    }

    private static boolean empty(CrownPlayerData d, Kind kind) {
        return switch (kind) {
            case ITEM -> d.shadowItem.isEmpty();
            case CREATURE -> d.shadowCreature == null;
            case BUILD -> d.shadowBuild == null;
        };
    }

    private static void push(CrownPlayerData d, Kind kind) {
        d.shadowOrder.remove(Integer.valueOf(kind.ordinal()));
        d.shadowOrder.add(kind.ordinal());
    }

    private static void pop(CrownPlayerData d, Kind kind) {
        d.shadowOrder.remove(Integer.valueOf(kind.ordinal()));
    }

    // ------------------------------------------------------------------ forbidden things

    private static Set<String> forbiddenIds;

    /** Never kept in the shadows: crowns, catastrophe gems, forged weapons and the dragon egg. */
    public static boolean forbidden(Item item) {
        return item instanceof CatastropheGemItem || item instanceof ForgedWeapon || item == Items.DRAGON_EGG
                || CrownHelper.isCrown(item.getDefaultInstance());
    }

    /** Whether saved data (an item, a creature, a build) holds a forbidden item anywhere inside it. */
    public static boolean carriesForbidden(Tag tag) {
        if (forbiddenIds == null) {
            Set<String> ids = new HashSet<>();
            for (Item item : BuiltInRegistries.ITEM) if (forbidden(item)) ids.add(BuiltInRegistries.ITEM.getKey(item).toString());
            forbiddenIds = ids;
        }
        return carries(tag, 0);
    }

    private static boolean carries(Tag tag, int depth) {
        if (depth > 64) return false;
        if (tag instanceof CompoundTag compound) {
            if (compound.contains("id", Tag.TAG_STRING) && forbiddenIds.contains(compound.getString("id"))) return true;
            for (String key : compound.getAllKeys()) {
                Tag child = compound.get(key);
                if ((child instanceof CompoundTag || child instanceof ListTag) && carries(child, depth + 1)) return true;
            }
        } else if (tag instanceof ListTag list && (list.getElementType() == Tag.TAG_COMPOUND || list.getElementType() == Tag.TAG_LIST)) {
            for (Tag child : list) if (carries(child, depth + 1)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ visuals and messages

    /** A marked corner's outline, for everyone near; its wearer also sees the box run from it to where they look. */
    private static int box(ServerPlayer p, BlockPos min, Vec3i size, boolean marking, int ticks) {
        int id = p.getId();
        return CrownVisuals.send(p, Ability.SHADOW_SUMMON, CrownVisuals.MODE_SHADOW_BOX, Vec3.atLowerCornerOf(min),
                new Vec3(size.getX(), size.getY(), size.getZ()), (float) Math.max(2, Math.max(size.getX(), Math.max(size.getY(), size.getZ()))), ticks,
                marking ? 1 : 0, id & 0xFFFF, id >>> 16, HypercrownConfig.SHADOW_SUMMON_MAX_SIZE.get(), reach(), 0);
    }

    /** Something going into the shadows (or, {@code arriving}, coming out): a box of ink about it, folding away or unfolding. */
    private static void wrap(ServerPlayer p, AABB box, boolean arriving) {
        Vec3 size = new Vec3(box.getXsize(), box.getYsize(), box.getZsize()), at = box.getCenter();
        float side = (float) Math.max(size.x, Math.max(size.y, size.z));
        CrownVisuals.send(p, Ability.SHADOW_SUMMON, CrownVisuals.MODE_SHADOW_BOX, new Vec3(box.minX, box.minY, box.minZ), size,
                Math.max(2, side), 26, 0, 0, 0, 0, 0, arriving ? 1 : 0);
        ServerLevel level = p.serverLevel();
        int puffs = (int) Mth.clamp(size.x * size.y * size.z * 1.5, 6, 120);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, puffs / 2, size.x * 0.3, size.y * 0.3, size.z * 0.3, 0.02);
        level.sendParticles(arriving ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, puffs,
                size.x * 0.35, size.y * 0.35, size.z * 0.35, arriving ? 0.4 : 0.05);
        if (arriving) level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 0.55f);
        else level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0f, 0.6f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, arriving ? 0.8f : 0.5f);
    }

    /** A build's blocks, and a little more, so the ink is drawn round them rather than inside them. */
    private static AABB blocks(BlockPos min, Vec3i size) {
        return new AABB(Vec3.atLowerCornerOf(min), Vec3.atLowerCornerOf(min).add(size.getX(), size.getY(), size.getZ())).inflate(0.08);
    }

    private static AABB around(Vec3 at, double half) {
        return new AABB(at, at).inflate(half);
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable(MSG + key, args), true);
    }

    /** A message after something went in or came out, with what the shadows now hold; and the wearer's HUD is told. */
    private static void tellAll(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable(MSG + key, args).append(" ").append(contents(p)), true);
        com.hooman.hypercrown.network.ModNetwork.syncTo(p);
    }
}
