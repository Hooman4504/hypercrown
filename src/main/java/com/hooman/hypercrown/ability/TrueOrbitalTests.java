package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * True Orbital: its beam kills a player at full health in full Protection IV netherite at full resonance, and only just
 * (a point less doesn't); a totem still saves them; it hits all the way up the column and nothing beside it. Picked on
 * the map, it spends its cooldown at once and strikes a second later, boring down to the deepslate and leaving lava at
 * the bottom. The strike runs in a batch of its own: its crater and shockwave reach well past its test.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class TrueOrbitalTests {
    private TrueOrbitalTests() {}

    private static ServerPlayer caller(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "orbital_caller"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, -30.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : CatastropheGem.values()) CrownGems.add(crown, gem, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        CrownGems.select(crown, CatastropheGem.CELESTIAL_SAPPHIRE);
        player.setItemSlot(EquipmentSlot.HEAD, crown);
        return player;
    }

    /** A player at full health in full Protection IV netherite (its armour counted at once: a stand-in never ticks). */
    private static ServerPlayer armoured(ServerLevel level, String name, Vec3 at) {
        ServerPlayer player = HyperwarpTests.standIn(level, name);
        var protection = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        Item[] pieces = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack piece = new ItemStack(pieces[i]);
            piece.enchant(protection, 4);
            player.setItemSlot(slots[i], piece);
            piece.forEachModifier(slots[i], (attribute, modifier) -> {
                var instance = player.getAttribute(attribute);
                if (instance != null && !instance.hasModifier(modifier.id())) instance.addTransientModifier(modifier);
            });
        }
        player.setHealth(player.getMaxHealth());
        player.setNoGravity(true);
        player.moveTo(at.x, at.y, at.z, 0, 0);
        return player;
    }

    @GameTest(template = "test_floor", batch = "true_orbital", timeoutTicks = 100)
    public static void trueOrbitalOnlyJustKillsFullNetherite(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        boolean pvp = level.getServer().isPvpAllowed();
        ServerPlayer caller = caller(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        int bottom = BlockPos.containing(at).getY() - 1;
        List<ServerPlayer> standIns = new ArrayList<>();
        try {
            level.getServer().setPvpAllowed(true);
            helper.assertTrue(Math.abs(CrownHelper.power(caller) - 1) < 1e-6, "the caller's crown isn't at full resonance: " + CrownHelper.power(caller));
            // Each in a beam of their own, all close to the test (further off, a chunk's creatures may not be loaded).
            ServerPlayer full = armoured(level, "netherite_one", at.add(-9, 0, 0));
            ServerPlayer short1 = armoured(level, "netherite_two", at.add(-3, 0, 0));
            ServerPlayer totem = armoured(level, "netherite_three", at.add(3, 0, 0));
            standIns.add(full);
            standIns.add(short1);
            standIns.add(totem);
            helper.assertTrue(full.getArmorValue() == 20, "the netherite isn't worn: armour " + full.getArmorValue());
            totem.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));

            int bx = (int) Math.floor(at.x), bz = (int) Math.floor(at.z);
            TrueOrbital.beam(level, caller, bx - 9, bz, bottom, CrownHelper.power(caller), new GemTargeting.BossBudget());
            helper.assertTrue(full.isDeadOrDying(), "the beam didn't kill a player in full Protection IV netherite: " + full.getHealth() + " left");
            TrueOrbital.beam(level, caller, bx - 3, bz, bottom, 71 / 72.0, new GemTargeting.BossBudget());
            helper.assertTrue(!short1.isDeadOrDying() && short1.getHealth() < 1, "a point less than its damage killed them, or barely hurt them: " + short1.getHealth());
            TrueOrbital.beam(level, caller, bx + 3, bz, bottom, 1, new GemTargeting.BossBudget());
            helper.assertTrue(!totem.isDeadOrDying() && totem.getMainHandItem().isEmpty(), "a totem didn't save them from the beam");

            // All the way up the column, and nothing beside it.
            Husk high = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
            high.moveTo(at.x + 9, at.y + 120, at.z, 0, 0);
            high.setNoGravity(true);
            Husk beside = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
            beside.moveTo(at.x + 9 + CrownTuning.ORBITAL_BEAM_RADIUS + 1.5, at.y, at.z, 0, 0);
            beside.setNoGravity(true);
            float before = beside.getHealth();
            var hit = TrueOrbital.beam(level, caller, bx + 9, bz, bottom, 1, new GemTargeting.BossBudget());
            helper.assertTrue(high.isDeadOrDying(), "the beam didn't reach a husk 120 blocks up its column: " + high.getHealth() + " at " + high.position()
                    + ", hit " + hit.contains(high) + ", may " + GemTargeting.canAffect(caller, high, false) + ", " + hit.size() + " hit in all");
            helper.assertTrue(beside.getHealth() == before, "the beam hit a husk beside it");
            helper.succeed();
        } finally {
            level.getServer().setPvpAllowed(pvp);
            for (ServerPlayer player : standIns) level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
    }

    @GameTest(template = "test_floor", batch = "true_orbital_strike", timeoutTicks = 200)
    public static void trueOrbitalBoresDownToDeepslate(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer caller = caller(helper);
        BlockPos middle = helper.absolutePos(new BlockPos(1, 0, 1));
        // The test world is flat, with bedrock four blocks under the floor: the deepslate goes three down.
        int x = middle.getX(), z = middle.getZ(), deep = middle.getY() - 3;
        // Earlier tests here may have left things standing above the floor: clear the sky over it.
        for (BlockPos pos : BlockPos.betweenClosed(x - 9, middle.getY() + 1, z - 9, x + 9, middle.getY() + 60, z + 9))
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        // Stone under the floor, and deepslate under that.
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                for (int y = deep + 1; y <= middle.getY(); y++) level.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(new BlockPos(x + dx, deep, z + dz), Blocks.DEEPSLATE.defaultBlockState(), 2);
            }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        helper.assertTrue(top == middle.getY() + 1, "the top isn't the floor's: " + top + " for " + middle.getY());
        helper.assertTrue(TrueOrbital.bottom(level, x, top, z) == deep + 1, "the shaft wouldn't stop on the deepslate: " + TrueOrbital.bottom(level, x, top, z));
        CrownHelper.data(caller).clearCooldowns();
        ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether != null)
            helper.assertTrue(!TrueOrbital.canStart(FakePlayerFactory.get(nether, new GameProfile(UUID.randomUUID(), "nether_caller"))), "it could be called in the Nether");
        helper.assertTrue(TrueOrbital.start(caller, x, z), "it wasn't called down");
        long left = CrownHelper.data(caller).remaining(Ability.TRUE_ORBITAL, CrownHelper.serverTime(caller));
        long expected = ActiveAbilities.cooldown(caller, Ability.TRUE_ORBITAL);
        helper.assertTrue(Math.abs(left - expected) <= 40, "picking it didn't spend its cooldown: " + left + " of " + expected);
        helper.assertTrue(TrueOrbital.pending(caller), "it isn't on its way");
        helper.runAfterDelay(CrownTuning.ORBITAL_CHARGE_TICKS + 10, () -> {
            try {
                helper.assertTrue(!TrueOrbital.pending(caller), "it never struck");
                helper.assertTrue(level.getBlockState(new BlockPos(x, deep + 3, z)).isAir(), "the shaft wasn't cut: " + level.getBlockState(new BlockPos(x, deep + 3, z)));
                helper.assertTrue(level.getBlockState(new BlockPos(x, deep + 1, z)).is(Blocks.LAVA), "no lava at the bottom");
                helper.assertTrue(level.getBlockState(new BlockPos(x, deep, z)).is(Blocks.DEEPSLATE), "it bored into the deepslate");
                helper.assertTrue(level.getBlockState(middle).isAir() || level.getBlockState(middle).is(Blocks.LAVA), "the floor in the middle is still there");
                boolean magma = false;
                for (BlockPos pos : BlockPos.betweenClosed(x - 10, deep - 1, z - 10, x + 10, top, z + 10))
                    if (level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) { magma = true; break; }
                helper.assertTrue(magma, "no molten rock anywhere about the shaft");
                helper.succeed();
            } finally {
                // Put out what is left: the lava, the fire and the magma, and what is still flying.
                for (BlockPos pos : BlockPos.betweenClosed(x - 16, deep, z - 16, x + 16, top + 12, z + 16)) {
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.OBSIDIAN))
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                for (Entity entity : level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(middle).inflate(48))) entity.discard();
            }
        });
    }
}
