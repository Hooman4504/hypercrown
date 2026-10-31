package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.item.weapon.ApocalypseBladeItem;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.item.weapon.EventHorizonItem;
import com.hooman.hypercrown.item.weapon.FrostmawItem;
import com.hooman.hypercrown.item.weapon.GaleDancerItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import com.hooman.hypercrown.item.weapon.StarcasterItem;
import com.hooman.hypercrown.item.weapon.TectonicBreakerItem;
import com.hooman.hypercrown.item.weapon.VoidReaperItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

/** One weapon for each catastrophe gem. Each is its own kind of weapon, forged from the thing it grew out of. */
public enum CrownWeaponKind {
    // Melee damage is 1 (base) + 4 (netherite) + bonus; attack speed is 4 + the value shown. Ranged weapons have neither.
    STARCASTER("starcaster", "Starcaster", WeaponType.ROD, CatastropheGem.CELESTIAL_SAPPHIRE, Items.FISHING_ROD, Items.NETHER_STAR, 0, 0),
    APOCALYPSE_BLADE("apocalypse_blade", "Apocalypse Blade", WeaponType.GREATSWORD, CatastropheGem.APOCALYPTIC_RUBY, Items.NETHERITE_SWORD, Items.WITHER_SKELETON_SKULL, 21.0f, -3.2f),
    VOID_REAPER("void_reaper", "Void Reaper", WeaponType.SCYTHE, CatastropheGem.VOID_EMERALD, Items.NETHERITE_HOE, Items.ENDER_EYE, 17.0f, -3.0f),
    DIAMONDBACK("diamondback", "Diamondback", WeaponType.RAILGUN, CatastropheGem.THUNDER_DIAMOND, Items.CROSSBOW, Items.LIGHTNING_ROD, 0, 0),
    FROSTMAW("frostmaw", "Frostmaw", WeaponType.TRIDENT, CatastropheGem.FROST_TOPAZ, Items.TRIDENT, Items.BLUE_ICE, 9.0f, -2.9f),
    HELIOSCOPE("helioscope", "Helioscope", WeaponType.LENS, CatastropheGem.SOLAR_OPAL, Items.SPYGLASS, Items.BLAZE_ROD, 0, 0),
    EVENT_HORIZON("event_horizon", "Event Horizon", WeaponType.LAUNCHER, CatastropheGem.SHADOW_AMETHYST, Items.CROSSBOW, Items.ECHO_SHARD, 0, 0),
    TECTONIC_BREAKER("tectonic_breaker", "Tectonic Breaker", WeaponType.HAMMER, CatastropheGem.TECTONIC_JADE, Items.MACE, Items.LODESTONE, 9.0f, -3.4f),
    GALE_DANCER("gale_dancer", "Gale Dancer", WeaponType.WAR_FAN, CatastropheGem.WIND_SAPPHIRE, Items.NETHERITE_SWORD, Items.BREEZE_ROD, 5.0f, -1.6f),
    LAST_HOUR("last_hour", "The Last Hour", WeaponType.HALBERD, CatastropheGem.TIME_QUARTZ, Items.NETHERITE_AXE, Items.TOTEM_OF_UNDYING, 15.0f, -3.0f);

    public enum WeaponType { ROD, GREATSWORD, SCYTHE, RAILGUN, TRIDENT, LENS, LAUNCHER, HAMMER, WAR_FAN, HALBERD }

    /** All forged weapons share these: one to a slot, fireproof, and as hard-wearing as anything in the game. */
    public static Item.Properties properties() {
        return new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant();
    }

    private final String id;
    private final String kindName;
    private final WeaponType weaponType;
    private final CatastropheGem gem;
    private final Item baseWeapon;
    private final Item catalyst;
    private final float bonusAttackDamage;
    private final float attackSpeed;

    CrownWeaponKind(String id, String kindName, WeaponType weaponType, CatastropheGem gem, Item baseWeapon, Item catalyst,
                    float bonusAttackDamage, float attackSpeed) {
        this.id = id;
        this.kindName = kindName;
        this.weaponType = weaponType;
        this.gem = gem;
        this.baseWeapon = baseWeapon;
        this.catalyst = catalyst;
        this.bonusAttackDamage = bonusAttackDamage;
        this.attackSpeed = attackSpeed;
    }

    public String id() { return id; }
    public String kindName() { return kindName; }
    public WeaponType weaponType() { return weaponType; }
    public CatastropheGem gem() { return gem; }
    public Item baseWeapon() { return baseWeapon; }
    public Item catalyst() { return catalyst; }
    public float bonusAttackDamage() { return bonusAttackDamage; }
    public float attackSpeed() { return attackSpeed; }

    /** Builds the weapon's item; called once, when items register. */
    public Item createItem() {
        return switch (this) {
            case STARCASTER -> new StarcasterItem(this);
            case APOCALYPSE_BLADE -> new ApocalypseBladeItem(this);
            case VOID_REAPER -> new VoidReaperItem(this);
            case DIAMONDBACK -> new DiamondbackItem(this);
            case FROSTMAW -> new FrostmawItem(this);
            case HELIOSCOPE -> new HelioscopeItem(this);
            case EVENT_HORIZON -> new EventHorizonItem(this);
            case TECTONIC_BREAKER -> new TectonicBreakerItem(this);
            case GALE_DANCER -> new GaleDancerItem(this);
            case LAST_HOUR -> new LastHourItem(this);
        };
    }

    public ItemStack gemStack() {
        return new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(gem).get());
    }

    public ItemStack outputStack() {
        return new ItemStack(ModRegistries.CROWN_FORGED_WEAPONS.get(this).get());
    }
}
