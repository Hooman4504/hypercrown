package com.hooman.hypercrown.bot;

import java.util.Locale;

/**
 * How well a sparring bot plays. Every number is a knob on something a real player does: how late they see you move,
 * how fast and how true they turn, how charged a swing they wait for, how often they jump for a crit or reset their
 * sprint, how readily they raise a shield, clutch a fall, reach for a crown move.
 *
 * @param reaction     ticks between something happening and the bot acting on it (it sees where you were, that long ago)
 * @param turn         most degrees it turns its view in a tick
 * @param aimNoise     degrees its aim wanders either way
 * @param charge       the attack charge (0 to 1) it waits for before swinging
 * @param crits        the chance it jumps for a critical hit when it could
 * @param sprintReset  the chance it resets its sprint after a hit (so the next one knocks back too)
 * @param block        the chance it raises its shield when a hit is coming
 * @param items        the chance it gets an item play right (a water clutch, a pearl, a golden apple in time)
 * @param moves        the chance, each time it thinks about one, that it uses a crown move it could
 * @param strafe       how much it circles instead of walking straight in
 */
public enum BotSkill {
    EASY(9, 10, 6, 0.65, 0.1, 0.15, 0.1, 0.35, 0.25, 0.35),
    NORMAL(6, 18, 3.5, 0.85, 0.4, 0.5, 0.3, 0.65, 0.5, 0.65),
    HARD(3, 30, 2, 0.93, 0.7, 0.8, 0.5, 0.88, 0.75, 0.85),
    PRO(1, 50, 0.8, 0.98, 0.9, 1.0, 0.6, 1.0, 0.95, 1.0);

    public final int reaction;
    public final float turn, aimNoise;
    public final double charge, crits, sprintReset, block, items, moves, strafe;

    BotSkill(int reaction, float turn, double aimNoise, double charge, double crits, double sprintReset, double block,
             double items, double moves, double strafe) {
        this.reaction = reaction;
        this.turn = turn;
        this.aimNoise = (float) aimNoise;
        this.charge = charge;
        this.crits = crits;
        this.sprintReset = sprintReset;
        this.block = block;
        this.items = items;
        this.moves = moves;
        this.strafe = strafe;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static BotSkill byId(String id) {
        for (BotSkill skill : values()) if (skill.id().equals(id)) return skill;
        return null;
    }
}
