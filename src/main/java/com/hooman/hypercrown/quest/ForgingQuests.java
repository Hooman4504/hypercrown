package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.block.AltarStructure;
import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.forge.ForgedWeaponRegistry;
import com.hooman.hypercrown.item.CatastropheGemItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The weapon questlines and the Forging Altar's side of them. Everything is done by dropping items at the altar: a
 * catastrophe gem dropped near it floats to it, spins, and begins its weapon's questline (the book appears over the
 * altar, and the gem floats back); the gathering's items dropped on the platform are taken; and with the questline done,
 * the gem, base weapon and catalyst start the ritual, which runs in {@link ForgingAltarBlockEntity}. A step being done is
 * noted here, and the player's books kept in step.
 */
public final class ForgingQuests {
    private ForgingQuests() {}

    /** How long a gem must be dropped again to switch questlines, and how long a part of the forging lies before it's given back. */
    public static final int SWITCH_TICKS = 200, WAIT_TICKS = 200;
    private record Switch(CrownWeaponKind kind, long until) {}
    private static final Map<UUID, Switch> SWITCHES = new HashMap<>();

    public static boolean enabled() {
        try {
            return HypercrownConfig.WEAPON_QUESTS.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    public static @Nullable WeaponQuest.Progress quest(ServerPlayer player) {
        return WeaponQuestData.get(player.server).quest(player.getUUID());
    }

    // ------------------------------------------------------------------ progress

    /** The journey is done (if it wasn't). */
    public static void journey(ServerPlayer player, WeaponQuest.Progress quest) {
        if (quest.journey) return;
        quest.journey = true;
        changed(player, quest, WeaponQuest.Step.JOURNEY);
    }

    /** One more deed (or {@code count} more). */
    public static void deed(ServerPlayer player, WeaponQuest.Progress quest, int count) {
        if (quest.deedDone()) return;
        quest.deeds = Math.min(quest.def().deedCount(), quest.deeds + count);
        changed(player, quest, quest.deedDone() ? WeaponQuest.Step.DEED : null);
    }

    /** More of the gathering. */
    public static void gathered(ServerPlayer player, WeaponQuest.Progress quest, int count) {
        if (quest.gatherDone()) return;
        quest.gathered = Math.min(quest.def().gatherCount(), quest.gathered + count);
        changed(player, quest, quest.gatherDone() ? WeaponQuest.Step.GATHER : null);
    }

    /** Saves, keeps the books in step, and tells the player when a step (or the whole questline) is done. */
    private static void changed(ServerPlayer player, WeaponQuest.Progress quest, @Nullable WeaponQuest.Step finished) {
        WeaponQuestData.get(player.server).setDirty();
        QuestBook.sync(player, quest);
        if (finished == null) return;
        player.displayClientMessage(Component.translatable("message.hypercrown.quest.step_done",
                Component.translatable(finished.key(quest.kind))).withStyle(ChatFormatting.GREEN), false);
        if (quest.complete()) {
            player.displayClientMessage(Component.translatable("message.hypercrown.quest.complete", quest.kind.kindName(),
                    quest.kind.gemStack().getHoverName(), new ItemStack(quest.kind.baseWeapon()).getHoverName(),
                    new ItemStack(quest.kind.catalyst()).getHoverName()).withStyle(ChatFormatting.GOLD), false);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.4f);
        }
    }

    /** The questline's steps, one line each, ticked or counted. */
    public static List<Component> lines(CrownWeaponKind kind, boolean journey, int gathered, int deeds) {
        WeaponQuest.Def def = WeaponQuest.def(kind);
        List<Component> lines = new ArrayList<>();
        lines.add(line(Component.translatable(WeaponQuest.Step.JOURNEY.key(kind)), journey));
        lines.add(line(counted(WeaponQuest.Step.GATHER.key(kind), gathered, def.gatherCount()), gathered >= def.gatherCount()));
        lines.add(line(counted(WeaponQuest.Step.DEED.key(kind), deeds, def.deedCount()), deeds >= def.deedCount()));
        return lines;
    }

    private static MutableComponent counted(String key, int have, int need) {
        MutableComponent text = Component.translatable(key);
        return need > 1 ? Component.translatable("tooltip.hypercrown.writ.count", text, Math.min(have, need), need) : text;
    }

    private static Component line(MutableComponent text, boolean done) {
        return Component.literal(done ? "✔ " : "• ").append(text).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    /** What the altar says when used: the player's questline, or how to begin one. */
    public static void showProgress(ServerPlayer player) {
        WeaponQuest.Progress quest = quest(player);
        if (quest == null) {
            tell(player, "message.hypercrown.altar.hint", ChatFormatting.GRAY);
            return;
        }
        player.displayClientMessage(Component.translatable("message.hypercrown.altar.progress", quest.kind.kindName()).withStyle(ChatFormatting.GOLD), false);
        for (Component line : lines(quest.kind, quest.journey, quest.gathered, quest.deeds)) player.displayClientMessage(line, false);
    }

    // ------------------------------------------------------------------ items dropped on the altar

    /** The tag on a gem dropped near the altar, which floats to it (a bound gem is let into the world for this). */
    public static final String OFFERING = "hypercrown_altar_offering";
    /** How far from the altar (horizontally) a dropped gem is taken up by it. */
    public static final double OFFER_REACH = 8;

    /** The world's altar, if this spot is near enough to it for a dropped gem to float to it. */
    public static @Nullable ForgingAltarBlockEntity altarNear(ServerPlayer player) {
        if (!enabled()) return null;
        BlockPos at = WeaponQuestData.get(player.server).altar();
        if (at == null || player.level() != player.server.overworld() || !player.level().isLoaded(at)) return null;
        double dx = player.getX() - (at.getX() + 0.5), dz = player.getZ() - (at.getZ() + 0.5);
        double dy = player.getY() - AltarStructure.floorOf(at);
        if (dx * dx + dz * dz > OFFER_REACH * OFFER_REACH || dy < -2 || dy > 10) return null;
        return player.level().getBlockEntity(at) instanceof ForgingAltarBlockEntity altar ? altar : null;
    }

    /** What becomes of a gem that has spun at the altar's heart. */
    public enum Arrival { RETURN, WAIT, TAKEN }

    /**
     * A gem has floated to the altar and spun there: it begins (or, dropped twice, switches to) its weapon's questline,
     * whose book appears over the altar, and floats back; with that weapon's questline done, it stays to be forged.
     */
    public static Arrival gemArrived(ServerPlayer player, ForgingAltarBlockEntity altar, ItemEntity item, long droppedAt) {
        if (!(item.getItem().getItem() instanceof CatastropheGemItem gem)) return Arrival.RETURN;
        CrownWeaponKind kind = WeaponQuest.weaponOf(gem.gem());
        if (kind == null) return Arrival.RETURN;
        WeaponQuest.Progress quest = quest(player);
        if (altar.busy()) {
            tell(player, "message.hypercrown.altar.busy", ChatFormatting.RED, altar.forgerName());
            return Arrival.RETURN;
        }
        if (quest != null && quest.kind == kind && quest.complete()) {
            if (HypercrownConfig.UNIQUE_FORGED_WEAPONS.get() && ForgedWeaponRegistry.get(player.server).isForged(kind)) {
                ForgedWeaponRegistry.Entry maker = ForgedWeaponRegistry.get(player.server).forger(kind);
                tell(player, "message.hypercrown.altar.taken", ChatFormatting.RED, kind.kindName(), maker == null ? "?" : maker.name());
                return Arrival.RETURN;
            }
            if (tryForge(player, altar, item)) return Arrival.TAKEN;
            tell(player, "message.hypercrown.altar.gem_waits", ChatFormatting.YELLOW, new ItemStack(kind.baseWeapon()).getHoverName(),
                    new ItemStack(kind.catalyst()).getHoverName());
            return Arrival.WAIT;
        }
        long now = player.server.overworld().getGameTime();
        if (quest != null && quest.kind != kind) {
            Switch pending = SWITCHES.get(player.getUUID());
            if (pending == null || pending.kind != kind || droppedAt > pending.until) {
                SWITCHES.put(player.getUUID(), new Switch(kind, now + SWITCH_TICKS));
                tell(player, "message.hypercrown.altar.other_quest", ChatFormatting.YELLOW, quest.kind.kindName(), kind.kindName());
                return Arrival.RETURN;
            }
            quest = null; // dropped again in time: switch
        }
        SWITCHES.remove(player.getUUID());
        boolean begun = quest == null;
        if (begun) {
            quest = WeaponQuestData.get(player.server).start(player.getUUID(), kind);
            player.displayClientMessage(Component.translatable("message.hypercrown.altar.begun", kind.kindName()).withStyle(ChatFormatting.GOLD), false);
            for (Component line : lines(kind, false, 0, 0)) player.displayClientMessage(line, false);
        } else {
            showProgress(player);
        }
        if (begun || !QuestBook.carries(player, kind)) altar.spawnBook(player, QuestBook.make(quest));
        QuestBook.sync(player, quest);
        return Arrival.RETURN;
    }

    /** With the gem at the altar's heart, the base weapon and catalyst this player dropped on the platform start the ritual. */
    public static boolean tryForge(ServerPlayer player, ForgingAltarBlockEntity altar, ItemEntity gem) {
        WeaponQuest.Progress quest = quest(player);
        if (quest == null || !quest.complete() || altar.busy()) return false;
        CrownWeaponKind kind = quest.kind;
        List<ItemEntity> mine = altar.droppedBy(player.getUUID());
        ItemEntity base = find(mine, s -> s.is(kind.baseWeapon()));
        ItemEntity catalyst = find(mine, s -> s.is(kind.catalyst()));
        if (base == null || catalyst == null) return false;
        List<ItemStack> offered = new ArrayList<>();
        for (ItemEntity part : new ItemEntity[]{gem, base, catalyst}) {
            offered.add(part.getItem().split(1));
            if (part.getItem().isEmpty()) part.discard();
            else if (part != gem) giveBack(player, part);
        }
        altar.begin(player, kind, offered);
        return true;
    }

    /**
     * Items one player dropped on the altar's platform (the altar gathers them each few ticks). Only the gathering and,
     * with a questline done, its base weapon and catalyst are touched; gems float to the altar on their own (see
     * {@link ForgingAltarBlockEntity#offer}), and anything else lies there as usual.
     */
    public static void dropped(ServerPlayer player, ForgingAltarBlockEntity altar, List<ItemEntity> items) {
        items = AltarRites.dropped(player, altar, items);
        if (!enabled() || items.isEmpty()) return;
        WeaponQuest.Progress quest = WeaponQuestData.get(player.server).quest(player.getUUID());
        List<ItemEntity> relevant = new ArrayList<>();
        for (ItemEntity item : items) if (item.isAlive() && relevant(quest, item.getItem())) relevant.add(item);
        if (relevant.isEmpty()) return;
        if (altar.busy()) {
            for (ItemEntity item : relevant) giveBack(player, item);
            tell(player, "message.hypercrown.altar.busy", ChatFormatting.RED, altar.forgerName());
            return;
        }
        if (quest.complete()) {
            forgeParts(player, altar, quest, relevant);
            return;
        }
        for (ItemEntity item : relevant) {
            ItemStack stack = item.getItem();
            int taken = Math.min(stack.getCount(), quest.def().gatherCount() - quest.gathered);
            stack.shrink(taken);
            if (stack.isEmpty()) item.discard();
            else giveBack(player, item);
            altar.getLevel().playSound(null, altar.getBlockPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, 0.8f);
            gathered(player, quest, taken);
            if (!quest.gatherDone()) tell(player, "message.hypercrown.altar.handed_in", ChatFormatting.YELLOW, taken, quest.gathered, quest.def().gatherCount());
            if (quest.gatherDone()) break;
        }
    }

    private static boolean relevant(@Nullable WeaponQuest.Progress quest, ItemStack stack) {
        if (quest == null) return false;
        if (!quest.gatherDone()) return quest.def().gatherItem() != null && stack.is(quest.def().gatherItem());
        return quest.complete() && (stack.is(quest.kind.baseWeapon()) || stack.is(quest.kind.catalyst()));
    }

    /**
     * The base weapon or catalyst of a finished questline lying on the platform. With the gem waiting at the altar the
     * ritual starts; with it on its way they wait for it; otherwise, left for {@link #WAIT_TICKS}, they are given back
     * with a note of what's missing.
     */
    private static void forgeParts(ServerPlayer player, ForgingAltarBlockEntity altar, WeaponQuest.Progress quest, List<ItemEntity> parts) {
        CrownWeaponKind kind = quest.kind;
        if (HypercrownConfig.UNIQUE_FORGED_WEAPONS.get() && ForgedWeaponRegistry.get(player.server).isForged(kind)) {
            for (ItemEntity part : parts) giveBack(player, part);
            ForgedWeaponRegistry.Entry maker = ForgedWeaponRegistry.get(player.server).forger(kind);
            tell(player, "message.hypercrown.altar.taken", ChatFormatting.RED, kind.kindName(), maker == null ? "?" : maker.name());
            return;
        }
        ItemEntity gem = altar.waitingGem(player.getUUID());
        if (gem != null && tryForge(player, altar, gem)) {
            altar.taken(gem);
            return;
        }
        if (gem != null || altar.gemComing(player.getUUID())) return; // waiting with the gem, or for it
        boolean stale = false;
        for (ItemEntity part : parts) stale |= part.getAge() >= WAIT_TICKS;
        if (!stale) return; // the rest may still be on its way
        ItemEntity base = find(parts, s -> s.is(kind.baseWeapon()));
        ItemEntity catalyst = find(parts, s -> s.is(kind.catalyst()));
        List<Component> missing = new ArrayList<>();
        if (gem == null) missing.add(kind.gemStack().getHoverName());
        if (base == null) missing.add(new ItemStack(kind.baseWeapon()).getHoverName());
        if (catalyst == null) missing.add(new ItemStack(kind.catalyst()).getHoverName());
        for (ItemEntity part : parts) giveBack(player, part);
        tell(player, "message.hypercrown.altar.missing", ChatFormatting.RED, list(missing));
    }

    public static MutableComponent list(List<Component> parts) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < parts.size(); i++) list.append(i == 0 ? Component.empty() : Component.literal(", ")).append(parts.get(i));
        return list;
    }

    private static @Nullable ItemEntity find(List<ItemEntity> items, java.util.function.Predicate<ItemStack> test) {
        for (ItemEntity item : items) if (item.isAlive() && test.test(item.getItem())) return item;
        return null;
    }

    /** Hands a dropped item back to the player who dropped it. */
    static void giveBack(ServerPlayer player, ItemEntity item) {
        ItemStack stack = item.getItem().copy();
        item.discard();
        give(player, stack);
    }

    /** Puts an item in the player's inventory, or at their feet (with no thrower, so the altar leaves it be) if it's full. */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            ItemEntity left = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
            left.setPickUpDelay(40);
            player.level().addFreshEntity(left);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.2f);
    }

    public static void tell(ServerPlayer player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(color), true);
    }

    /** Where the altar is, for messages ("x, z"), or null if the world has none. */
    public static @Nullable String altarSpot(net.minecraft.server.MinecraftServer server) {
        BlockPos pos = WeaponQuestData.get(server).altar();
        return pos == null ? null : pos.getX() + ", " + pos.getZ();
    }
}
