package com.hooman.hypercrown.omen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

import java.util.Locale;

/**
 * The omens that can come over the server (see {@link Omens}). Each lasts a few minutes, or happens at once; each has
 * a weight for how often it is picked. The bad ones at the end only come when the config turns them on.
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
    KINGS_BEQUEST(0, 2, BossEvent.BossBarColor.PURPLE, ChatFormatting.DARK_PURPLE),

    // Bad omens (see BadOmens): only while the config's omens.badOmens is on, which it isn't by default.
    /** For a Minecraft day, looking at the sun hurts: a heart a second, through armour. */
    GLARING_SUN(20, 2, true),
    /** Animals near players hiss and blow up; one killed by a player blows up at once. Pets are spared. */
    POWDER_KEGS(5, 2, true),
    /** Animals hunt the nearest player and hit them. Pets are spared. */
    BEASTS_TURN(5, 2, true),
    /** Fall damage counts double. */
    LEADEN_HOUR(3, 2, true),
    /** Now and then the item in a player's main hand slips out of it. */
    BUTTERFINGERS(3, 2, true);

    private final int minutes, weight;
    private final BossEvent.BossBarColor bar;
    private final ChatFormatting color;
    private final boolean bad;

    Omen(int minutes, int weight, BossEvent.BossBarColor bar, ChatFormatting color) {
        this.minutes = minutes;
        this.weight = weight;
        this.bar = bar;
        this.color = color;
        this.bad = false;
    }

    /** A bad omen: a red bar and dark red title. */
    Omen(int minutes, int weight, boolean bad) {
        this.minutes = minutes;
        this.weight = weight;
        this.bar = BossEvent.BossBarColor.RED;
        this.color = ChatFormatting.DARK_RED;
        this.bad = bad;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    /** How long it lasts; 0 for one that happens all at once. */
    public int minutes() { return minutes; }
    public int weight() { return weight; }
    public BossEvent.BossBarColor bar() { return bar; }
    public ChatFormatting color() { return color; }
    /** Whether it is one of the bad omens, which only come when the server turns them on. */
    public boolean bad() { return bad; }

    public Component title() { return Component.translatable("omen.hypercrown." + id()).withStyle(color); }
    public Component description() { return Component.translatable("omen.hypercrown." + id() + ".desc"); }

    public static Omen byId(String id) {
        for (Omen omen : values()) if (omen.id().equals(id)) return omen;
        return null;
    }
}
