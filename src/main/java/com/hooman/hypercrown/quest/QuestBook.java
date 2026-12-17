package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * A weapon's questline as a vanilla Written Book ("Questline: Apocalypse Blade", by the Forging Altar): page 1 its three
 * steps, ticked as they are done; page 2 the three items that forge it (not the gathering's); page 3 how the ritual goes. Marked with its weapon in custom data.
 * The server rewrites the pages as the holder's progress changes; the progress itself is kept by the server, not the book.
 */
public final class QuestBook {
    private QuestBook() {}

    private static final String TAG = "hypercrown_quest";
    public static final String AUTHOR = "The Forging Altar";

    public static @Nullable CrownWeaponKind kindOf(ItemStack stack) {
        if (!stack.is(Items.WRITTEN_BOOK)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : WeaponQuest.byId(data.copyTag().getString(TAG));
    }

    public static boolean is(ItemStack stack, @Nullable CrownWeaponKind kind) {
        CrownWeaponKind of = kindOf(stack);
        return of != null && (kind == null || of == kind);
    }

    public static ItemStack make(WeaponQuest.Progress quest) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG, quest.kind.id());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        write(stack, quest);
        return stack;
    }

    /** Rewrites the book's pages from the questline's progress. */
    public static void write(ItemStack stack, WeaponQuest.Progress quest) {
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title(quest.kind)), AUTHOR, 0,
                List.of(Filterable.passThrough(stepsPage(quest)), Filterable.passThrough(forgePage(quest.kind)),
                        Filterable.passThrough(ritualPage(quest.kind))), true));
    }

    /** Every book of this questline the player carries shows where they stand. */
    public static void sync(ServerPlayer player, WeaponQuest.Progress quest) {
        for (ItemStack stack : player.getInventory().items) if (is(stack, quest.kind)) write(stack, quest);
        for (ItemStack stack : player.getInventory().offhand) if (is(stack, quest.kind)) write(stack, quest);
    }

    public static boolean carries(ServerPlayer player, CrownWeaponKind kind) {
        for (ItemStack stack : player.getInventory().items) if (is(stack, kind)) return true;
        for (ItemStack stack : player.getInventory().offhand) if (is(stack, kind)) return true;
        return false;
    }

    /** The book's title, in English (titles are plain text; at most 32 characters). */
    public static String title(CrownWeaponKind kind) {
        return "Questline: " + englishName(kind);
    }

    public static String englishName(CrownWeaponKind kind) {
        if (kind == CrownWeaponKind.LAST_HOUR) return "The Last Hour";
        StringBuilder name = new StringBuilder();
        for (String word : kind.id().split("_")) {
            if (!name.isEmpty()) name.append(' ');
            name.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return name.toString();
    }

    private static Component stepsPage(WeaponQuest.Progress quest) {
        MutableComponent page = Component.empty();
        page.append(Component.translatable("book.hypercrown.quest.heading").withStyle(ChatFormatting.DARK_GRAY)).append("\n");
        page.append(Component.empty().append(quest.kind.kindName()).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)).append("\n\n");
        WeaponQuest.Def def = quest.def();
        step(page, Component.translatable(WeaponQuest.Step.JOURNEY.key(quest.kind)), quest.journey);
        step(page, counted(WeaponQuest.Step.GATHER.key(quest.kind), quest.gathered, def.gatherCount()), quest.gatherDone());
        step(page, counted(WeaponQuest.Step.DEED.key(quest.kind), quest.deeds, def.deedCount()), quest.deedDone());
        if (quest.complete()) page.append(Component.translatable("book.hypercrown.quest.done").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD));
        else page.append(Component.translatable("book.hypercrown.quest.then").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        return page;
    }

    private static void step(MutableComponent page, MutableComponent text, boolean done) {
        page.append(Component.literal(done ? "✔ " : "☐ ").withStyle(done ? ChatFormatting.DARK_GREEN : ChatFormatting.DARK_GRAY))
                .append(text.withStyle(done ? ChatFormatting.DARK_GREEN : ChatFormatting.BLACK)).append("\n\n");
    }

    private static MutableComponent counted(String key, int have, int need) {
        MutableComponent text = Component.translatable(key);
        return need > 1 ? Component.translatable("tooltip.hypercrown.writ.count", text, Math.min(have, need), need) : text;
    }

    /** The forging items, listed one to a line. */
    private static Component forgePage(CrownWeaponKind kind) {
        MutableComponent page = Component.empty();
        page.append(Component.translatable("book.hypercrown.quest.forge_heading").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)).append("\n\n");
        page.append(Component.translatable("book.hypercrown.quest.forge_intro", kind.kindName()).withStyle(ChatFormatting.BLACK)).append("\n\n");
        for (ItemStack item : List.of(kind.gemStack(), new ItemStack(kind.baseWeapon()), new ItemStack(kind.catalyst()))) {
            page.append(Component.literal("\u25C6 ").withStyle(ChatFormatting.DARK_PURPLE))
                    .append(Component.empty().append(item.getHoverName()).withStyle(ChatFormatting.BLACK, ChatFormatting.BOLD)).append("\n");
        }
        page.append("\n").append(Component.translatable("book.hypercrown.quest.forge_note").withStyle(ChatFormatting.DARK_GRAY));
        return page;
    }

    private static Component ritualPage(CrownWeaponKind kind) {
        return Component.translatable("book.hypercrown.quest.forge", kind.gemStack().getHoverName(),
                new ItemStack(kind.baseWeapon()).getHoverName(), new ItemStack(kind.catalyst()).getHoverName(),
                (int) com.hooman.hypercrown.block.ForgingAltarBlockEntity.REACH);
    }
}
