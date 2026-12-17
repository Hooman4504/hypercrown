package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Each forged weapon's questline: three steps, done in any order. A journey (reach a place, checked when you get there), a
 * gathering (items handed in at the Forging Altar, or for the Starcaster treasures fished up at night) and a deed (a
 * fight or a feat, checked when it happens). The wording of each step is in the language file, under
 * {@code quest.hypercrown.<weapon>.journey|gather|deed}. See {@link WeaponQuestEvents} for how each is checked.
 */
public final class WeaponQuest {
    private WeaponQuest() {}

    /** What one weapon's questline asks: the item to hand in (null: the Starcaster's fishing) and how many, and how many deeds. */
    public record Def(CrownWeaponKind kind, @Nullable Item gatherItem, int gatherCount, int deedCount) {}

    private static final Map<CrownWeaponKind, Def> DEFS = new EnumMap<>(CrownWeaponKind.class);

    private static void def(CrownWeaponKind kind, @Nullable Item item, int count, int deeds) {
        DEFS.put(kind, new Def(kind, item, count, deeds));
    }

    static {
        def(CrownWeaponKind.STARCASTER, null, 5, 5);
        def(CrownWeaponKind.APOCALYPSE_BLADE, Items.BLAZE_ROD, 32, 1);
        def(CrownWeaponKind.VOID_REAPER, Items.ENDER_PEARL, 16, 10);
        def(CrownWeaponKind.DIAMONDBACK, Items.DIAMOND, 64, 1);
        def(CrownWeaponKind.FROSTMAW, Items.BLUE_ICE, 32, 1);
        def(CrownWeaponKind.HELIOSCOPE, Items.AMETHYST_SHARD, 32, 20);
        def(CrownWeaponKind.EVENT_HORIZON, Items.ECHO_SHARD, 8, 1);
        def(CrownWeaponKind.TECTONIC_BREAKER, Items.COBBLED_DEEPSLATE, 256, 1);
        def(CrownWeaponKind.GALE_DANCER, Items.BREEZE_ROD, 16, 1);
        def(CrownWeaponKind.LAST_HOUR, Items.TOTEM_OF_UNDYING, 3, 1);
    }

    public static Def def(CrownWeaponKind kind) {
        return DEFS.get(kind);
    }

    /** The weapon a catastrophe gem forges. */
    public static @Nullable CrownWeaponKind weaponOf(CatastropheGem gem) {
        for (CrownWeaponKind kind : CrownWeaponKind.values()) if (kind.gem() == gem) return kind;
        return null;
    }

    public static @Nullable CrownWeaponKind byId(String id) {
        for (CrownWeaponKind kind : CrownWeaponKind.values()) if (kind.id().equals(id)) return kind;
        return null;
    }

    /** The three steps. */
    public enum Step {
        JOURNEY, GATHER, DEED;

        public String key(CrownWeaponKind kind) {
            return "quest.hypercrown." + kind.id() + "." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** One player's progress on one questline. */
    public static final class Progress {
        public final CrownWeaponKind kind;
        public boolean journey;
        public int gathered;
        public int deeds;
        /** The Last Hour's journey: when (overworld game time) the player was last in each dimension, by its id. */
        public final Map<String, Long> visits = new java.util.HashMap<>();

        public Progress(CrownWeaponKind kind) {
            this.kind = kind;
        }

        public Def def() { return WeaponQuest.def(kind); }
        public boolean gatherDone() { return gathered >= def().gatherCount(); }
        public boolean deedDone() { return deeds >= def().deedCount(); }
        public boolean done(Step step) {
            return switch (step) {
                case JOURNEY -> journey;
                case GATHER -> gatherDone();
                case DEED -> deedDone();
            };
        }
        public boolean complete() { return journey && gatherDone() && deedDone(); }
    }
}
