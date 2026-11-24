package com.hooman.hypercrown.ban;

import net.minecraft.network.chat.Component;

/** How ban lengths and times are put into words, the same on the server's messages and the client's board. */
public final class BanText {
    private BanText() {}

    public static final long HOUR = 3_600_000L, MINUTE = 60_000L;

    /** A ban's length: "3 days", "12 hours", "until lifted". */
    public static Component length(int hours) {
        if (hours <= 0) return Component.translatable("ban.hypercrown.length.lasting");
        if (hours % 24 == 0) return Component.translatable(hours == 24 ? "ban.hypercrown.length.day" : "ban.hypercrown.length.days", hours / 24);
        return Component.translatable(hours == 1 ? "ban.hypercrown.length.hour" : "ban.hypercrown.length.hours", hours);
    }

    /** A length as a command word: 1d, 12h, permanent. */
    public static String token(int hours) {
        if (hours <= 0) return "permanent";
        return hours % 24 == 0 ? hours / 24 + "d" : hours + "h";
    }

    /** Reads a length word (1d, 12h, permanent); -1 if it isn't one. */
    public static int parse(String token) {
        String t = token.trim().toLowerCase(java.util.Locale.ROOT);
        if (t.equals("permanent") || t.equals("forever") || t.equals("lifted")) return 0;
        try {
            if (t.endsWith("d")) return Math.max(-1, Integer.parseInt(t.substring(0, t.length() - 1)) * 24);
            if (t.endsWith("h")) return Math.max(-1, Integer.parseInt(t.substring(0, t.length() - 1)));
            return Math.max(-1, Integer.parseInt(t));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Time left, short: "2d 4h", "3h 12m", "4:07", "0:00". */
    public static String left(long ms) {
        if (ms <= 0) return "0:00";
        long minutes = ms / MINUTE;
        if (minutes >= 24 * 60) return minutes / (24 * 60) + "d " + (minutes / 60) % 24 + "h";
        if (minutes >= 60) return minutes / 60 + "h " + minutes % 60 + "m";
        long seconds = (ms + 999) / 1000;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    /** "2d 4h left" or "until lifted" for a ban. */
    public static Component remaining(Ban ban, long now) {
        return ban.lasting() ? Component.translatable("ban.hypercrown.length.lasting")
                : Component.translatable("ban.hypercrown.left", left(ban.until() - now));
    }

    /** "vote 6–1" or "by Steve" for a ban. */
    public static Component source(Ban ban) {
        return ban.byVote() ? Component.translatable("ban.hypercrown.by_vote", ban.yes(), ban.no())
                : Component.translatable("ban.hypercrown.by_admin", ban.admin());
    }
}
