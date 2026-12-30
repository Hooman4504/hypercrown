package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(WinterSmp.MODID)
@PrefixGameTestTemplate(false)
public final class DivinePassiveTests {
    private DivinePassiveTests() {}

    @GameTest(template = "test_floor", batch = "winter_divine_stance")
    public static void offhandStance(GameTestHelper h) {
        var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "divine_stance"));
        p.moveTo(h.absolutePos(new BlockPos(1, 2, 1)), 0, 0);
        var q = new DivineData.Entry(UUID.randomUUID(), ItemStack.EMPTY);
        var d = DivineData.get(p.server);
        var phase = d.phase;
        var chosen = d.chosen;
        long until = d.until, played=d.playedMs;
        var target = h.spawn(EntityType.HUSK, new BlockPos(1, 2, 2));
        target.setPos(p.getX(), p.getY(), p.getZ() + 1.5);
        try {
            d.quests.put(p.getUUID(), q);
            d.chosen = p.getUUID();
            d.until = System.currentTimeMillis() + 60_000;
            p.setShiftKeyDown(true);
            p.getInventory().setItem(40, Trials.token(q));
            d.phase = DivineData.Phase.CEREMONY;
            h.assertFalse(DivinePassives.active(p), "powers before awakening");
            var oldAltar=d.altar;
            try {
                d.altar=p.blockPosition().below(22);
                h.assertTrue(DivineRules.sanctuary(p),"upper shrine protected before speech");
                var other=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"visitor"));
                com.hooman.wintersmp.combat.Combat.tag(other,p);
                h.assertFalse(com.hooman.wintersmp.combat.Combat.inCombat(p),"gathering blocked tag");
            } finally { d.altar=oldAltar; }
            d.phase = DivineData.Phase.HUNT;
            p.getInventory().setItem(40, ItemStack.EMPTY);
            p.getInventory().setItem(0, Trials.token(q));
            h.assertFalse(DivinePassives.active(p), "main hand activated the offhand passive");
            p.getInventory().setItem(40, Trials.token(new DivineData.Entry(UUID.randomUUID(), ItemStack.EMPTY)));
            h.assertFalse(DivinePassives.active(p), "foreign gem in offhand");
            p.getInventory().setItem(40, Trials.token(q));
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
            p.setOnGround(true);
            var stone = Blocks.STONE.defaultBlockState();
            float normal = p.getDigSpeed(stone, p.blockPosition());
            var pre = new PlayerTickEvent.Pre(p);
            p.setShiftKeyDown(false);
            p.tickCount=100;
            p.getMainHandItem().setDamageValue(7);
            DivinePassives.haste(pre);
            h.assertTrue(p.getMainHandItem().getDamageValue()==6,"repair does not require crouching");
            p.setShiftKeyDown(true);
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 0));
            DivinePassives.reach(pre);
            h.assertTrue(Math.abs(p.entityInteractionRange()-3.5)<.01,"offhand reach");
            var fall=new net.neoforged.neoforge.event.entity.living.LivingFallEvent(p,15,1);
            DivinePassives.fall(fall);
            h.assertTrue(Math.abs(fall.getDamageMultiplier()-.3)<.001,"feathered fall");
            DivinePassives.haste(pre);
            var effect = p.getEffect(MobEffects.DIG_SPEED);
            h.assertTrue(effect != null && effect.getAmplifier() == 1 && effect.getDuration() == 2,
                    "expected a brief Haste II effect");
            h.assertTrue(Math.abs(p.getDigSpeed(stone, p.blockPosition()) - normal * 1.4) < .001,
                    "wrong mining speed");
            effect.tick(p, () -> {});
            DivinePassives.haste(pre);
            h.assertTrue(effect.getDuration() == 2, "no Haste renewal");

            p.getInventory().setItem(0, ItemStack.EMPTY);
            p.attack(target);
            double pull = target.getDeltaMovement().z;
            h.assertTrue(pull < 0, "crouched hit should pull toward player");
            p.setShiftKeyDown(false);
            target.invulnerableTime = 0;
            target.setDeltaMovement(Vec3.ZERO);
            p.attack(target);
            h.assertTrue(Math.abs(target.getDeltaMovement().z + pull) < .001, "standing must immediately restore knockback");
            effect.tick(p, () -> {});
            DivinePassives.haste(pre);
            effect.tick(p, () -> {});
            h.assertTrue(effect.getAmplifier() == 0 && effect.getDuration() > 190, "lost prior Haste I");
            p.setShiftKeyDown(true);
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 400, 2));
            DivinePassives.haste(pre);
            h.assertTrue(effect.getAmplifier() == 2 && effect.getDuration() == 400, "overrode Haste III");
            target.invulnerableTime = 0;
            target.setDeltaMovement(Vec3.ZERO);
            p.getAttribute(Attributes.ATTACK_KNOCKBACK).setBaseValue(1);
            p.attack(target);
            h.assertTrue(target.getDeltaMovement().z < pull, "bonus knockback pushed away");
            target.setDeltaMovement(Vec3.ZERO);
            target.knockback(.4, 0, -1);
            h.assertTrue(target.getDeltaMovement().z > 0, "reversed an unrelated ability");
            d.until = 0;
            d.playedMs=DivineData.MIN_PLAY_MS;
            h.assertFalse(DivinePassives.active(p), "expired stance");
            DivinePassives.reach(pre);
            h.assertTrue(Math.abs(p.entityInteractionRange()-3)<.01,"reach expired");
        } finally {
            d.quests.remove(p.getUUID());
            d.phase = phase;
            d.chosen = chosen;
            d.until = until;
            d.playedMs=played;
            target.discard();
        }
        h.succeed();
    }
}
