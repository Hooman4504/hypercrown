package com.hooman.hypercrown.data;

import com.hooman.hypercrown.ability.Ability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Per-player saved state (NeoForge data attachment, copied on death). */
public class CrownPlayerData implements INBTSerializable<CompoundTag> {
    private final long[] readyAt = new long[Ability.values().length];

    public ResourceKey<Level> anchorDim;
    public BlockPos anchorPos;
    public boolean killedDragon, killedWither, killedElder;
    public long usedMask;                                  // bit per ability used (for advancements)
    public int usedCatastropheGemMask;                      // bit per catastrophe gem activated
    public int discoveredCatastropheGemMask;                // bit per catastrophe gem found
    /** Whether this player has seen the Hypercrown's title sequence (played the first time they put one on). */
    public boolean crownIntroSeen;
    public final List<ItemStack> pendingReturn = new ArrayList<>(); // crowns kept through death
    /** The player's Gem Reliquary vault (see GemReliquaryBlock): the same in every reliquary, kept through death. */
    public final net.minecraft.world.SimpleContainer reliquary = new net.minecraft.world.SimpleContainer(com.hooman.hypercrown.block.GemReliquaryBlock.SIZE);
    public int momentum;
    public long lastCombatTick = -10_000;
    public long lastMomentumGainTick = -10_000;
    public long guardUntil;
    public float guardRemaining;
    public long hyperbreakUntil;
    public boolean awarenessContact;
    public final Map<String, Long> gemCooldowns = new HashMap<>();

    // Transient (not saved)
    public long lastHurtTick = -10_000;
    /** The last time this player hit, or was hit by, another player. Saved, so the escape lock outlasts a relog. */
    public long lastPvpTick = -10_000;
    /** Offhand gem state (see GemPowers): Thunder Diamond static, Solar Opal stored sunlight, Ruby overheat, Time Quartz anchor. */
    public int gemStatic, gemSunlight;
    public long gemOverheatUntil = -1, gemShadowStrikeUntil = -1, gemAnchorUntil = -1, gemLastDeathTick = -1, gemLastChill = -10_000;
    public long gemBulwarkUntil = -1, gemShadowLockoutUntil = -1;
    public boolean gemHudShown;
    public net.minecraft.world.phys.Vec3 gemAnchorPos;
    public net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> gemAnchorDim;
    /** When the owner was last told a returning gem is waiting for room, so it isn't repeated every second. */
    public long gemReturnNotice = -10_000;
    /** The Hypercrown's ward (see CrownWard): its points (-1 = full), when exposure ends and began, the last hit, and who has been attacking. */
    public double wardPoints = -1;
    public long wardExposedUntil, wardBrokeAt = -1, wardLastHit = -10_000;
    public final Map<java.util.UUID, Long> wardAttackers = new HashMap<>();
    public long beamChargeStart = -1;
    /** The gem (ordinal) this player has been asked to confirm setting in their worn crown, and until when the question stands. */
    public int crownSocketConfirm = -1;
    public long crownSocketConfirmUntil;
    /** Until when the crown's Corona burns around this player. */
    public long coronaUntil = -1;
    /** Shadowstalk (see Shadowstalk): when this stay in the shadows began (-1: not in them), when it must end, the last
     *  place it was allowed to be, and where it began. Only {@link #shadowstalkSaved} and the start point are saved, so
     *  that after a crash the player is brought out of any wall they were left in. */
    public long shadowstalkStart = -1, shadowstalkUntil = -1;
    public net.minecraft.world.phys.Vec3 shadowstalkLastGood, shadowstalkEntry;
    public boolean shadowstalkSaved;
    /** When this player was last told that someone in the shadows is near (so it isn't said every second). */
    public long watchedNoticeAt = -10_000;
    /** Shadow Summon (see ShadowSummon): what the shadows keep for this player, one of each kind (an item, a creature's
     *  saved data and a build's template), and the order they went in ({@code ShadowSummon.Kind} ordinals, oldest
     *  first: the last comes out first). Saved, and kept through death. */
    public ItemStack shadowItem = ItemStack.EMPTY;
    public CompoundTag shadowCreature, shadowBuild;
    public final List<Integer> shadowOrder = new ArrayList<>();
    /** A build's first corner while one is marked, its dimension, until when the mark stands and its outline (transient). */
    public BlockPos shadowCorner;
    public ResourceKey<Level> shadowCornerDim;
    public long shadowCornerUntil;
    public int shadowCornerFx;
    /** Shooting Star: the game time it lasts until (saved, so a relog keeps it), -1 when not flying. */
    public long starUntil = -1;
    // Shooting Star, transient: its visual, a launch waiting to turn into flight, how fast the wearer moved last tick (from
    // where the client put them), whether the sound barrier is broken, whether the throttle is held, a landing to float to.
    public int starVisual, starLaunch;
    public net.minecraft.world.phys.Vec3 starLast, starLast2, starStep;
    public double starSpeed, starSpeedAvg;
    public boolean starBoomed, starThrust, starFloat, starWarned;
    public long starCrashReady;

