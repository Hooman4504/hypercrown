package com.hooman.hypercrown.command;

import java.util.List;
import java.util.Map;

/**
 * The commands the Crown Manual explains, page by page: the players' page in the Server chapter, and the operators'
 * chapter (shown only to operators). Each row's text is {@code manual.command.<id>}. Kept apart from the manual's
 * screen code so that a GameTest can check every one against the server's real commands.
 */
public final class CommandGuide {
    private CommandGuide() {}

    /** A command ({@code usage}, as typed), or a heading over the rows after it ({@code id} null, {@code usage} its key). */
    public record Row(String id, String usage) {
        public boolean heading() { return id == null; }
    }

    private static Row row(String id, String usage) { return new Row(id, usage); }
    private static Row heading(String key) { return new Row(null, key); }

    /** Commands anyone can use. */
    public static final List<Row> PLAYERS = List.of(
        row("bans", "/bans"),
        row("bans_list", "/bans list"),
        row("bans_propose", "/bans propose item <item> <length> [reason]"),
        row("bans_vote", "/bans vote <n> yes|no"),
        row("bans_lift", "/bans lift item <item> [reason]"),
        row("trade", "/trade <player>"),
        row("trade_accept", "/trade accept [player]"),
        row("trade_cancel", "/trade cancel"),
        row("startergem", "/startergem"),
        row("deaths", "/deaths"));

    /** The operator chapter's pages, in order, by page id. */
    public static final List<Map.Entry<String, List<Row>>> OPERATORS = List.of(
            Map.entry("op_crown", List.of(
                row("status", "/hypercrown status"),
                row("reset", "/hypercrown reset"),
                row("contest_status", "/hypercrown contest status"),
                row("contest_sethold", "/hypercrown contest sethold <minutes>"),
                row("contest_newseason", "/hypercrown contest newseason"))),
            Map.entry("op_forging", List.of(
                row("weapons", "/hypercrown weapons"),
                row("weapons_release", "/hypercrown weapons release <weapon>"),
                row("altar", "/hypercrown altar"),
                row("altar_here", "/hypercrown altar here"),
                row("altar_place", "/hypercrown altar place <x y z>"))),
            Map.entry("op_players", List.of(
                row("deaths_other", "/deaths <player>"),
                row("startergem_reset", "/hypercrown startergem reset <players>"),
                row("resetgemcooldowns", "/hypercrown resetgemcooldowns [players]"),
                row("gems_setaside", "/hypercrown gems setaside <player>"),
                row("gems_restore", "/hypercrown gems restore <player> <n>"),
                row("gems_audit", "/hypercrown gems audit <players>"))),
            Map.entry("op_cooldowns", List.of(
                row("cooldowns", "/hypercrown cooldowns"),
                row("cooldowns_clear", "/hypercrown cooldowns clear [players]"),
                row("cooldowns_off", "/hypercrown cooldowns off [players]"),
                row("cooldowns_on", "/hypercrown cooldowns on [players]"),
                row("moves_unlock", "/hypercrown moves unlock [players] [gem]"),
                row("moves_lock", "/hypercrown moves lock [players] [gem]"))),
            Map.entry("op_omens", List.of(
                row("omen_status", "/hypercrown omen status"),
                row("omen_start", "/hypercrown omen start <omen>"),
                row("omen_stop", "/hypercrown omen stop"),
                row("omen_next", "/hypercrown omen next <minutes>"),
                row("artifact", "/hypercrown artifact <artifact> <players>"),
                row("regalia_reset", "/hypercrown regalia reset"))),
            Map.entry("op_bans", List.of(
                row("admin_ban", "/bans admin ban item <item> [length] [reason]"),
                row("admin_lift", "/bans admin lift item <item>"),
                row("admin_cancel", "/bans admin cancel <vote>"),
                row("admin_close", "/bans admin close <vote>"),
                row("admin_resetcooldowns", "/bans admin resetcooldowns"))),
            Map.entry("op_dev", List.of(
                row("dev", "/hypercrown dev"),
                row("dev_reload", "/hypercrown dev reload"),
                heading("testing"),
                row("fx_rubyjet", "/hypercrown fx rubyjet [small|medium|large] [narrow|wide]"),
                row("fx_rubyblast", "/hypercrown fx rubyblast [small|medium|large]"),
                heading("practice"),
                row("bot_spawn", "/hypercrown bot spawn [kit] [gems] [skill]"),
                row("bot_duel", "/hypercrown bot duel [kit] [gems] [skill]"),
                row("bot_remove", "/hypercrown bot remove [all]"),
                row("bot_list", "/hypercrown bot list"),
                row("bot_report", "/hypercrown bot report"),
                row("fight_report", "/fightreport"),
                heading("recording"),
                row("cam_point", "/cam point"),
                row("cam_play", "/cam play [seconds]"),
                row("cam_orbit", "/cam orbit [radius] [secondsPerTurn] [height]"),
                row("cam_follow", "/cam follow [distance] [height]"),
                row("cam_stop", "/cam stop"),
                row("cam_save", "/cam save <name>"))));

    /** What to put in the chat box for a row: its usage up to the first value to give. */
    public static String fill(String usage) {
        int cut = usage.length();
        for (char c : new char[]{'<', '[', '"'}) if (usage.indexOf(c) >= 0) cut = Math.min(cut, usage.indexOf(c));
        int alt = usage.indexOf('|');
        if (alt >= 0 && alt < cut) cut = usage.lastIndexOf(' ', alt) + 1;
        return usage.substring(0, cut);
    }
}
