package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.bot.BotKit;
import com.hooman.hypercrown.bot.BotSkill;
import com.hooman.hypercrown.bot.SparringBot;
import com.hooman.hypercrown.bot.SparringBots;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Maces on full Protection IV netherite: Breach only on smashes, and what an attribute swap makes of a hit (its table is logged with [mace]). */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class MaceTests {
    private MaceTests() {}

    private static final float SWORD = 8, MACE = 6; // attack damage with a netherite sword and with a mace in hand

    private static ItemStack ench(ServerLevel level, Item item, Object... enchantments) {
        ItemStack stack = new ItemStack(item);
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < enchantments.length; i += 2) {
            @SuppressWarnings("unchecked") var key = (ResourceKey<Enchantment>) enchantments[i];
            stack.enchant(lookup.getOrThrow(key), (int) enchantments[i + 1]);
        }
        return stack;
    }

    /** One real blow on a husk in full Protection IV netherite: the health it takes. {@code base}: the damage attribute the hit is made with. */
    private static float hit(ServerLevel level, ServerPlayer player, Vec3 at, ItemStack weapon, float base, float fall, boolean charged) {
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(at.x, at.y, at.z + 1.5, 180, 0);
        husk.setNoAi(true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        husk.setHealth(1000);
        husk.getAttribute(Attributes.ARMOR).setBaseValue(20); // as netherite gives (worn pieces count only from its next tick)
        husk.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(12);
        husk.setItemSlot(EquipmentSlot.HEAD, ench(level, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 4));
        husk.setItemSlot(EquipmentSlot.CHEST, ench(level, Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4));
        husk.setItemSlot(EquipmentSlot.LEGS, ench(level, Items.NETHERITE_LEGGINGS, Enchantments.PROTECTION, 4));
        husk.setItemSlot(EquipmentSlot.FEET, ench(level, Items.NETHERITE_BOOTS, Enchantments.PROTECTION, 4));
        level.addFreshEntity(husk);
        try {
            player.moveTo(at.x, at.y, at.z, 0, 0);
            player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(base);
            ((com.hooman.hypercrown.mixin.LivingEntityAccessor) player).hypercrown$setAttackStrengthTicker(charged ? 100 : 0);
            player.setOnGround(fall <= 0);
            player.fallDistance = fall;
            player.attack(husk);
            return 1000 - husk.getHealth();
        } finally {
            husk.discard();
        }
    }

    /** A smash that would kill a fully armoured player from full health leaves them 2 hearts; a weaker one, or one on someone missing a piece, is untouched. */
    @GameTest(template = "test_floor", batch = "maces", timeoutTicks = 60)
    public static void aSmashLeavesAFullyArmouredPlayerAlive(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        SparringBot bot = SparringBots.spawn(level, at, 0, BotSkill.EASY, BotKit.SWORD_NOSHIELD, List.of(), null, null);
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "smasher"));
        double baseBefore = player.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue(), capBefore = HypercrownConfig.MACE_SMASH_CAP.get();
        helper.runAfterDelay(5, () -> { // its armour counts from its first tick
            try {
                ItemStack both = ench(level, Items.MACE, Enchantments.BREACH, 4, Enchantments.DENSITY, 5);
                HypercrownConfig.MACE_SMASH_CAP.set(0.8);
                float far = smash(player, bot, both, 20, 20, 0), light = smash(player, bot, both, 3, 20, 0), apple = smash(player, bot, both, 20, 20, 4);
                HypercrownConfig.MACE_SMASH_CAP.set(0.3);
                float capped = smash(player, bot, both, 12, 100, 0);
                bot.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                float barefoot = smash(player, bot, both, 12, 100, 0);
                LogUtils.getLogger().info("[mace] capped: from 20 blocks {}, from 3 {}, from 20 with 4 absorption {}; 0.3 of 100 from 12 {}, without boots {}", far, light, apple, capped, barefoot);
                helper.assertTrue(Math.abs(far - 16) < 0.01, "a smash from 20 blocks took " + far + " of 20, not 16");
                helper.assertTrue(light > 14 && light < 15.5, "a smash under the cap was changed: " + light);
                helper.assertTrue(Math.abs(apple - 12) < 0.01, "absorption hearts weren't taken first: " + apple);
                helper.assertTrue(Math.abs(capped - 30) < 0.01, "a cap of 0.3 took " + capped + " of 100");
                helper.assertTrue(barefoot > 35, "a player missing a piece was capped: " + barefoot);
            } finally {
                HypercrownConfig.MACE_SMASH_CAP.set(capBefore);
                player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(baseBefore);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.fallDistance = 0;
                SparringBots.remove(bot);
            }
            helper.succeed();
        });
    }

    /** A charged, swapped smash on this player at full health: the health it takes. */
    private static float smash(ServerPlayer player, SparringBot target, ItemStack mace, float fall, float health, float absorption) {
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        target.setHealth(health);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(absorption);
        target.setAbsorptionAmount(absorption);
        target.invulnerableTime = 0;
        player.moveTo(target.getX(), target.getY(), target.getZ() - 1.5, 0, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, mace);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(SWORD);
        ((com.hooman.hypercrown.mixin.LivingEntityAccessor) player).hypercrown$setAttackStrengthTicker(100);
        player.setOnGround(false);
        player.fallDistance = fall;
        float before = target.getHealth();
        boolean pvp = target.server.isPvpAllowed(); // off on the test server
        target.server.setPvpAllowed(true);
        try {
            player.attack(target);
        } finally {
            target.server.setPvpAllowed(pvp);
        }
        return before - target.getHealth();
    }

    @GameTest(template = "test_floor", batch = "maces", timeoutTicks = 60)
    public static void breachCutsArmourOnlyOnASmash(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1));
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "macer"));
        double baseBefore = player.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
        boolean before = HypercrownConfig.BREACH_ONLY_ON_SMASH.get();
        ItemStack sword = ench(level, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5), plain = new ItemStack(Items.MACE),
                breach = ench(level, Items.MACE, Enchantments.BREACH, 4), density = ench(level, Items.MACE, Enchantments.DENSITY, 5),
                both = ench(level, Items.MACE, Enchantments.BREACH, 4, Enchantments.DENSITY, 5);
        try {
            HypercrownConfig.BREACH_ONLY_ON_SMASH.set(false);
            float swordHit = hit(level, player, at, sword, SWORD, 0, true), swordCrit = hit(level, player, at, sword, SWORD, 0.5f, true);
            float oldHit = hit(level, player, at, breach, SWORD, 0, true), oldCrit = hit(level, player, at, breach, SWORD, 0.5f, true);
            float smashBefore = hit(level, player, at, breach, SWORD, 5, true);
            HypercrownConfig.BREACH_ONLY_ON_SMASH.set(true);
            float newHit = hit(level, player, at, breach, SWORD, 0, true), newCrit = hit(level, player, at, breach, SWORD, 0.5f, true);
            LogUtils.getLogger().info("[mace] sword {} / crit {}; Breach swap before {} / {}, now {} / {}", swordHit, swordCrit, oldHit, oldCrit, newHit, newCrit);
            for (float fall : new float[]{2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 30}) {
                LogUtils.getLogger().info("[mace] fall {}: both swapped {}, both charged {}, both uncharged {}; density swapped {}, uncharged {}; breach swapped {}; plain swapped {}, uncharged {}", fall,
                        hit(level, player, at, both, SWORD, fall, true), hit(level, player, at, both, MACE, fall, true), hit(level, player, at, both, MACE, fall, false),
                        hit(level, player, at, density, SWORD, fall, true), hit(level, player, at, density, MACE, fall, false),
                        hit(level, player, at, breach, SWORD, fall, true),
                        hit(level, player, at, plain, SWORD, fall, true), hit(level, player, at, plain, MACE, fall, false));
            }
            helper.assertTrue(oldHit > swordHit * 2 && oldCrit > swordCrit * 2, "a Breach swap wasn't what it is in the game: " + oldHit + ", " + oldCrit);
            helper.assertTrue(newHit < swordHit && newCrit < swordCrit, "a Breach swap that doesn't smash still cuts armour: " + newHit + ", " + newCrit);
            helper.assertTrue(Math.abs(hit(level, player, at, breach, SWORD, 5, true) - smashBefore) < 0.01, "a smash lost its Breach");
        } finally {
            HypercrownConfig.BREACH_ONLY_ON_SMASH.set(before);
            player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(baseBefore);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.fallDistance = 0;
        }
        helper.succeed();
    }
}
