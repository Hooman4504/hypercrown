package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.forge.CrownForgeMenu;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.forge.ForgedWeaponRegistry;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import com.hooman.hypercrown.block.AltarStructure;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The weapon questlines and the Forging Altar's ritual. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponQuestTests {
    private WeaponQuestTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name, BlockPos near) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(near));
        player.moveTo(at.x + 1.5, at.y, at.z);
        player.getInventory().clearContent();
        player.getInventory().selected = 8; // the hand apart from where added items go
        return player;
    }

    private static ForgingAltarBlockEntity altar(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModRegistries.FORGING_ALTAR_BLOCK.get());
        return (ForgingAltarBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    /** Items the player dropped on the altar, as the altar would find them. */
    private static List<ItemEntity> drop(GameTestHelper helper, ServerPlayer player, BlockPos at, ItemStack... stacks) {
        List<ItemEntity> items = new ArrayList<>();
        for (ItemStack stack : stacks) {
            ItemEntity item = helper.spawnItem(stack.getItem(), Vec3.atCenterOf(at));
            item.setItem(stack);
            item.setThrower(player);
            items.add(item);
        }
        return items;
    }

    private static void age(ItemEntity item, int ticks) {
        CompoundTag tag = item.saveWithoutId(new CompoundTag());
        tag.putShort("Age", (short) ticks);
        item.load(tag);
    }

    private static ItemStack book(ServerPlayer player, CrownWeaponKind kind) {
        for (ItemStack stack : player.getInventory().items) if (QuestBook.is(stack, kind)) return stack;
        return ItemStack.EMPTY;
    }

    private static String page(ItemStack book) {
        var content = book.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        return content == null ? "" : content.pages().get(0).raw().getString();
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) n += stack.getCount();
        }
        return n;
    }

    /** The altar's ticks for one player's gems, run here at once (the item doesn't move, so it gets there by the time limit). */
    private static void run(ForgingAltarBlockEntity altar, ServerLevel level, ServerPlayer player, int ticks) {
        for (int i = 0; i < ticks; i++) altar.tickOfferings(level, id -> id.equals(player.getUUID()) ? player : null);
    }

    /** Long enough for a gem to float in, spin, and float back. */
    private static final int ROUND_TRIP = 161 + ForgingAltarBlockEntity.SPIN_TICKS + 102;

    private static ItemEntity offer(GameTestHelper helper, ServerPlayer player, ForgingAltarBlockEntity altar, BlockPos pos, ItemStack gem) {
        ItemEntity item = drop(helper, player, pos.east(), gem).get(0);
        altar.offer(player.getUUID(), item);
        return item;
    }

    private static List<ItemEntity> booksOver(GameTestHelper helper, BlockPos pos, CrownWeaponKind kind) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(pos)).inflate(3),
                e -> e.isAlive() && QuestBook.is(e.getItem(), kind));
    }

    /**
     * A gem dropped at the altar floats there, spins, begins its questline (the book appears over the altar) and comes
     * back; the gathering is dropped in; then the gem, base weapon and catalyst start a minute's ritual that makes the
     * weapon, and the book fades.
     */
    @GameTest(template = "test_floor", batch = "weapon_quests")
    public static void aQuestlineEndsInTheRitual(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        ForgingAltarBlockEntity altar = altar(helper, pos);
        ServerPlayer player = player(helper, "quest_forger", pos);
        ServerLevel level = helper.getLevel();
        CrownWeaponKind kind = CrownWeaponKind.APOCALYPSE_BLADE;
        ForgedWeaponRegistry.get(level.getServer()).release(kind);
        WeaponQuestData.get(level.getServer()).finish(player.getUUID());

        ItemEntity gem = offer(helper, player, altar, pos, kind.gemStack());
        helper.assertTrue(gem.isNoGravity(), "a gem dropped at the altar floats");
        run(altar, level, player, 161 + ForgingAltarBlockEntity.SPIN_TICKS - 1);
        helper.assertTrue(ForgingQuests.quest(player) == null && gem.isAlive(), "nothing happens while it spins");
        run(altar, level, player, 1);
        WeaponQuest.Progress quest = ForgingQuests.quest(player);
        helper.assertTrue(quest != null && quest.kind == kind, "once it has spun, its weapon's questline begins");
        helper.assertTrue(booksOver(helper, pos, kind).size() == 1 && book(player, kind).isEmpty(), "and its book appears over the altar");
        run(altar, level, player, 102);
        helper.assertTrue(count(player, kind.gemStack().getItem()) == 1 && !gem.isAlive(), "the gem comes back");
        ItemStack questBook = booksOver(helper, pos, kind).get(0).getItem().copy();
        booksOver(helper, pos, kind).get(0).discard();
        player.getInventory().add(questBook);

        List<ItemEntity> rods = drop(helper, player, pos, new ItemStack(Items.BLAZE_ROD, 40));
        ForgingQuests.dropped(player, altar, rods);
        helper.assertTrue(quest.gathered == 32 && quest.gatherDone(), "the altar takes 32 dropped Blaze Rods");
        helper.assertTrue(count(player, Items.BLAZE_ROD) == 8 && !rods.get(0).isAlive(), "and gives the rest back, got " + count(player, Items.BLAZE_ROD));

        ForgingQuests.journey(player, quest);
        ForgingQuests.deed(player, quest, 1);
        helper.assertTrue(quest.complete(), "journey, gathering and deed: the questline is done");
        helper.assertTrue(page(book(player, kind)).chars().filter(c -> c == '\u2714').count() == 3, "the book shows all three ticked: " + page(book(player, kind)));
        var pages = book(player, kind).get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT).pages();
        String forging = pages.get(1).raw().getString();
        helper.assertTrue(pages.size() == 3 && forging.contains(kind.gemStack().getHoverName().getString())
                && forging.contains(new ItemStack(kind.baseWeapon()).getHoverName().getString())
                && forging.contains(new ItemStack(kind.catalyst()).getHoverName().getString()), "page 2 lists the forging items: " + forging);

        player.getInventory().removeItem(player.getInventory().findSlotMatchingItem(kind.gemStack()), 1);
        List<ItemEntity> parts = drop(helper, player, pos.east(), new ItemStack(kind.baseWeapon()), new ItemStack(kind.catalyst()));
        ForgingQuests.dropped(player, altar, parts);
        helper.assertTrue(parts.get(0).isAlive() && !altar.busy(), "the base and catalyst wait for the gem");
        offer(helper, player, altar, pos, kind.gemStack());
        run(altar, level, player, 161 + ForgingAltarBlockEntity.SPIN_TICKS);
        helper.assertTrue(altar.busy() && altar.offered().size() == 3, "gem, base weapon and catalyst go onto the altar (no book needed)");
        helper.assertTrue(parts.stream().noneMatch(ItemEntity::isAlive), "and leave the platform");

        for (int tick = 0; tick < ForgingAltarBlockEntity.RITUAL_TICKS - 1; tick++) altar.step(level, player);
        helper.assertTrue(altar.busy(), "the ritual takes a full minute");
        altar.step(level, player);
        helper.assertFalse(altar.busy(), "and then ends");
        helper.assertTrue(count(player, kind.outputStack().getItem()) == 1, "the forger gets the weapon");
        helper.assertTrue(book(player, kind).isEmpty(), "and the questline's book is gone");
        helper.assertTrue(ForgedWeaponRegistry.get(level.getServer()).isForged(kind), "the world has made it");
        helper.assertTrue(ForgingQuests.quest(player) == null, "and the questline is over");
        ForgedWeaponRegistry.get(level.getServer()).release(kind);
        helper.succeed();
    }

    /** Taking the gem back while it spins cancels; parts left alone come back; a weapon already made sends the gem back; walking away fails the ritual. */
    @GameTest(template = "test_floor", batch = "weapon_quests")
    public static void theRitualFailsAndWaits(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        ForgingAltarBlockEntity altar = altar(helper, pos);
        ServerPlayer player = player(helper, "quest_leaver", pos);
        ServerLevel level = helper.getLevel();
        CrownWeaponKind kind = CrownWeaponKind.VOID_REAPER;
        ForgedWeaponRegistry registry = ForgedWeaponRegistry.get(level.getServer());
        registry.release(kind);
        WeaponQuestData data = WeaponQuestData.get(level.getServer());
        data.finish(player.getUUID());

        ItemEntity spinning = offer(helper, player, altar, pos, kind.gemStack());
        run(altar, level, player, 170);
        spinning.discard(); // picked up by its owner
        run(altar, level, player, ForgingAltarBlockEntity.SPIN_TICKS);
        helper.assertTrue(ForgingQuests.quest(player) == null && booksOver(helper, pos, kind).isEmpty(), "taking the gem back while it spins begins nothing");

        WeaponQuest.Progress quest = data.start(player.getUUID(), kind);
        quest.journey = true;
        quest.gathered = 16;
        quest.deeds = 10;
        List<ItemEntity> alone = drop(helper, player, pos.east(), new ItemStack(kind.catalyst()));
        age(alone.get(0), ForgingQuests.WAIT_TICKS);
        ForgingQuests.dropped(player, altar, alone);
        helper.assertTrue(!alone.get(0).isAlive() && count(player, kind.catalyst()) == 1, "a part left alone too long comes back");
        player.getInventory().clearContent();

        registry.claim(kind, UUID.randomUUID(), "someone_else");
        ItemEntity gem = offer(helper, player, altar, pos, kind.gemStack());
        run(altar, level, player, ROUND_TRIP);
        helper.assertFalse(altar.busy(), "a weapon already in the world: no ritual");
        helper.assertTrue(!gem.isAlive() && count(player, kind.gemStack().getItem()) == 1, "and the gem comes back");
        registry.release(kind);

        player.getInventory().clearContent();
        drop(helper, player, pos.east(), new ItemStack(kind.baseWeapon()), new ItemStack(kind.catalyst()));
        offer(helper, player, altar, pos, kind.gemStack());
        run(altar, level, player, 161 + ForgingAltarBlockEntity.SPIN_TICKS);
        helper.assertTrue(altar.busy(), "once it is lost, the ritual starts");
        for (int tick = 0; tick < 100; tick++) altar.step(level, player);
        player.moveTo(player.getX() + 18, player.getY(), player.getZ());
        altar.step(level, player);
        helper.assertTrue(altar.busy(), "knocked 18 blocks away, the ritual goes on");
        player.moveTo(player.getX() + 12, player.getY(), player.getZ());
        altar.step(level, player);
        helper.assertFalse(altar.busy(), "going more than 24 blocks away fails it");
        helper.assertTrue(count(player, kind.baseWeapon()) == 1 && count(player, kind.catalyst()) == 1
                && count(player, kind.gemStack().getItem()) == 1, "and gives everything back");
        helper.assertFalse(registry.isForged(kind), "nothing was made");
        helper.assertTrue(ForgingQuests.quest(player) != null && ForgingQuests.quest(player).complete(), "the questline stays done");
        data.finish(player.getUUID());
        helper.succeed();
    }

    /** Dropping another gem once only says which questline you're on; twice switches. */
    @GameTest(template = "test_floor", batch = "weapon_quests")
    public static void switchingTakesTwoDrops(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        ForgingAltarBlockEntity altar = altar(helper, pos);
        ServerPlayer player = player(helper, "quest_switcher", pos);
        ServerLevel level = helper.getLevel();
        WeaponQuestData data = WeaponQuestData.get(level.getServer());
        data.finish(player.getUUID());
        offer(helper, player, altar, pos, CrownWeaponKind.FROSTMAW.gemStack());
        run(altar, level, player, ROUND_TRIP);
        ForgingQuests.quest(player).journey = true;
        offer(helper, player, altar, pos, CrownWeaponKind.GALE_DANCER.gemStack());
        run(altar, level, player, ROUND_TRIP);
        helper.assertTrue(ForgingQuests.quest(player).kind == CrownWeaponKind.FROSTMAW, "one drop of another gem doesn't switch");
        offer(helper, player, altar, pos, CrownWeaponKind.GALE_DANCER.gemStack());
        run(altar, level, player, ROUND_TRIP);
        helper.assertTrue(ForgingQuests.quest(player).kind == CrownWeaponKind.GALE_DANCER && !ForgingQuests.quest(player).journey,
                "a second drop switches, and the old progress is gone");
        helper.assertTrue(count(player, CrownWeaponKind.FROSTMAW.gemStack().getItem()) == 1
                && count(player, CrownWeaponKind.GALE_DANCER.gemStack().getItem()) == 2, "every gem came back");
        for (ItemEntity book : booksOver(helper, pos, CrownWeaponKind.FROSTMAW)) book.discard();
        for (ItemEntity book : booksOver(helper, pos, CrownWeaponKind.GALE_DANCER)) book.discard();
        data.finish(player.getUUID());
        helper.succeed();
    }

    /** Steps are checked where they happen: heights, the Last Hour's day, kills, the Starcaster's treasures. */
    @GameTest(template = "test_floor", batch = "weapon_quests")
    public static void stepsAreCheckedWhereTheyHappen(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        ServerPlayer player = player(helper, "quest_walker", pos);
        ServerLevel level = helper.getLevel();
        WeaponQuestData data = WeaponQuestData.get(level.getServer());

        WeaponQuest.Progress gale = data.start(player.getUUID(), CrownWeaponKind.GALE_DANCER);
        helper.assertFalse(WeaponQuestEvents.journeyHere(player, gale), "the Gale Dancer's journey isn't done on the ground");
        player.setPos(player.getX(), 301, player.getZ());
        helper.assertTrue(WeaponQuestEvents.journeyHere(player, gale), "but is at Y 300");

        WeaponQuest.Progress hour = data.start(player.getUUID(), CrownWeaponKind.LAST_HOUR);
        long now = level.getServer().overworld().getGameTime();
        hour.visits.put("minecraft:the_nether", now - 100);
        hour.visits.put("minecraft:the_end", now - 30000);
        helper.assertFalse(WeaponQuestEvents.journeyHere(player, hour), "the End more than a day ago doesn't count");
        hour.visits.put("minecraft:the_end", now - 200);
        helper.assertTrue(WeaponQuestEvents.journeyHere(player, hour), "all three within a day does");

        WeaponQuest.Progress star = data.start(player.getUUID(), CrownWeaponKind.STARCASTER);
        Phantom phantom = helper.spawn(EntityType.PHANTOM, pos.above());
        phantom.hurt(level.damageSources().playerAttack(player), 1000);
        helper.assertTrue(star.deeds == 1, "killing a Phantom counts for the Starcaster, got " + star.deeds);
        helper.assertTrue(WeaponQuestEvents.treasure(new ItemStack(Items.NAME_TAG)) && !WeaponQuestEvents.treasure(new ItemStack(Items.COD))
                && !WeaponQuestEvents.treasure(new ItemStack(Items.BOW)), "treasure is fishing's treasure, not fish or plain bows");

        data.finish(player.getUUID());
        helper.succeed();
    }

    /** With questlines on, the Crown Forge makes nothing. */
    @GameTest(template = "test_floor", batch = "weapon_quests")
    public static void theCrownForgeMakesNoWeapons(GameTestHelper helper) {
        ServerPlayer player = player(helper, "quest_forge", new BlockPos(1, 1, 1));
        CrownWeaponKind kind = CrownWeaponKind.STARCASTER;
        CrownForgeMenu menu = new CrownForgeMenu(1, player.getInventory());
        menu.slots.get(0).set(kind.gemStack());
        menu.slots.get(1).set(new ItemStack(kind.baseWeapon()));
        menu.slots.get(2).set(new ItemStack(kind.catalyst()));
        helper.assertTrue(menu.slots.get(3).getItem().isEmpty(), "the Crown Forge shows no weapon");
        menu.removed(player);
        helper.succeed();
    }

    /** The altar's platform: ten bare pillars; nothing in it can be broken by a survival player or blown up; a bound gem may be dropped at it. */
    @GameTest(template = "test_floor", batch = "altar_build", timeoutTicks = 200)
    public static void theAltarCantBeBroken(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WeaponQuestData data = WeaponQuestData.get(level.getServer());
        BlockPos old = data.altar();
        BlockPos floor = helper.absolutePos(new BlockPos(1, 0, 1)).offset(0, 0, 400);
        BlockPos altar = AltarStructure.build(level, floor);
        data.setAltar(altar);
        try {
            helper.assertTrue(level.getBlockState(altar).is(ModRegistries.FORGING_ALTAR_BLOCK.get()), "the altar stands in the middle, on its step");
            java.util.Set<BlockPos> braziers = new java.util.HashSet<>();
            for (int i = 0; i < AltarStructure.braziers(); i++) {
                BlockPos brazier = AltarStructure.brazier(altar, i);
                braziers.add(brazier);
                var state = level.getBlockState(brazier);
                helper.assertTrue(state.is(net.minecraft.world.level.block.Blocks.CHISELED_STONE_BRICKS), "pillar " + i + " is capped with chiseled stone bricks");
            }
            helper.assertTrue(braziers.size() == 10, "ten pillars, each in its own place");
            ServerPlayer player = player(helper, "altar_breaker", new BlockPos(1, 1, 1));
            BlockPos stone = floor.offset(2, 0, 0);
            helper.assertFalse(player.gameMode.destroyBlock(stone), "a survival player can't break the floor");
            helper.assertFalse(player.gameMode.destroyBlock(AltarStructure.brazier(altar, 3)), "or a brazier");
            helper.assertFalse(player.gameMode.destroyBlock(floor.offset(2, 1, 0)), "or the floor on top");
            level.explode(null, floor.getX() + 2.5, floor.getY() + 1.5, floor.getZ() + 0.5, 5f, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
            int missing = 0;
            for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) for (int dy = 0; dy <= 3; dy++) {
                var want = AltarStructure.stateAt(dx, dy, dz);
                if (want != null && !level.getBlockState(floor.offset(dx, dy, dz)).is(want.getBlock())) missing++;
            }
            helper.assertTrue(missing == 0, "an explosion leaves every block of it, " + missing + " gone");
            helper.assertTrue(AltarStructure.inZone(altar, floor.offset(3, 1, 3)) && !AltarStructure.inZone(altar, floor.offset(6, 1, 0)),
                    "nothing may be built over the platform, but the ground past it is free");

            // A gem bound to its owner, dropped by them near the altar, is let into the world to float to it.
            ServerPlayer owner = player(helper, "altar_offerer", new BlockPos(1, 1, 1));
            owner.moveTo(floor.getX() + 6.5, floor.getY() + 2, floor.getZ() + 0.5);
            ItemStack bound = CrownWeaponKind.HELIOSCOPE.gemStack();
            bound.set(ModRegistries.OWNER.get(), new com.hooman.hypercrown.item.CrownOwner(owner.getUUID(), owner.getGameProfile().getName()));
            helper.assertTrue(com.hooman.hypercrown.gem.GemBinding.follows(bound), "the gem is bound");
            helper.assertTrue(ForgingQuests.altarNear(owner) != null, "the owner is near the altar");
            ItemEntity dropped = owner.drop(bound, false);
            helper.assertTrue(dropped != null, "the drop happened");
            helper.assertTrue(dropped.isNoGravity() && dropped.getTags().contains(ForgingQuests.OFFERING), "the altar took it up");
            // (Taking a bound gem back empties the dropped item; whether the entity shows in a chunk this far out varies.)
            helper.assertTrue(dropped.isAlive() && dropped.getItem().is(bound.getItem()), "a bound gem dropped near the altar stays in the world, floating");
            helper.assertTrue(owner.getInventory().items.stream().noneMatch(s -> s.is(bound.getItem())), "and doesn't jump back to its owner");
            dropped.discard();
            owner.moveTo(floor.getX() + 20.5, floor.getY() + 2, floor.getZ() + 0.5);
            ItemStack far = bound.copy();
            ItemEntity elsewhere = owner.drop(far, false);
            helper.assertTrue(elsewhere == null || elsewhere.getItem().isEmpty(), "dropped away from the altar it still can't be dropped");
        } finally {
            data.setAltar(old);
        }
        helper.succeed();
    }
}
