package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Invisible means hidden: no potion swirls sent while invisible (they come back after), and no nametag over a player. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class InvisibilityTests {
    private InvisibilityTests() {}

    @SuppressWarnings("unchecked")
    private static List<ParticleOptions> swirls(LivingEntity entity) {
        EntityDataAccessor<List<ParticleOptions>> data = ObfuscationReflectionHelper.getPrivateValue(LivingEntity.class, null, "DATA_EFFECT_PARTICLES");
        return entity.getEntityData().get(data);
    }

    @GameTest(template = "test_floor")
    public static void invisibilityHidesEffectSwirls(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        pig.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2000, 0));
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertFalse(swirls(pig).isEmpty(), "a pig with Speed sends no swirls");
                    pig.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 2000, 0));
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(pig.isInvisible(), "the pig isn't invisible");
                    helper.assertTrue(swirls(pig).isEmpty(), "an invisible pig still sends its effects' swirls: " + swirls(pig));
                    pig.removeEffect(MobEffects.INVISIBILITY);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertFalse(pig.isInvisible(), "the pig is still invisible");
                    helper.assertFalse(swirls(pig).isEmpty(), "the swirls didn't come back when the invisibility ended");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor")
    public static void invisiblePlayersShowNoName(GameTestHelper helper) {
        ServerPlayer hidden = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "hidden"));
        ServerPlayer viewer = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "viewer"));
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        try {
            viewer.setGameMode(GameType.SURVIVAL);
            hidden.setInvisible(false);
            helper.assertFalse(Invisibility.nameHidden(hidden, viewer), "a visible player's name was hidden");
            hidden.setInvisible(true);
            helper.assertTrue(Invisibility.nameHidden(hidden, viewer), "an invisible player's name showed");
            helper.assertFalse(Invisibility.nameHidden(hidden, hidden), "the rule touched a player's view of themselves");
            pig.setInvisible(true);
            helper.assertFalse(Invisibility.nameHidden(pig, viewer), "an invisible mob's name was hidden (mobs keep vanilla's rules)");
            viewer.setGameMode(GameType.SPECTATOR);
            helper.assertFalse(Invisibility.nameHidden(hidden, viewer), "a spectator couldn't see an invisible player's name");
        } finally {
            hidden.setInvisible(false);
            viewer.setGameMode(GameType.SURVIVAL);
        }
        helper.succeed();
    }
}
