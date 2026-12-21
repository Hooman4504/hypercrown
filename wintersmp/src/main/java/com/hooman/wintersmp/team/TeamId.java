package com.hooman.wintersmp.team;

import net.minecraft.ChatFormatting;

import java.util.Locale;

/** The two teams. Their names and colours can be changed; these are what they start as. */
public enum TeamId {
    RED("Red", ChatFormatting.RED),
    BLUE("Blue", ChatFormatting.BLUE);

    public final String defaultName;
    public final ChatFormatting defaultColor;

    TeamId(String defaultName, ChatFormatting defaultColor) {
        this.defaultName = defaultName;
        this.defaultColor = defaultColor;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public TeamId other() {
        return this == RED ? BLUE : RED;
    }

    public static TeamId byId(String id) {
        for (TeamId team : values()) if (team.id().equals(id)) return team;
        return null;
    }
}
