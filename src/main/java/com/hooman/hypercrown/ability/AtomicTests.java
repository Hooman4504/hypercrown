package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** ATOMIC, the Apocalyptic Ruby's ultimate: its charge, what stops it, its blast and cover, and what it costs. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class AtomicTests {
    private AtomicTests() {}

    private static final int WHOLE = CrownTuning.ATOMIC_CHARGE_TICKS + CrownTuning.ATOMIC_HUSH_TICKS;

    /** High over the other tests (the blast reaches 64 blocks), on a slab of dirt of its own. */
    private static ServerPlayer wearer(GameTestHelper helper, int height, String name) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        at = new Vec3(at.x, height, at.z);
        BlockPos base = BlockPos.containing(at);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 3; z++) {
                ChunkPos chunk = new ChunkPos(base.offset(x * 16, 0, z * 16));
                level.setChunkForced(chunk.x, chunk.z, true);
            }
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-14, -12, -14), base.offset(14, 8, 48)))
            level.setBlock(pos, pos.getY() < base.getY() ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        ServerPlayer wearer = player(level, at, name);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : CatastropheGem.values()) CrownGems.add(crown, gem, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.APOCALYPTIC_RUBY);
        CrownGems.choosePassives(crown, java.util.List.of(Ability.SURVIVAL));
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownHelper.data(wearer).clearCooldowns();
        CrownHelper.data(wearer).lastPvpTick = -10_000;
        return wearer;
    }

    /** A stand-in player that can be hurt (the usual ones can't be). */
    private static ServerPlayer player(ServerLevel level, Vec3 at, String name) {
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    /** Their health after one of the crown's own beats, from {@code health} (stand-ins don't tick by themselves). */
    private static float healsFrom(ServerPlayer wearer, float health) {
        wearer.setHealth(health);
        wearer.tickCount = 20;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(wearer));
        return wearer.getHealth();
    }

    private static Husk husk(ServerPlayer wearer, double ahead) {
        Husk husk = EntityType.HUSK.create(wearer.serverLevel());
        husk.moveTo(wearer.getX(), wearer.getY(), wearer.getZ() + ahead, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        husk.setHealth(500);
        wearer.serverLevel().addFreshEntity(husk);
        return husk;
    }

    @GameTest(template = "test_floor", batch = "atomic_blast", timeoutTicks = 260)
    public static void atomicChargesBlastsAndSpendsItsWearer(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.APOCALYPTIC_RUBY, 3) == Ability.ATOMIC && Ability.ATOMIC.ultimate(), "ATOMIC is not the ruby's fourth move and an ultimate");
        ServerPlayer wearer = wearer(helper, 200, "atomic");
        CrownPlayerData data = CrownHelper.data(wearer);
        Husk close = husk(wearer, 10), open = husk(wearer, 30), hidden = husk(wearer, 40);
        hidden.setPos(wearer.getX() + 6, wearer.getY(), wearer.getZ() + 29);
        // A thick wall in front of one of the two standing 30 blocks out.
        BlockPos wall = hidden.blockPosition().north(2);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, 0, 0), wall.offset(3, 6, 0))) helper.getLevel().setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
        BlockPos under = wearer.blockPosition().below();
        helper.assertTrue(healsFrom(wearer, 10) > 10, "the crown doesn't heal its wearer to begin with");
        wearer.setHealth(wearer.getMaxHealth());
        ActiveAbilities.handle(wearer, Ability.ATOMIC, false, false);
        helper.assertTrue(Atomic.charging(wearer), "ATOMIC didn't start charging");
        helper.assertTrue(data.remaining(Ability.ATOMIC, CrownHelper.serverTime(wearer)) > 20L * 3600, "the ultimate's cooldown didn't start");
        ActiveAbilities.handle(wearer, Ability.LIFTOFF, false, false);
        helper.assertTrue(data.remaining(Ability.LIFTOFF, CrownHelper.serverTime(wearer)) == 0, "another move worked while ATOMIC charged");
        double[] from = {0};
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(wearer.getDeltaMovement().y > 0, "the wearer isn't being lifted");
            from[0] = close.getZ() - wearer.getZ();
            helper.assertTrue(from[0] < 9.8, "what was near wasn't drawn in: still " + from[0] + " blocks off");
            helper.assertTrue(close.getHealth() == 500, "the charge itself hurt something");
        });
        helper.runAfterDelay(WHOLE - 6, () -> helper.assertTrue(close.getHealth() == 500 && wearer.getHealth() > 1, "it went off early"));
        helper.runAfterDelay(WHOLE + 16, () -> {
            try {
                float core = 500 - close.getHealth(), out = 500 - open.getHealth(), behind = 500 - hidden.getHealth();
                double full = HypercrownConfig.ATOMIC_DAMAGE.get();
                helper.assertTrue(core > full * 0.7, "the core did only " + core);
                helper.assertTrue(out > 5 && out < core * 0.85, "30 blocks out it did " + out + ", in the core " + core);
                helper.assertTrue(behind > 1 && behind < out * 0.62, "behind a wall it did " + behind + ", in the open " + out);
                helper.assertTrue(wearer.isAlive() && wearer.getHealth() <= 1, "the wearer has " + wearer.getHealth() + " health left");
                helper.assertFalse(Atomic.charging(wearer), "it is still charging");
                helper.assertTrue(helper.getLevel().getBlockState(under).isAir(), "it left no crater");
                // (Not under the very middle: the fractures running out from it go deeper than the glass.)
                int glass = 0;
                for (BlockPos pos : BlockPos.betweenClosed(under.offset(-12, -10, -12), under.offset(12, 0, 12))) {
                    var state = helper.getLevel().getBlockState(pos);
                    if (state.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_BLOCKS) || state.is(Blocks.CRYING_OBSIDIAN)) glass++;
                }
                helper.assertTrue(glass > 60, "the crater has only " + glass + " blocks of glass");
                // Spent: no other crown move works for a while.
                helper.assertTrue(Atomic.spentLeft(wearer) > 500, "the wearer isn't spent");
                helper.assertTrue(healsFrom(wearer, 1) == 1, "the crown healed its spent wearer");
                long left = data.remaining(Ability.LIFTOFF, CrownHelper.serverTime(wearer));
                helper.assertTrue(left > 500 && left <= CrownTuning.ATOMIC_SPENT_TICKS, "Liftoff comes back in " + left + " ticks");
                data.startCooldown(Ability.LIFTOFF, 0, 0);
                ActiveAbilities.handle(wearer, Ability.LIFTOFF, false, false);
                helper.assertTrue(data.remaining(Ability.LIFTOFF, CrownHelper.serverTime(wearer)) == 0, "a spent wearer used a move");
            } finally {
                close.discard();
                open.discard();
                hidden.discard();
            }
            ThunderTests.sweep(helper, 200);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "atomic_stopped", timeoutTicks = 200)
    public static void atomicStopsOnlyWhenItsWearerDies(GameTestHelper helper) {
        ServerPlayer wearer = wearer(helper, 200, "atomic_stop");
        Husk husk = husk(wearer, 8);
        ActiveAbilities.handle(wearer, Ability.ATOMIC, false, false);
        helper.runAfterDelay(40, () -> {
            wearer.setHealth(3); // hurt, not killed
            helper.assertTrue(Atomic.charging(wearer), "it stopped before its wearer died");
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(Atomic.charging(wearer), "hurting its wearer stopped it");
            wearer.setHealth(0);
        });
        helper.runAfterDelay(WHOLE + 16, () -> {
            helper.assertFalse(Atomic.charging(wearer), "it went on charging after its wearer died");
            helper.assertTrue(husk.getHealth() == 500, "it went off though its wearer died");
            helper.assertTrue(CrownHelper.data(wearer).remaining(Ability.ATOMIC, CrownHelper.serverTime(wearer)) > 0, "a stopped ATOMIC gave its cooldown back");
            husk.discard();
            ThunderTests.sweep(helper, 200);
            helper.succeed();
        });
    }

    /** The blow itself, worked out as the game does: it kills a full-health player in full Protection IV netherite in the core. */
    @GameTest(template = "test_floor", batch = "atomic_blast")
    public static void atomicKillsThroughNetheriteInTheCore(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var protection = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.PROTECTION);
        Husk target = EntityType.HUSK.create(level);
        Item[] armor = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack piece = new ItemStack(armor[i]);
            piece.enchant(protection, 4);
            target.setItemSlot(slots[i], piece);
        }
        // What wearing it gives is added on a tick; here it is added by hand, and the husk's own two armour taken off.
        target.getAttribute(Attributes.ARMOR).setBaseValue(20);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(12);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        level.addFreshEntity(target);
        target.hurt(Atomic.source(level, null), HypercrownConfig.ATOMIC_DAMAGE.get().floatValue());
        float dealt = 100 - target.getHealth();
        target.discard();
        helper.assertTrue(dealt >= 20, "in the core it takes only " + dealt + " from a player in full Protection IV netherite");
        helper.assertTrue(Atomic.share(16) == 1 && Atomic.share(40) < 0.5 && Atomic.share(40) > 0.2 && Atomic.share(64) == 0, "it doesn't fade out from 16 to 64 blocks");
        ThunderTests.sweep(helper, 200);
        helper.succeed();
    }
}
