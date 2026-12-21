package com.hooman.hypercrown.name;

import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * An item's name in neon: its letters bob in a wave and glow, in a rainbow or in one colour ({@code hypercrown:name_style}).
 * Given at an anvil: a Prismatic Shard for the rainbow, a dye for its colour, an Ink Sac to take it off. Where text can't
 * move (chat, death messages, the anvil's own field) the name is a still rainbow, or the one colour.
 *
 * @param color the colour as 0xRRGGBB, or -1 for the rainbow
 */
public record NameStyle(int color) {
    public static final NameStyle RAINBOW = new NameStyle(-1);

    public static final Codec<NameStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("color").forGetter(s -> s.rainbow() ? Optional.empty() : Optional.of(s.color))
    ).apply(i, c -> new NameStyle(c.map(v -> v & 0xFFFFFF).orElse(-1))));
    public static final StreamCodec<ByteBuf, NameStyle> STREAM_CODEC = ByteBufCodecs.INT.map(NameStyle::new, NameStyle::color);

    /**
     * How far round the rainbow each letter is from the one before in a name {@code length} letters long: as in the crown
     * intro's title, but spread wider over a short name so it still shows several colours.
     */
    public static float hueStep(int length) {
        return Math.max(0.075f, 0.45f / Math.max(1, length));
    }

    public boolean rainbow() { return color < 0; }

    /** The rainbow's colour {@code hue} of the way round (any number; only its fraction counts), as 0xRRGGBB. */
    public static int rainbowColor(float hue) {
        return Mth.hsvToRgb(hue - Mth.floor(hue), 0.75f, 1f);
    }

    /** The still colour of letter {@code index} of {@code length}, as 0xRRGGBB. */
    public int stillColor(int index, int length) {
        return rainbow() ? rainbowColor(index * hueStep(length)) : color;
    }

    /** A dye's colour as neon: bright and clear (the game's own dye colours for text are muted). */
    public static int neon(DyeColor dye) {
        return switch (dye) {
            case WHITE -> 0xF4F4FF;
            case ORANGE -> 0xFF9A2E;
            case MAGENTA -> 0xFF4FE0;
            case LIGHT_BLUE -> 0x4FD8FF;
            case YELLOW -> 0xFFE83D;
            case LIME -> 0x8BFF3D;
            case PINK -> 0xFF8AC8;
            case GRAY -> 0x9AA0B0;
            case LIGHT_GRAY -> 0xD0D6E0;
            case CYAN -> 0x2EE6D6;
            case PURPLE -> 0xB05CFF;
            case BLUE -> 0x4A6BFF;
            case BROWN -> 0xD08A4A;
            case GREEN -> 0x3DDC4A;
            case RED -> 0xFF3D3D;
            case BLACK -> 0x50506A;
        };
    }

    /** {@code name} with each letter coloured as this style colours it still; everything else about the text kept. */
    public MutableComponent colour(Component name) {
        MutableComponent out = Component.empty();
        int[] index = {0};
        int length = name.getString().codePointCount(0, name.getString().length());
        name.visit((style, text) -> {
            text.codePoints().forEach(cp -> {
                Style letter = style.withColor(TextColor.fromRgb(stillColor(index[0]++, length)));
                out.append(Component.literal(Character.toString(cp)).withStyle(letter));
            });
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** What the anvil makes: the item, and how many levels it costs. */
    public record AnvilResult(ItemStack output, int cost) {}

    /**
     * The anvil's result with {@code left} in the first slot, {@code right} in the second and {@code name} typed, if the
     * second slot holds a name material: a Prismatic Shard (rainbow, 3 levels), a dye (its colour, 1 level) or an Ink Sac
     * (taking the style off, 1 level). A changed name is applied as vanilla would, for a level more. Null when the slot holds
     * none of these, or when nothing would change.
     */
    public static @Nullable AnvilResult anvil(ItemStack left, ItemStack right, @Nullable String name) {
        if (left.isEmpty() || right.isEmpty()) return null;
        NameStyle current = left.get(ModRegistries.NAME_STYLE.get());
        NameStyle target;
        int cost;
        if (right.is(ModRegistries.PRISMATIC_SHARD.get())) {
            target = RAINBOW;
            cost = 3;
        } else if (right.getItem() instanceof DyeItem dye) {
            target = new NameStyle(neon(dye.getDyeColor()));
            cost = 1;
        } else if (right.is(Items.INK_SAC)) {
            target = null;
            cost = 1;
        } else {
            return null;
        }
        ItemStack out = left.copy();
        boolean changed = false;
        if (target == null) {
            if (current != null) {
                out.remove(ModRegistries.NAME_STYLE.get());
                changed = true;
            }
        } else if (!target.equals(current)) {
            out.set(ModRegistries.NAME_STYLE.get(), target);
            changed = true;
        }
        // The name, as the anvil does it.
        if (name != null && !StringUtil.isBlank(name)) {
            if (!name.equals(left.getHoverName().getString())) {
                out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
                changed = true;
                cost++;
            }
        } else if (left.has(DataComponents.CUSTOM_NAME)) {
            out.remove(DataComponents.CUSTOM_NAME);
            changed = true;
            cost++;
        }
        return changed ? new AnvilResult(out, cost) : null;
    }
}
