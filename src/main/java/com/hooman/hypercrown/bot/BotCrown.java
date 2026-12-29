package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.GlaciateItem;
import com.hooman.hypercrown.item.PermafrostBowItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * When a sparring bot uses its crown's moves. It presses and lets go of the move keys as a person does
 * ({@link ActiveAbilities#handle}), so every move works, costs and cools down exactly as theirs; this only picks the
 * moment, the aim and how long a key is held. Each move has a situation it is for (Liftoff on someone standing still,
 * Zero Hook to pull them in, Backblast with them behind it); moves it can't play sensibly (Shadowstalk, Shadow Summon,
 * Pocket Dimension, Hyperwarp, Shooting Star) it leaves alone, and it keeps an ultimate (Whiteout, True Orbital, ATOMIC) until
 * either side is down to 60% of its health. With several gems set, it switches to one with a move
 * ready when its own are all cooling down.
 */
final class BotCrown {
    private BotCrown() {}

    /** Thinks about its crown (about twice a second); returns whether it started something. */
    static boolean think(BotBrain brain, LivingEntity target, double dist) {
        SparringBot bot = brain.bot;
        ItemStack crown = CrownHelper.wornCrown(bot);
        if (!crown.is(ModRegistries.HYPERCROWN.get()) || !CrownHelper.isCrownActive(bot)) return false;
        CrownGems.Socketed active = CrownGems.active(crown);
        if (active == null) return false;
        long now = CrownHelper.serverTime(bot);
        if (!brain.roll(brain.skill().moves)) return false;

        List<Ability> ready = ready(bot, active.gem(), now);
        // An ultimate is kept for when the fight has gone on: until either side is down to 60% of its health.
        boolean late = bot.getHealth() < bot.getMaxHealth() * 0.6 || target.getHealth() < target.getMaxHealth() * 0.6;
        if (!late) ready.removeIf(Ability::ultimate);
        if (ready.isEmpty()) {
            // Another gem with a move ready.
            for (CrownGems.Socketed other : CrownGems.of(crown)) {
                if (other.gem() == active.gem() || ready(bot, other.gem(), now).isEmpty()) continue;
                CrownGems.select(crown, other.gem());
                return true;
            }
            return false;
        }
        java.util.Collections.shuffle(ready, new java.util.Random(brain.rng.nextLong()));
        for (Ability ability : ready) if (play(brain, ability, target, dist)) return true;
        return false;
    }

    /**
     * Catches its Star Wheel coming back and throws it again at the target, by skill: each throw comes back twice as fast,
     * so a slow bot misses sooner. Whether it will catch this one is settled when it first comes in reach; it presses its
     * reaction time later. Every tick.
     */
    static void catchStar(BotBrain brain, LivingEntity target) {
        fireOverdrive(brain, target);
        var star = com.hooman.hypercrown.ability.StarWheel.star(brain.bot);
        if (star == null || !star.windowReady()) {
            brain.starWait = -1;
            return;
        }
        int home = star.ticksHome(brain.bot);
        if (home < 0) return; // not yet headed home (still out, or bouncing off something)
        if (brain.starWait < 0) {
            // How many ticks before it is back it presses: inside the window if it judges it well (worse, the slower it
            // reacts and the faster the throw), too soon if not.
            double chance = net.minecraft.util.Mth.clamp(1 - brain.skill().reaction * star.speedFactor() / 12.0, 0, 1);
            int window = star.windowLength();
            brain.starWait = brain.roll(chance) ? 2 + brain.rng.nextInt(Math.max(1, window - 3)) : window + 2 + brain.rng.nextInt(6);
        }
        if (home > brain.starWait) return;
        brain.starWait = -1;
        brain.snapAt(target.position().add(0, target.getBbHeight() * 0.6, 0));
        press(brain.bot, Ability.STAR_WHEEL);
    }

    /** Puts what is left of its Overdrive into the shot, near its end, with the target in plain sight. */
    private static void fireOverdrive(BotBrain brain, LivingEntity target) {
        int left = com.hooman.hypercrown.ability.Overdrive.left(brain.bot);
        if (left <= 0 || left > 60 || !brain.sees(target)) return;
        brain.snapAt(target.position().add(0, target.getBbHeight() * 0.6, 0));
        press(brain.bot, Ability.OVERDRIVE);
    }

    private static List<Ability> ready(SparringBot bot, CatastropheGem gem, long now) {
        List<Ability> list = new ArrayList<>();
        var data = CrownHelper.data(bot);
        for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
            Ability ability = CrownMoves.move(gem, slot);
            if (ability == null || !ability.active || data.remaining(ability, now) > 0 || CrownHelper.locked(bot, ability)) continue;
            list.add(ability);
        }
        return list;
    }

    private static void press(SparringBot bot, Ability ability) {
        ActiveAbilities.handle(bot, ability, false, false);
    }

    private static void release(SparringBot bot, Ability ability) {
        ActiveAbilities.handle(bot, ability, false, true);
    }

    /** A tap: aim at the target, press, let go. */
    private static boolean tap(BotBrain brain, Ability ability, Vec3 at) {
        brain.snapAt(at);
        press(brain.bot, ability);
        release(brain.bot, ability);
        return true;
    }

    private static boolean play(BotBrain brain, Ability ability, LivingEntity target, double dist) {
        SparringBot bot = brain.bot;
        boolean sees = brain.sees(target);
        Vec3 body = target.position().add(0, target.getBbHeight() * 0.6, 0);
        boolean still = target.position().subtract(target.xOld, target.yOld, target.zOld).horizontalDistance() < 0.12;
        return switch (ability) {
            // The Apocalyptic Ruby. Backblast with the target behind (the jet hits them and throws it clear), or to close in.
            case BACKBLAST -> {
                if (dist < 5) yield brain.start(new BotBrain.Hold(() -> press(bot, ability), () -> release(bot, ability), 20, true, false));
                if (dist > 12 && dist < 35 && sees) yield brain.start(new BotBrain.Hold(() -> press(bot, ability), () -> release(bot, ability), 20, false, false));
                yield false;
            }
            case THIRD_LAW -> dist > 2 && dist < 7 && sees && BotBrain.facing(bot, target, 30) && tap(brain, ability, body);
            case LIFTOFF -> dist > 5 && dist < 40 && sees && (still || brain.roll(0.3)) && tap(brain, ability, target.position());
            case ATOMIC -> dist < 14 && tap(brain, ability, body);
            // The Frost Topaz.
            case PERMAFROST -> {
                if (dist < 9 || !sees || brain.hotbar(s -> s.getItem() instanceof PermafrostBowItem) >= 0) yield false;
                press(bot, ability);
                yield false; // the bow is made; shooting it is an ordinary ranged play
            }
            case ZERO_HOOK -> {
                if (dist < 6 || dist > 28 || !sees) yield false;
                brain.snapAt(body);
                yield brain.start(new BotBrain.Hold(() -> press(bot, ability), () -> release(bot, ability), 3, false, true));
            }
            case GLACIATE -> {
                if (dist > 14 || brain.hotbar(s -> s.getItem() instanceof GlaciateItem) >= 0) yield false;
                brain.selectWeapon(target);
                press(bot, ability);
                yield true;
            }
            case WHITEOUT -> dist < 16 && tap(brain, ability, body);
            // The Celestial Sapphire: Star Wheel at someone in throwing range (caught and thrown again in catchStar).
            // (Not while its star is out: the key then opens the catch window, which catchStar times.)
            case STAR_WHEEL -> com.hooman.hypercrown.ability.StarWheel.star(bot) == null && dist > 3 && dist < 18 && sees && tap(brain, ability, body);
            // The Thunder Diamond: Lightning Rush through them (again at once, while it has dashes left and they are near).
            case LIGHTNING_RUSH -> dist > 2.5 && dist < 11 && sees && tap(brain, ability, body);
            case SPEEDBLITZ -> dist < 5 && sees && tap(brain, ability, body);
            case OVERDRIVE -> !com.hooman.hypercrown.ability.Overdrive.active(bot) && dist < 14 && tap(brain, ability, body);
            case ENERGY_BEAM -> dist > 4 && dist < 40 && sees
                    && brain.start(new BotBrain.Hold(() -> press(bot, ability), () -> release(bot, ability), 20 + brain.rng.nextInt(21), false, true));
            case GUIDING_LIGHT -> dist < 12 && tap(brain, ability, body);
            case TRUE_ORBITAL -> {
                if ((brain.skill() != BotSkill.HARD && brain.skill() != BotSkill.PRO) || dist < 10 || bot.level().dimension() != Level.OVERWORLD) yield false;
                press(bot, ability); // checks it can be used now (and would open the map)
                ActiveAbilities.target(bot, ability, target.getBlockX(), target.getBlockZ(), null);
                yield true;
            }
            // The Void Emerald.
            case BLINK -> dist > 8 && dist < 22 && sees && tap(brain, ability, body);
            case BLACK_HOLE -> dist > 3 && dist < 11 && sees
                    && brain.start(new BotBrain.Hold(() -> press(bot, ability), () -> release(bot, ability), 40 + brain.rng.nextInt(30), false, true));
            // The Shadow Amethyst.
            case PHASE_DASH -> dist > 5 && dist < 13 && sees && tap(brain, ability, body);
            case REAP -> dist < 16 && sees && tap(brain, ability, body);
            // Left alone: they need a person's judgement or a map.
            case SHADOWSTALK, SHADOW_SUMMON, POCKET_DIMENSION, HYPERWARP, SHOOTING_STAR -> false;
            // Anything else (the other gems' first moves): at the target, when close enough to matter.
            default -> dist < 12 && sees && tap(brain, ability, body);
        };
    }
}
