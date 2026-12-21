package com.hooman.wintersmp.events;

import org.jetbrains.annotations.Nullable;

/** The big events an operator schedules (the opening of the End runs with the season; see {@link Dragon}). */
public enum EventKind {
    KOTH("koth"), RACE("race"), VAULT("vault");

    public final String id;

    EventKind(String id) {
        this.id = id;
    }

    public String key() {
        return "event.wintersmp." + id;
    }

    public static @Nullable EventKind byId(String id) {
        for (EventKind kind : values()) if (kind.id.equals(id)) return kind;
        return null;
    }
}
