package com.hooman.hypercrown.omen;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.event.GemAnvilEvents;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.relic.Artifact;
import com.hooman.hypercrown.relic.Artifacts;
import com.hooman.hypercrown.relic.RegaliaItem;
import com.hooman.hypercrown.soul.SoulShardItem;
import com.hooman.hypercrown.soul.SoulShards;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Soul shards, omens, artifacts, fallen stars and the Regalia. Test players are FakePlayers: they are not in the
 * server's player list, so things that look for online players (a whisper's target, an omen's chosen) don't see them,
 * and they can't be hurt. The tests that start omens run in a batch of their own, since an omen is world-wide.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class OmenTests {
    private OmenTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        player.setHealth(player.getMaxHealth());
        return player;
    }

    /** A player killed by another drops a shard of themselves, once per cooldown; never for dying alone. */
    @GameTest(template = "test_floor", batch = "omens")
    public static void soulShardsDropOncePerCooldown(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer victim = player(helper, "shard_victim"), killer = player(helper, "shard_killer");
        ItemStack shard = SoulShards.shardFor(server, victim, killer);
        CrownOwner owner = SoulShardItem.owner(shard);
        helper.assertTrue(!shard.isEmpty() && owner != null && owner.id().equals(victim.getUUID()), "a player killed by another left no shard of themselves");
        helper.assertTrue(SoulShardItem.whispers(shard) == com.hooman.hypercrown.config.HypercrownConfig.SOUL_WHISPERS.get(), "a new shard has the wrong number of whispers");
        helper.assertTrue(SoulShards.shardFor(server, victim, killer).isEmpty(), "a second shard dropped within the cooldown");
        helper.assertTrue(SoulShards.shardFor(server, killer, null).isEmpty(), "a death with no killer left a shard");
        helper.assertTrue(SoulShards.shardFor(server, killer, killer).isEmpty(), "killing yourself left a shard");
        try {
            Omens.start(server, Omen.SOUL_HARVEST);
            ItemStack harvested = SoulShards.shardFor(server, victim, killer);
            helper.assertTrue(!harvested.isEmpty() && SoulShardItem.whispers(harvested) > SoulShardItem.whispers(shard), "the Soul Harvest didn't ignore the cooldown or add whispers");
        } finally {
            Omens.end(server);
        }
        helper.succeed();
    }

    /** Another's shard mends a gem tier cheaply; your own doesn't. A siphon moves a heart; reclaiming your shard gives it back. */
    @GameTest(template = "test_floor")
    public static void soulShardsMendSiphonAndReclaim(GameTestHelper helper) {
        ServerPlayer taker = player(helper, "siphon_taker"), giver = player(helper, "siphon_giver");
        OmenData data = OmenData.get(helper.getLevel().getServer());
        ItemStack gem = CatastropheGem.FROST_TOPAZ.stack();
        GemQuality.set(gem, GemQuality.CRACKED);
        ItemStack theirs = SoulShardItem.of(new CrownOwner(giver.getUUID(), "siphon_giver"), 3);
        GemAnvilEvents.Result mend = GemAnvilEvents.result(gem, theirs, taker);
        helper.assertTrue(mend != null && GemQuality.of(mend.output()) == GemQuality.WORN && mend.materials() == 1, "another player's shard didn't mend one tier");
        helper.assertTrue(mend.levels() < com.hooman.hypercrown.config.HypercrownConfig.GEM_REPAIR_LEVELS.get(), "mending with a shard isn't cheaper than with diamond");
        helper.assertTrue(GemAnvilEvents.result(gem, theirs, giver) == null, "a player mended a gem with their own shard");

        helper.assertFalse(SoulShards.use(taker, theirs.copy(), false), "a whisper found a player who isn't online");
        double before = taker.getMaxHealth();
        helper.assertTrue(SoulShards.use(taker, theirs, true) && theirs.isEmpty(), "the siphon didn't work or didn't use the shard");
        long now = System.currentTimeMillis();
        helper.assertTrue(data.siphoned(taker.getUUID(), now) == 2 && data.siphoned(giver.getUUID(), now) == -2, "the siphon didn't move one heart");
        helper.assertTrue(taker.getMaxHealth() == before + 2, "the taker's max health didn't rise");

        ItemStack own = SoulShardItem.of(new CrownOwner(giver.getUUID(), "siphon_giver"), 3);
        helper.assertTrue(SoulShards.use(giver, own, false), "reclaiming your own shard did nothing");
        helper.assertTrue(data.siphoned(giver.getUUID(), now) == 0, "reclaiming didn't end the siphon draining its owner");
        helper.assertTrue(data.siphoned(taker.getUUID(), now) == 0, "reclaiming left the taker the heart they took");
        SoulShards.applySiphon(taker); // as each second does (a test player isn't on the server's list to be found at once)
        helper.assertTrue(taker.getMaxHealth() == before, "the taker's max health didn't drop back: " + taker.getMaxHealth());
        data.clearLosses(taker.getUUID());
        data.siphons(taker.getUUID(), Long.MAX_VALUE); // forget anything left
        SoulShards.applySiphon(taker);
        helper.succeed();
    }

    /** The Quickening halves cooldowns running and to come; the Deep Stirs and Coronation change their rates. */
    @GameTest(template = "test_floor", batch = "omens")
    public static void omensChangeTheirRules(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = player(helper, "omen_rules");
        CrownPlayerData data = CrownHelper.data(player);
        data.startCooldown(Ability.BLINK, 100, 400);
        data.startGemCooldown("frost_topaz", 100, 1000);
        data.scaleCooldowns(100, 0.5);
        helper.assertTrue(data.remaining(Ability.BLINK, 100) == 200 && data.gemRemaining("frost_topaz", 100) == 500, "running cooldowns weren't halved");
        try {
            helper.assertTrue(Omens.cooldownFactor(player) == 1 && Omens.gemFactor(server) == 1 && Omens.holdRate(server) == 1, "rules changed with no omen");
            Omens.start(server, Omen.QUICKENING);
            helper.assertTrue(Omens.active(server, Omen.QUICKENING) && Omens.cooldownFactor(player) == 0.5, "the Quickening didn't halve new cooldowns");
            Omens.start(server, Omen.DEEP_STIRS);
            helper.assertFalse(Omens.active(server, Omen.QUICKENING), "starting an omen didn't end the one under way");
            helper.assertTrue(Omens.gemFactor(server) == 4 && Omens.structureFactor(server) == 2, "the Deep Stirs didn't raise the gem chances");
            Omens.start(server, Omen.CORONATION);
            helper.assertTrue(Omens.holdRate(server) == 2 && Omens.preciseCrown(server), "Coronation Hour didn't speed up the crown's time");
        } finally {
            Omens.end(server);
            data.startCooldown(Ability.BLINK, 0, 0);
            data.resetGemCooldowns();
        }
        helper.assertTrue(OmenData.get(server).active() == null, "the omen didn't end");
        helper.succeed();
    }

    /** Artifacts do what they say, and the Second Opinion turns one death away. */
    @GameTest(template = "test_floor")
    public static void artifactsWork(GameTestHelper helper) {
        ServerPlayer player = player(helper, "artifact_user");
        try {
            player.setHealth(4);
            player.getFoodData().setFoodLevel(3);
            helper.assertTrue(Artifacts.use(player, Artifact.GRANDMAS_LAST_COOKIE, InteractionHand.MAIN_HAND), "the cookie did nothing");
            helper.assertTrue(player.getHealth() == player.getMaxHealth() && player.getFoodData().getFoodLevel() == 20, "the cookie didn't heal and feed");

            ItemStack gem = CatastropheGem.SOLAR_OPAL.stack();
            GemQuality.set(gem, GemQuality.DORMANT);
            gem.setDamageValue(5);
            player.setItemSlot(EquipmentSlot.OFFHAND, gem);
            helper.assertTrue(Artifacts.use(player, Artifact.GEM_GLUE, InteractionHand.MAIN_HAND), "the glue did nothing");
            helper.assertTrue(GemQuality.of(gem) == GemQuality.PRISTINE && gem.getDamageValue() == 0, "the glue didn't make the gem whole");
            helper.assertFalse(Artifacts.use(player, Artifact.GEM_GLUE, InteractionHand.MAIN_HAND), "the glue was used on a gem already whole");

            helper.assertFalse(Artifacts.use(player, Artifact.MIRROR_OF_SOMEBODY_ELSE, InteractionHand.MAIN_HAND), "the mirror swapped with no one to swap with");
            helper.assertFalse(Artifacts.use(player, Artifact.CROWN_POLISH, InteractionHand.MAIN_HAND), "the polish worked with no crown");
            for (int i = 0; i < 12; i++) Artifacts.use(player, Artifact.CHAOS_DICE, InteractionHand.MAIN_HAND); // nothing may throw

            player.getInventory().add(Artifacts.stack(Artifact.THE_SECOND_OPINION));
            LivingDeathEvent death = new LivingDeathEvent(player, helper.getLevel().damageSources().generic());
            NeoForge.EVENT_BUS.post(death);
            helper.assertTrue(death.isCanceled() && Artifacts.find(player, Artifact.THE_SECOND_OPINION).isEmpty(), "the Second Opinion didn't turn the death away, or wasn't used up");
            LivingDeathEvent again = new LivingDeathEvent(player, helper.getLevel().damageSources().generic());
            NeoForge.EVENT_BUS.post(again);
            helper.assertFalse(again.isCanceled(), "a death was turned away with no Second Opinion left");
        } finally {
            player.getInventory().clearContent();
        }
        helper.succeed();
    }

    /** Each piece, broken or mended, takes an armor trim at a smithing table, keeping all else it carries. */
    @GameTest(template = "test_floor")
    public static void regaliaTakesATrim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (RegaliaItem.Piece piece : RegaliaItem.Piece.values()) {
            for (boolean broken : new boolean[] {true, false}) {
                ItemStack stack = RegaliaItem.create(piece, level.registryAccess(), broken);
                helper.assertTrue(stack.is(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR), piece.id() + " is not trimmable armor");
                var input = new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE), stack,
                        new ItemStack(Items.NETHERITE_INGOT));
                var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMITHING, input, level);
                helper.assertTrue(recipe.isPresent(), "no smithing recipe trims the " + piece.id());
                ItemStack trimmed = recipe.get().value().assemble(input, level.registryAccess());
                var trim = trimmed.get(net.minecraft.core.component.DataComponents.TRIM);
                helper.assertTrue(trimmed.getItem() == stack.getItem() && trim != null, "the smithing table did not trim the " + piece.id());
                // Everything else it carries stays: broken or mended, unbreakable, its enchantments.
                helper.assertTrue(RegaliaItem.broken(trimmed) == broken, "trimming changed whether the " + piece.id() + " is broken");
                helper.assertTrue(trimmed.has(net.minecraft.core.component.DataComponents.UNBREAKABLE)
                        && trimmed.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS).equals(stack.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS)),
                        "trimming the " + piece.id() + " lost its enchantments or unbreakability");
                // Drawn in netherite: a netherite trim takes netherite armor's darker shade.
                helper.assertTrue(trim.outerTexture(ModRegistries.REGALIA_MATERIAL).getPath().endsWith("netherite_darker"),
                        "a netherite trim on the " + piece.id() + " is not drawn as on netherite armor: " + trim.outerTexture(ModRegistries.REGALIA_MATERIAL));
            }
        }
        helper.succeed();
    }

    /** A broken piece can't be worn, mends with enough netherite, and carries enchantments past vanilla's. */
    @GameTest(template = "test_floor")
    public static void regaliaMustBeMended(GameTestHelper helper) {
        ServerPlayer player = player(helper, "regalia_heir");
        ItemStack broken = RegaliaItem.create(RegaliaItem.Piece.BREASTPLATE, helper.getLevel().registryAccess(), true);
        helper.assertTrue(RegaliaItem.broken(broken) && !broken.canEquip(EquipmentSlot.CHEST, player), "a broken piece could be worn");
        var protection = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        helper.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(protection, broken) == 5, "the piece doesn't have Protection V");
        int needed = com.hooman.hypercrown.config.HypercrownConfig.REGALIA_REPAIR_NETHERITE.get();
        helper.assertTrue(RegaliaItem.mended(broken, new ItemStack(Items.NETHERITE_INGOT, needed - 1)) == null, "a piece mended with too little netherite");
        ItemStack mended = RegaliaItem.mended(broken, new ItemStack(Items.NETHERITE_INGOT, needed));
        helper.assertTrue(mended != null && !RegaliaItem.broken(mended) && mended.canEquip(EquipmentSlot.CHEST, player), "the mended piece can't be worn");
        helper.assertTrue(mended.has(net.minecraft.core.component.DataComponents.UNBREAKABLE), "the piece isn't unbreakable");
        helper.assertTrue(RegaliaItem.mended(mended, new ItemStack(Items.NETHERITE_INGOT, needed)) == null, "a whole piece was mended again");
        helper.succeed();
    }

    /** A fallen star hangs where it is put, is recorded, and is claimed by whoever picks it up. */
    @GameTest(template = "test_floor", batch = "omens")
    public static void fallenStarsAreClaimed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer finder = player(helper, "star_finder");
        OmenData data = OmenData.get(level.getServer());
        OmenData.Cache cache = Omens.place(level, helper.absoluteVec(new Vec3(1.5, 2.5, 1.5)), Artifacts.stack(Artifact.CHAOS_DICE));
        helper.assertTrue(data.caches().contains(cache), "the star wasn't recorded");
        ItemEntity star = level.getEntitiesOfClass(ItemEntity.class, finder.getBoundingBox().inflate(4),
                e -> cache.id().equals(e.getItem().get(ModRegistries.STARFALL_CACHE.get()))).stream().findFirst().orElse(null);
        helper.assertTrue(star != null && star.isNoGravity() && star.isInvulnerable(), "the star isn't hanging in the world");
        ItemStack original = star.getItem().copy();
        finder.getInventory().add(star.getItem().copy());
        star.discard();
        NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Post(finder, star, original));
        helper.assertFalse(data.caches().contains(cache), "picking up the star didn't claim it");
        helper.assertTrue(Artifacts.find(finder, Artifact.CHAOS_DICE).getOrDefault(ModRegistries.STARFALL_CACHE.get(), null) == null,
                "the claimed artifact is still marked as a fallen star");
        helper.succeed();
    }

    /** The reliquary takes only gems, and only its user's or unbound ones; it is saved with the player, and death doesn't wear what's in it. */
    @GameTest(template = "test_floor")
    public static void gemReliquaryKeepsOnlyYourGems(GameTestHelper helper) {
        ServerPlayer player = player(helper, "reliquary_user");
        boolean previousBinding = com.hooman.hypercrown.config.HypercrownConfig.GEM_OWNER_BINDING.get();
        CrownPlayerData data = CrownHelper.data(player);
        try {
            com.hooman.hypercrown.config.HypercrownConfig.GEM_OWNER_BINDING.set(true);
            ItemStack mine = CatastropheGem.WIND_SAPPHIRE.stack();
            mine.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), "reliquary_user"));
            ItemStack theirs = CatastropheGem.TECTONIC_JADE.stack();
            theirs.set(ModRegistries.OWNER.get(), new CrownOwner(UUID.randomUUID(), "someone_else"));
            helper.assertTrue(com.hooman.hypercrown.block.GemReliquaryBlock.accepts(player, mine), "the reliquary refused its owner's gem");
            helper.assertTrue(com.hooman.hypercrown.block.GemReliquaryBlock.accepts(player, CatastropheGem.SOLAR_OPAL.stack()), "the reliquary refused an unbound gem");
            helper.assertFalse(com.hooman.hypercrown.block.GemReliquaryBlock.accepts(player, theirs), "the reliquary took someone else's gem");
            helper.assertFalse(com.hooman.hypercrown.block.GemReliquaryBlock.accepts(player, new ItemStack(Items.DIAMOND)), "the reliquary took something that isn't a gem");

            data.reliquary.clearContent();
            var menu = new com.hooman.hypercrown.block.GemReliquaryBlock.Menu(0, player.getInventory(), data.reliquary,
                    net.minecraft.world.inventory.ContainerLevelAccess.NULL);
            player.getInventory().setItem(0, mine);
            player.getInventory().setItem(1, theirs);
            int hotbar = com.hooman.hypercrown.block.GemReliquaryBlock.SIZE + 27; // the vault, then the inventory, then the hotbar
            menu.quickMoveStack(player, hotbar);
            menu.quickMoveStack(player, hotbar + 1);
            helper.assertTrue(data.reliquary.getItem(0).is(ModRegistries.CATASTROPHE_GEMS.get(CatastropheGem.WIND_SAPPHIRE).get()) && player.getInventory().getItem(0).isEmpty(), "shift-clicking didn't store the owner's gem");
            helper.assertTrue(player.getInventory().getItem(1).is(theirs.getItem()), "shift-clicking stored someone else's gem");

            // Death wears carried gems, not stored ones.
            ItemStack carried = CatastropheGem.FROST_TOPAZ.stack();
            carried.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), "reliquary_user"));
            player.getInventory().setItem(2, carried);
            data.gemLastDeathTick = -1;
            com.hooman.hypercrown.gem.GemBinding.degradeOnDeath(player);
            helper.assertTrue(GemQuality.of(carried) == GemQuality.WORN, "a carried gem didn't wear");
            helper.assertTrue(GemQuality.of(data.reliquary.getItem(0)) == GemQuality.PRISTINE, "a stored gem wore when its owner died");

            CrownPlayerData copy = new CrownPlayerData();
            copy.deserializeNBT(helper.getLevel().registryAccess(), data.serializeNBT(helper.getLevel().registryAccess()));
            helper.assertTrue(copy.reliquary.getItem(0).is(ModRegistries.CATASTROPHE_GEMS.get(CatastropheGem.WIND_SAPPHIRE).get()) && GemBinding_ownedBy(copy.reliquary.getItem(0), player), "the vault wasn't saved");
        } finally {
            data.reliquary.clearContent();
            player.getInventory().clearContent();
            com.hooman.hypercrown.config.HypercrownConfig.GEM_OWNER_BINDING.set(previousBinding);
        }
        helper.succeed();
    }

    private static boolean GemBinding_ownedBy(ItemStack stack, ServerPlayer player) {
        return com.hooman.hypercrown.gem.GemBinding.ownedBy(stack, player);
    }
}
