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
    /** The ultimates' cooldowns ({@link Ability#ultimate}): when each is ready, in real time (milliseconds since the epoch). */
    private final long[] realReadyAt = new long[Ability.values().length];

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
    /** How far the wearer has dropped in the dive they are in (since they last climbed or flew level): a mace's fall. */
    public double starDive;
    public boolean starBoomed, starThrust, starFloat, starWarned;
    public long starCrashReady;
    /** Guiding Light: the game time it lasts until (transient: a relog ends it), -1 when off; and its visual. */
    public long guideUntil = -1;
    public int guideVisual;

    /**
     * Glaciate (see Glaciate): what was in the slot the ice weapon or shield took, given back when it breaks; that slot
     * ({@code Inventory} index, -1 when none is out); and the form made last (made first next time). Saved, so nothing is
     * lost to a relog or a crash.
     */
    public ItemStack glaciateStash = ItemStack.EMPTY;
    public int glaciateSlot = -1, glaciateForm;

    /** Zero Hook's wave has a cooldown of its own beside the hook's: the game time it is ready (transient). */
    public long hookWaveReady;
    /**
     * Zero Hook has two throws, each with its own cooldown: the move's own (the first) and this, the game time the second is
     * ready (transient).
     */
    public long hookSpareReady;

    /**
     * The Permafrost Bow (see PermafrostBow): what was in the slot it took, given back when it is gone, and that slot (-1 when
     * none is out). Saved.
     */
    public ItemStack bowStash = ItemStack.EMPTY;
    public int bowSlot = -1;

    /** For testing: no cooldowns at all (crown moves, gems), and no escape lock ({@code /hypercrown cooldowns off}). Saved. */
    public boolean noCooldowns;

    /** Ticks until a move is ready. An ultimate's is counted in real time, as ticks of 50 ms. */
    public long remaining(Ability a, long now) {
        if (noCooldowns) return 0;
        if (a.ultimate()) return Math.max(0, (realReadyAt[a.ordinal()] - System.currentTimeMillis() + 49) / 50);
        return Math.max(0, readyAt[a.ordinal()] - now);
    }

    public void startCooldown(Ability a, long now, int ticks) {
        if (a.ultimate()) realReadyAt[a.ordinal()] = noCooldowns ? 0 : System.currentTimeMillis() + ticks * 50L;
        else readyAt[a.ordinal()] = noCooldowns ? now : now + ticks;
    }
    public long gemRemaining(String gem, long now) { return noCooldowns ? 0 : Math.max(0, gemCooldowns.getOrDefault(gem, 0L) - now); }
    public void startGemCooldown(String gem, long now, int ticks) { gemCooldowns.put(gem, noCooldowns ? now : now + ticks); }
    public void resetGemCooldowns() { gemCooldowns.clear(); }

    /** Every crown move and gem cooldown, over at once. */
    public void clearCooldowns() {
        java.util.Arrays.fill(readyAt, 0);
        java.util.Arrays.fill(realReadyAt, 0);
        gemCooldowns.clear();
        hookWaveReady = 0;
        hookSpareReady = 0;
    }

    /** Shortens (or lengthens) every crown and gem cooldown still running by {@code factor} (the Quickening omen). */
    public void scaleCooldowns(long now, double factor) {
        for (int i = 0; i < readyAt.length; i++)
            if (readyAt[i] > now) readyAt[i] = now + Math.round((readyAt[i] - now) * factor);
        long realNow = System.currentTimeMillis();
        for (int i = 0; i < realReadyAt.length; i++)
            if (realReadyAt[i] > realNow) realReadyAt[i] = realNow + Math.round((realReadyAt[i] - realNow) * factor);
        gemCooldowns.replaceAll((key, ready) -> ready > now ? now + Math.round((ready - now) * factor) : ready);
        if (hookWaveReady > now) hookWaveReady = now + Math.round((hookWaveReady - now) * factor);
        if (hookSpareReady > now) hookSpareReady = now + Math.round((hookSpareReady - now) * factor);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putLongArray("cooldowns", readyAt);
        t.putLongArray("realCooldowns", realReadyAt);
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
        t.putBoolean("noCooldowns", noCooldowns);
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
        if (!glaciateStash.isEmpty()) t.put("glaciateStash", glaciateStash.save(provider));
        t.putInt("glaciateSlot", glaciateSlot);
        t.putInt("glaciateForm", glaciateForm);
        if (!bowStash.isEmpty()) t.put("bowStash", bowStash.save(provider));
        t.putInt("bowSlot", bowSlot);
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
        long[] real = t.getLongArray("realCooldowns");
        java.util.Arrays.fill(realReadyAt, 0);
        System.arraycopy(real, 0, realReadyAt, 0, Math.min(real.length, realReadyAt.length));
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
        noCooldowns = t.getBoolean("noCooldowns");
        lastMomentumGainTick = t.getLong("lastMomentumGainTick");
        guardUntil = t.getLong("guardUntil");
        guardRemaining = Math.max(0, Math.min(6, t.getFloat("guardRemaining")));
        hyperbreakUntil = t.getLong("hyperbreakUntil");
        shadowstalkSaved = t.getBoolean("shadowstalk");
        shadowstalkEntry = t.contains("shadowstalkX")
                ? new net.minecraft.world.phys.Vec3(t.getDouble("shadowstalkX"), t.getDouble("shadowstalkY"), t.getDouble("shadowstalkZ")) : null;
        shadowstalkStart = -1;
        shadowstalkUntil = -1;
        glaciateStash = t.contains("glaciateStash", Tag.TAG_COMPOUND)
                ? ItemStack.parse(provider, t.getCompound("glaciateStash")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        glaciateSlot = t.contains("glaciateSlot") ? t.getInt("glaciateSlot") : -1;
        glaciateForm = t.getInt("glaciateForm");
        bowStash = t.contains("bowStash", Tag.TAG_COMPOUND)
                ? ItemStack.parse(provider, t.getCompound("bowStash")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        bowSlot = t.contains("bowSlot") ? t.getInt("bowSlot") : -1;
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
