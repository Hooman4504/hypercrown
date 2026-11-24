package com.hooman.hypercrown.omen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

import java.util.Locale;

/**
 * The omens that can come over the server (see {@link Omens}). Each lasts a few minutes, or happens at once; each has
 * a weight for how often it is picked.
 */
public enum Omen {
    /** Deepslate gives up catastrophe gems four times as often; structure chests twice. */
    DEEP_STIRS(20, 3, BossEvent.BossBarColor.BLUE, ChatFormatting.AQUA),
    /** Every player killed by another drops a soul shard, whatever their cooldown, with two more whispers. */
    SOUL_HARVEST(15, 3, BossEvent.BossBarColor.RED, ChatFormatting.DARK_RED),
    /** One or two players glow and are shown on the bar. Whoever kills one wins an artifact; a survivor keeps one. */
    THE_MARKED(10, 3, BossEvent.BossBarColor.RED, ChatFormatting.RED),
    /** Cooldowns running when it comes are halved, and new ones run at half length. */
    QUICKENING(10, 3, BossEvent.BossBarColor.GREEN, ChatFormatting.GREEN),
    /** Everyone jumps high and falls slowly; nothing takes fall damage. */
    GRAVITY_LAPSE(5, 2, BossEvent.BossBarColor.WHITE, ChatFormatting.WHITE),
    /** Ores drop double, and experience is worth double. */
    GOLDEN_HOUR(15, 3, BossEvent.BossBarColor.YELLOW, ChatFormatting.GOLD),
    /** The crown's hold time counts double, and the bar shows exactly where its holder is. */
    CORONATION(10, 2, BossEvent.BossBarColor.YELLOW, ChatFormatting.YELLOW),
    /** Artifacts fall from the sky around the world, and one player is handed one. */
    STARFALL(0, 3, BossEvent.BossBarColor.PURPLE, ChatFormatting.LIGHT_PURPLE),
    /** The pieces of the Old King's Regalia go to different players, broken. Once per season. */
    KINGS_BEQUEST(0, 2, BossEvent.BossBarColor.PURPLE, ChatFormatting.DARK_PURPLE);

    private final int minutes, weight;
    private final BossEvent.BossBarColor bar;
    private final ChatFormatting color;

    Omen(int minutes, int weight, BossEvent.BossBarColor bar, ChatFormatting color) {
        this.minutes = minutes;
        this.weight = weight;
        this.bar = bar;
        this.color = color;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    /** How long it lasts; 0 for one that happens all at once. */
    public int minutes() { return minutes; }
    public int weight() { return weight; }
    public BossEvent.BossBarColor bar() { return bar; }
    public ChatFormatting color() { return color; }

    public Component title() { return Component.translatable("omen.hypercrown." + id()).withStyle(color); }
    public Component description() { return Component.translatable("omen.hypercrown." + id() + ".desc"); }

    public static Omen byId(String id) {
        for (Omen omen : values()) if (omen.id().equals(id)) return omen;
        return null;
    }
}