    public long remaining(Ability a, long now) { return Math.max(0, readyAt[a.ordinal()] - now); }
    public void startCooldown(Ability a, long now, int ticks) { readyAt[a.ordinal()] = now + ticks; }
    public long gemRemaining(String gem, long now) { return Math.max(0, gemCooldowns.getOrDefault(gem, 0L) - now); }
    public void startGemCooldown(String gem, long now, int ticks) { gemCooldowns.put(gem, now + ticks); }
    public void resetGemCooldowns() { gemCooldowns.clear(); }

    /** Shortens (or lengthens) every crown and gem cooldown still running by {@code factor} (the Quickening omen). */
    public void scaleCooldowns(long now, double factor) {
        for (int i = 0; i < readyAt.length; i++)
            if (readyAt[i] > now) readyAt[i] = now + Math.round((readyAt[i] - now) * factor);
        gemCooldowns.replaceAll((key, ready) -> ready > now ? now + Math.round((ready - now) * factor) : ready);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putLongArray("cooldowns", readyAt);
        if (anchorPos != null && anchorDim != null) {
            t.putString("anchorDim", anchorDim.location().toString());
            t.putLong("anchorPos", anchorPos.asLong());
        }
        t.putBoolean("killedDragon", killedDragon);
        t.putBoolean("killedWither", killedWither);
        t.putBoolean("killedElder", killedElder);
        t.putLong("usedMask", usedMask);
        t.putInt("usedCatastropheGemMask", usedCatastropheGemMask);
        t.putInt("discoveredCatastropheGemMask", discoveredCatastropheGemMask);
        t.putBoolean("crownIntroSeen", crownIntroSeen);
        t.putInt("momentum", momentum);
        t.putLong("lastCombatTick", lastCombatTick);
        t.putLong("lastPvpTick", lastPvpTick);
        t.putLong("starUntil", starUntil);
        t.putLong("lastMomentumGainTick", lastMomentumGainTick);
        t.putLong("guardUntil", guardUntil);
        t.putFloat("guardRemaining", guardRemaining);
        t.putLong("hyperbreakUntil", hyperbreakUntil);
        if (shadowstalkSaved) {
            t.putBoolean("shadowstalk", true);
            if (shadowstalkEntry != null) {
                t.putDouble("shadowstalkX", shadowstalkEntry.x);
                t.putDouble("shadowstalkY", shadowstalkEntry.y);
                t.putDouble("shadowstalkZ", shadowstalkEntry.z);
            }
        }
        if (!shadowItem.isEmpty()) t.put("shadowItem", shadowItem.save(provider));
        if (shadowCreature != null) t.put("shadowCreature", shadowCreature);
        if (shadowBuild != null) t.put("shadowBuild", shadowBuild);
        if (!shadowOrder.isEmpty()) t.putIntArray("shadowOrder", shadowOrder);
        CompoundTag gemCooldownTag = new CompoundTag();
        gemCooldowns.forEach(gemCooldownTag::putLong);
        t.put("gemCooldowns", gemCooldownTag);
        ListTag list = new ListTag();
        for (ItemStack s : pendingReturn) if (!s.isEmpty()) list.add(s.save(provider));
        t.put("pendingReturn", list);
        ListTag vault = new ListTag();
        for (int i = 0; i < reliquary.getContainerSize(); i++) {
            ItemStack stack = reliquary.getItem(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = (CompoundTag) stack.save(provider);
            entry.putByte("Slot", (byte) i);
            vault.add(entry);
        }
        t.put("reliquary", vault);
        return t;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag t) {
        long[] cd = t.getLongArray("cooldowns");
        System.arraycopy(cd, 0, readyAt, 0, Math.min(cd.length, readyAt.length));
        if (t.contains("anchorPos")) {
            anchorDim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("anchorDim")));
            anchorPos = BlockPos.of(t.getLong("anchorPos"));
        }
        killedDragon = t.getBoolean("killedDragon");
        killedWither = t.getBoolean("killedWither");
        killedElder = t.getBoolean("killedElder");
        usedMask = t.contains("usedMask", Tag.TAG_LONG) ? t.getLong("usedMask") : t.getInt("usedMask") & 0xFFFFFFFFL; // once an int
        usedCatastropheGemMask = t.getInt("usedCatastropheGemMask");
        discoveredCatastropheGemMask = t.getInt("discoveredCatastropheGemMask");
        crownIntroSeen = t.getBoolean("crownIntroSeen");
        momentum = Math.max(0, Math.min(3, t.getInt("momentum")));
        lastCombatTick = t.getLong("lastCombatTick");
        lastPvpTick = t.contains("lastPvpTick") ? t.getLong("lastPvpTick") : -10_000;
        starUntil = t.contains("starUntil") ? t.getLong("starUntil") : -1;
        lastMomentumGainTick = t.getLong("lastMomentumGainTick");
        guardUntil = t.getLong("guardUntil");
        guardRemaining = Math.max(0, Math.min(6, t.getFloat("guardRemaining")));
        hyperbreakUntil = t.getLong("hyperbreakUntil");
        shadowstalkSaved = t.getBoolean("shadowstalk");
        shadowstalkEntry = t.contains("shadowstalkX")
                ? new net.minecraft.world.phys.Vec3(t.getDouble("shadowstalkX"), t.getDouble("shadowstalkY"), t.getDouble("shadowstalkZ")) : null;
        shadowstalkStart = -1;
        shadowstalkUntil = -1;
        shadowItem = t.contains("shadowItem", Tag.TAG_COMPOUND)
                ? ItemStack.parse(provider, t.getCompound("shadowItem")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        shadowCreature = t.contains("shadowCreature", Tag.TAG_COMPOUND) ? t.getCompound("shadowCreature") : null;
        shadowBuild = t.contains("shadowBuild", Tag.TAG_COMPOUND) ? t.getCompound("shadowBuild") : null;
        shadowOrder.clear();
        for (int kind : t.getIntArray("shadowOrder")) if (!shadowOrder.contains(kind)) shadowOrder.add(kind);
        shadowCorner = null;
        shadowCornerDim = null;
        gemCooldowns.clear();
        CompoundTag gemCooldownTag = t.getCompound("gemCooldowns");
        for (String key : gemCooldownTag.getAllKeys()) gemCooldowns.put(key, gemCooldownTag.getLong(key));
        awarenessContact = false;
        pendingReturn.clear();
        ListTag list = t.getList("pendingReturn", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) ItemStack.parse(provider, list.getCompound(i)).ifPresent(pendingReturn::add);
        reliquary.clearContent();
        ListTag vault = t.getList("reliquary", Tag.TAG_COMPOUND);
        for (int i = 0; i < vault.size(); i++) {
            CompoundTag entry = vault.getCompound(i);
            int slot = entry.getByte("Slot") & 0xFF;
            if (slot < reliquary.getContainerSize()) ItemStack.parse(provider, entry).ifPresent(stack -> reliquary.setItem(slot, stack));
        }
    }
}
