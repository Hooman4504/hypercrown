package com.hooman.hypercrown.block;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.event.CrownWeaponEvents;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.forge.ForgedWeaponRegistry;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.quest.QuestBook;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import com.hooman.hypercrown.mixin.ItemEntityAccessor;
import com.hooman.hypercrown.quest.ForgingQuests;
import com.hooman.hypercrown.quest.WeaponQuest;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponAchievements;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The world's Forging Altar: it draws gems dropped near it to its heart ({@link #offer}), watches its platform for other
 * dropped items (see {@link ForgingQuests#dropped}), and runs the ritual. The ritual takes a minute in four parts, to a
 * charging hum that rises throughout: the offerings rise over the altar ({@link #RISE}); the ten pillars light one by
 * one, each with its gem's ghost and a beam of its colour to them ({@link #LIGHT}); they spin together into a ball of
 * light ({@link #MERGE}); lightning strikes, the hammer is heard, a shockwave rolls out, and the weapon hangs in the air
 * and comes down to the forger ({@link #STRIKE}). The forger must stay within {@link #REACH} blocks throughout (room to
 * fight off anyone trying to stop it; past {@link #WARN} they are told to come back); dying, leaving or
 * logging off fails it and gives everything back. Not a container, so hoppers and storage mods can't reach its items.
 */
public class ForgingAltarBlockEntity extends BlockEntity {
    public static final int RITUAL_TICKS = 60 * 20;
    public static final int RISE = 200, LIGHT = 800, MERGE = 1100, STRIKE = RITUAL_TICKS;
    private static final int LIGHT_EVERY = (LIGHT - RISE) / 10;
    /** How far from the altar the forger may go during the ritual. */
    public static final double REACH = 24;
    /** Past this, the forger is warned to come back. */
    public static final double WARN = 16;
    private static final double NEAR = 64;
    public static final String FORGE_BOLT = "hypercrown_forge_bolt";
    /** The charging hum's length, in ticks at normal pitch. */
    private static final int HUM_TICKS = 90;

    private @Nullable UUID forger;
    private String forgerName = "";
    private @Nullable CrownWeaponKind kind;
    /** Another mod's rite under way instead of a weapon's forging. */
    private com.hooman.hypercrown.quest.@Nullable AltarRite rite;
    private final List<ItemStack> offered = new ArrayList<>();
    private int ticks;
    /** When the ritual began (level game time), for the client's animation. */
    private long start;
    private @Nullable ServerBossEvent bar;
    /** When the charging hum is next played. */
    private int nextHum;

    /** How long a gem spins at the altar's heart before it is taken up, and how long it waits there for the rest of a forging. */
    public static final int SPIN_TICKS = 80, GEM_WAIT_TICKS = 200;
    private enum Phase { FLY, SPIN, WAIT, RETURN }
    /** A gem dropped near the altar, by item entity: who dropped it, when, and where it is in its journey. */
    private static final class Offering {
        final UUID owner;
        final long dropped;
        Phase phase = Phase.FLY;
        int ticks;

        Offering(UUID owner, long dropped) {
            this.owner = owner;
            this.dropped = dropped;
        }
    }
    private final Map<UUID, Offering> offerings = new LinkedHashMap<>();

    public ForgingAltarBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.FORGING_ALTAR_ENTITY.get(), pos, state);
    }

    public boolean busy() { return forger != null; }
    public String forgerName() { return forgerName; }
    public @Nullable UUID forger() { return forger; }
    public @Nullable CrownWeaponKind kind() { return kind; }
    public com.hooman.hypercrown.quest.@Nullable AltarRite rite() { return rite; }

    /** What the ritual under way makes, as the altar shows it (empty: none). */
    public ItemStack output() {
        return kind != null ? kind.outputStack() : rite != null ? rite.preview() : ItemStack.EMPTY;
    }

    /** What the ritual under way makes, by name. */
    private String making() {
        return kind != null ? kind.kindName() : rite != null ? rite.name().getString() : "?";
    }
    public List<ItemStack> offered() { return offered; }
    public int ticks() { return ticks; }
    public long start() { return start; }

    /** The point over the altar where the offerings gather. */
    public Vec3 focus() {
        return Vec3.atCenterOf(worldPosition).add(0, 2.0, 0);
    }

    /** Where a dropped gem hangs and spins: just over the altar, in reach of a player on its step. */
    public Vec3 heart() {
        return Vec3.atCenterOf(worldPosition).add(0, 0.95, 0);
    }

    private boolean isWorldAltar(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD && worldPosition.equals(WeaponQuestData.get(level.getServer()).altar());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ForgingAltarBlockEntity altar) {
        if (!(level instanceof ServerLevel server) || !altar.isWorldAltar(server)) return;
        if (level.getGameTime() % 5 == 0) altar.scan(server);
        altar.tickOfferings(server, id -> server.getServer().getPlayerList().getPlayer(id));
        if (altar.busy()) altar.tick(server);
        else {
            altar.dropBar();
            if (level.getGameTime() % 100 == 0) altar.douse(server);
        }
    }

    /** The items players dropped on the platform (not gems on their way to the altar). */
    private List<ItemEntity> onPlatform() {
        int floor = AltarStructure.floorOf(worldPosition);
        AABB box = new AABB(worldPosition.getX() - 6, floor, worldPosition.getZ() - 6, worldPosition.getX() + 7, floor + AltarStructure.ZONE_HEIGHT + 2, worldPosition.getZ() + 7);
        return level.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && !offerings.containsKey(e.getUUID())
                && ((ItemEntityAccessor) e).hypercrown$thrower() != null && AltarStructure.inZone(worldPosition, e.blockPosition()));
    }

    /** What this player dropped on the platform. */
    public List<ItemEntity> droppedBy(UUID player) {
        List<ItemEntity> mine = new ArrayList<>();
        for (ItemEntity item : onPlatform()) if (player.equals(((ItemEntityAccessor) item).hypercrown$thrower())) mine.add(item);
        return mine;
    }

    /**
     * Hands the items dropped on the platform to the questlines, by who dropped them (only players' drops count). A gem
     * lying there that isn't on its way to the altar (one from before a restart, say) sets off.
     */
    public void scan(ServerLevel level) {
        Map<UUID, List<ItemEntity>> byThrower = new HashMap<>();
        for (ItemEntity item : onPlatform()) {
            UUID thrower = ((ItemEntityAccessor) item).hypercrown$thrower();
            if (item.getItem().getItem() instanceof CatastropheGemItem && ForgingQuests.enabled()) offer(thrower, item);
            else byThrower.computeIfAbsent(thrower, k -> new ArrayList<>()).add(item);
        }
        byThrower.forEach((id, items) -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) ForgingQuests.dropped(player, this, items);
        });
    }

    // ------------------------------------------------------------------ gems dropped near the altar

    /**
     * A gem was dropped near the altar: it floats to the altar's heart, where only its owner can take it back, spins
     * faster and faster for {@link #SPIN_TICKS}, and is then taken up (see {@link ForgingQuests#gemArrived}).
     */
    public void offer(UUID owner, ItemEntity item) {
        item.addTag(ForgingQuests.OFFERING);
        item.setNoGravity(true);
        item.setTarget(owner);
        offerings.put(item.getUUID(), new Offering(owner, level == null ? 0 : level.getGameTime()));
    }

    /** This player's gem waiting at the altar's heart for the rest of a forging, if there is one. */
    public @Nullable ItemEntity waitingGem(UUID owner) {
        for (var e : offerings.entrySet())
            if (e.getValue().owner.equals(owner) && e.getValue().phase == Phase.WAIT && level instanceof ServerLevel server
                    && server.getEntity(e.getKey()) instanceof ItemEntity item && item.isAlive()) return item;
        return null;
    }

    /** Whether a gem of this player's is on its way to the altar's heart, or spinning there. */
    public boolean gemComing(UUID owner) {
        for (Offering o : offerings.values()) if (o.owner.equals(owner) && (o.phase == Phase.FLY || o.phase == Phase.SPIN)) return true;
        return false;
    }

    /** The gem was used (taken into the ritual). */
    public void taken(ItemEntity item) {
        offerings.remove(item.getUUID());
        if (item.getItem().isEmpty()) item.discard();
    }

    /** One tick of every gem's journey, with its owner as they are now ({@code players}: null if not on the server). */
    public void tickOfferings(ServerLevel level, java.util.function.Function<UUID, ServerPlayer> players) {
        if (offerings.isEmpty()) return;
        for (var entry : new ArrayList<>(offerings.entrySet())) {
            UUID id = entry.getKey();
            Offering o = entry.getValue();
            ServerPlayer owner = players.apply(o.owner);
            ItemEntity item = level.getEntity(id) instanceof ItemEntity e && e.isAlive() ? e : null;
            if (item == null) {
                offerings.remove(id);
                if (owner != null && o.phase != Phase.RETURN)
                    ForgingQuests.tell(owner, "message.hypercrown.altar.gem_taken_back", ChatFormatting.GRAY);
                continue;
            }
            if (owner == null) {
                offerings.remove(id);
                sendHome(level, o.owner, item);
                continue;
            }
            o.ticks++;
            switch (o.phase) {
                case FLY -> fly(level, item, o, owner);
                case SPIN -> spin(level, item, o, owner);
                case WAIT -> {
                    hold(item);
                    if (o.ticks % 6 == 0) sparkle(level, item, 0.6, 2);
                    if (ForgingQuests.tryForge(owner, this, item)) offerings.remove(id);
                    else if (o.ticks >= GEM_WAIT_TICKS) {
                        CrownWeaponKind waiting = ForgingQuests.quest(owner) == null ? null : ForgingQuests.quest(owner).kind;
                        if (waiting != null) {
                            List<ItemEntity> mine = droppedBy(owner.getUUID());
                            List<Component> missing = new ArrayList<>();
                            if (mine.stream().noneMatch(e -> e.getItem().is(waiting.baseWeapon()))) missing.add(new ItemStack(waiting.baseWeapon()).getHoverName());
                            if (mine.stream().noneMatch(e -> e.getItem().is(waiting.catalyst()))) missing.add(new ItemStack(waiting.catalyst()).getHoverName());
                            ForgingQuests.tell(owner, "message.hypercrown.altar.missing", ChatFormatting.RED, ForgingQuests.list(missing));
                        }
                        goBack(item, o);
                    }
                }
                case RETURN -> fly(level, item, o, owner);
            }
        }
    }

    private void fly(ServerLevel level, ItemEntity item, Offering o, ServerPlayer owner) {
        if (o.phase == Phase.RETURN) {
            Vec3 to = owner.getEyePosition().add(0, -0.5, 0);
            if (owner.level() != level || owner.distanceToSqr(item) > 48 * 48 || item.position().distanceTo(to) < 0.9 || o.ticks > 100) {
                offerings.remove(item.getUUID());
                ItemStack stack = item.getItem().copy();
                item.discard();
                ForgingQuests.give(owner, stack);
                return;
            }
            steer(item, to, 0.3);
            if (o.ticks % 2 == 0) sparkle(level, item, 0.1, 1);
            return;
        }
        if (busy()) {
            ForgingQuests.tell(owner, "message.hypercrown.altar.busy", ChatFormatting.RED, forgerName);
            goBack(item, o);
            return;
        }
        Vec3 heart = heart();
        Vec3 at = item.position();
        if (at.distanceTo(heart) < 0.12 || o.ticks > 160) {
            o.phase = Phase.SPIN;
            o.ticks = 0;
            hold(item);
            level.playSound(null, worldPosition, ModRegistries.ALTAR_CHARGE.get(), SoundSource.BLOCKS, 1.2f, 1.25f);
            return;
        }
        // Up above the pillars first, then in over the platform.
        Vec3 to = at.y < heart.y - 0.25 ? new Vec3(at.x + (heart.x - at.x) * 0.2, heart.y, at.z + (heart.z - at.z) * 0.2) : heart;
        steer(item, to, 0.22);
        if (o.ticks % 2 == 0) sparkle(level, item, 0.1, 1);
        if (o.ticks == 1) level.playSound(null, item.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.4f);
    }

    private void spin(ServerLevel level, ItemEntity item, Offering o, ServerPlayer owner) {
        hold(item);
        float k = o.ticks / (float) SPIN_TICKS;
        Vec3 c = item.position().add(0, 0.25, 0);
        DustParticleOptions dust = dust(gemIndex(item.getItem()), 1.2f);
        double r = 1.6 * (1 - k) + 0.25;
        double angle = o.ticks * (0.15 + k * 0.9);
        for (int i = 0; i < 3; i++) {
            double a = angle + i * Math.PI * 2 / 3;
            level.sendParticles(dust, c.x + Math.cos(a) * r, c.y + Math.sin(o.ticks * 0.2 + i) * 0.3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
        if (o.ticks % 3 == 0) level.sendParticles(ParticleTypes.ENCHANT, c.x, c.y + 0.6, c.z, 4, 0.6, 0.4, 0.6, 0.5);
        int every = Math.max(2, 12 - (int) (k * 10));
        if (o.ticks % every == 0) level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 0.6f + k * 1.3f);
        if (o.ticks < SPIN_TICKS) return;
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, 0.1, 0.1, 0.1, 0.15);
        level.sendParticles(dust(gemIndex(item.getItem()), 2f), c.x, c.y, c.z, 30, 0.6, 0.6, 0.6, 0);
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.2f, 1.3f);
        switch (ForgingQuests.gemArrived(owner, this, item, o.dropped)) {
            case TAKEN -> offerings.remove(item.getUUID());
            case WAIT -> {
                o.phase = Phase.WAIT;
                o.ticks = 0;
            }
            case RETURN -> goBack(item, o);
        }
    }

    private void goBack(ItemEntity item, Offering o) {
        o.phase = Phase.RETURN;
        o.ticks = 0;
        item.setPickUpDelay(0);
    }

    /** The gem goes home after all (its owner left the server): a bound gem to wherever it waits for them. */
    private static void sendHome(ServerLevel level, UUID owner, ItemEntity item) {
        ItemStack stack = item.getItem().copy();
        item.discard();
        if (GemBinding.follows(stack)) GemBinding.sendHome(level.getServer(), stack);
        else WeaponQuestData.get(level.getServer()).owe(owner, stack);
    }

    private static void steer(ItemEntity item, Vec3 to, double speed) {
        Vec3 d = to.subtract(item.position());
        double length = d.length();
        item.setDeltaMovement(length < 1e-4 ? Vec3.ZERO : d.scale(Math.min(speed, length) / length));
        item.hurtMarked = true;
    }

    private void hold(ItemEntity item) {
        Vec3 heart = heart();
        if (item.position().distanceToSqr(heart) > 1e-4) item.setPos(heart);
        if (item.getDeltaMovement().lengthSqr() > 0) {
            item.setDeltaMovement(Vec3.ZERO);
            item.hurtMarked = true;
        }
    }

    private static void sparkle(ServerLevel level, ItemEntity item, double spread, int count) {
        level.sendParticles(dust(gemIndex(item.getItem()), 0.9f), item.getX(), item.getY() + 0.25, item.getZ(), count, spread, spread, spread, 0);
    }

    private static int gemIndex(ItemStack stack) {
        return stack.getItem() instanceof CatastropheGemItem gem ? gem.gem().ordinal() : 6;
    }

    /** A new questline's book appears over the altar, for its owner alone to take. */
    public void spawnBook(ServerPlayer owner, ItemStack book) {
        Vec3 at = heart().add(0, 0.6, 0);
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, book, 0, 0.12, 0);
        item.setTarget(owner.getUUID());
        item.setPickUpDelay(10);
        level.addFreshEntity(item);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 40, 0.4, 0.4, 0.4, 1);
            server.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.05);
        }
        level.playSound(null, worldPosition, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.2f, 0.9f);
        level.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.2f, 0.8f);
    }

    /** Starts the ritual with what was set on the altar (gem, base weapon, catalyst). */
    public void begin(ServerPlayer player, CrownWeaponKind kind, List<ItemStack> items) {
        this.rite = null;
        start(player, kind, items);
    }

    /** Starts another mod's rite with its parts. */
    public void beginRite(ServerPlayer player, com.hooman.hypercrown.quest.AltarRite rite, List<ItemStack> items) {
        this.rite = rite;
        start(player, null, items);
    }

    private void start(ServerPlayer player, @Nullable CrownWeaponKind kind, List<ItemStack> items) {
        forger = player.getUUID();
        forgerName = player.getGameProfile().getName();
        this.kind = kind;
        offered.clear();
        offered.addAll(items);
        ticks = 0;
        nextHum = 0;
        start = level.getGameTime();
        changed();
        ServerLevel server = (ServerLevel) level;
        server.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.altar.ritual_begun", player.getDisplayName(),
                making(), worldPosition.getX() + ", " + worldPosition.getZ()).withStyle(ChatFormatting.GOLD), false);
        title(server, Component.translatable("title.hypercrown.forging").withStyle(ChatFormatting.GOLD),
                Component.translatable("title.hypercrown.forging.sub", player.getDisplayName(), making()));
        CrownWeaponEvents.triggerEvent(CrownWeaponEvents.ForgingStage.INITIATE, making());
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2f, 0.7f);
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 2f, 0.5f);
    }

    private void tick(ServerLevel level) {
        step(level, level.getServer().getPlayerList().getPlayer(forger));
    }

    /** One tick of the ritual, with the forger as they are now (null: not on the server). */
    public void step(ServerLevel level, @Nullable ServerPlayer player) {
        if (!busy()) return;
        if (player == null) {
            fail(level, null, "message.hypercrown.altar.failed_gone");
            return;
        }
        if (!player.isAlive()) {
            fail(level, player, "message.hypercrown.altar.failed_died");
            return;
        }
        if (player.level() != level || player.distanceToSqr(Vec3.atCenterOf(worldPosition)) > REACH * REACH) {
            fail(level, player, "message.hypercrown.altar.failed_left");
            return;
        }
        if (ticks % 10 == 0 && player.distanceToSqr(Vec3.atCenterOf(worldPosition)) > WARN * WARN) {
            player.displayClientMessage(Component.translatable("message.hypercrown.altar.too_far", (int) REACH)
                    .withStyle(ChatFormatting.RED), true);
        }
        ticks++;
        updateBar(level);
        effects(level, player);
        if (ticks >= RITUAL_TICKS) finish(level, player);
    }

    /** What the ritual looks and sounds like at this tick (the offerings' own movement is drawn by the client). */
    private void effects(ServerLevel level, ServerPlayer player) {
        Vec3 focus = focus();
        int t = ticks;
        if (t < MERGE && t >= nextHum) {
            // The charge, one long hum after another, each a little higher, until the strike.
            float pitch = 0.6f + 0.9f * t / MERGE;
            level.playSound(null, worldPosition, ModRegistries.ALTAR_CHARGE.get(), SoundSource.BLOCKS, 3f, pitch);
            nextHum = t + Math.max(20, (int) (HUM_TICKS * 0.8f / pitch));
        }
        if (t < RISE) {
            if (t % 3 == 0) level.sendParticles(ParticleTypes.ENCHANT, focus.x, focus.y - 1, focus.z, 8, 1.2, 0.6, 1.2, 0.8);
            if (t % 40 == 0) level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.2f, 0.6f + t / 400f);
            if (t == 1) CrownWeaponEvents.triggerEvent(CrownWeaponEvents.ForgingStage.HEAT_TEMPER, making());
        }
        int lit = litBraziers(t);
        if (t >= RISE && t < LIGHT && (t - RISE) % LIGHT_EVERY == 0) {
            int i = (t - RISE) / LIGHT_EVERY;
            BlockPos brazier = AltarStructure.brazier(worldPosition, i);
            setLit(level, brazier, true);
            Vec3 top = Vec3.atCenterOf(brazier).add(0, 1.1, 0);
            level.sendParticles(ParticleTypes.END_ROD, top.x, top.y, top.z, 16, 0.1, 0.1, 0.1, 0.08);
            level.sendParticles(dust(i, 2f), top.x, top.y, top.z, 30, 0.3, 0.4, 0.3, 0);
            level.playSound(null, brazier, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 2f, 0.6f + i * 0.1f);
            level.playSound(null, brazier, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1f, 0.6f + i * 0.08f);
        }
        if (lit > 0 && t < STRIKE && t % 4 == 0) {
            // Each lit pillar's gem burns with its own coloured fire.
            for (int i = 0; i < lit; i++) {
                Vec3 top = Vec3.atCenterOf(AltarStructure.brazier(worldPosition, i)).add(0, 0.75, 0);
                level.sendParticles(dust(i, 1.3f), top.x, top.y, top.z, 3, 0.15, 0.05, 0.15, 0);
                level.sendParticles(dust(i, 0.8f), top.x, top.y + 0.6, top.z, 2, 0.08, 0.25, 0.08, 0);
            }
        }
        if (lit > 0 && t < MERGE && t % 3 == 0) {
            for (int i = 0; i < lit; i++) beam(level, Vec3.atCenterOf(AltarStructure.brazier(worldPosition, i)).add(0, 1.1, 0), focus, i);
        }
        if (t >= RISE && t < MERGE && t % 2 == 0) {
            double a = t * 0.2;
            for (int k = 0; k < 3; k++) {
                double angle = a + k * Math.PI * 2 / 3;
                level.sendParticles(ParticleTypes.ENCHANT, focus.x + Math.cos(angle) * 2.5, focus.y - 1.5 + (t % 40) / 20.0, focus.z + Math.sin(angle) * 2.5, 2, 0, 0, 0, 0.3);
            }
        }
        if (t >= LIGHT && t < MERGE) {
            if (t == LIGHT) CrownWeaponEvents.triggerEvent(CrownWeaponEvents.ForgingStage.INCARNATE_FORM, making());
            float k = (t - LIGHT) / (float) (MERGE - LIGHT);
            if (t % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, focus.x, focus.y, focus.z, 2 + (int) (k * 8), 0.2, 0.2, 0.2, 0.02 + k * 0.08);
            if (t % (20 - (int) (k * 12)) == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, focus.x, AltarStructure.floorOf(worldPosition) + 2.1, focus.z, 30, 3, 0.05, 3, 0.05);
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.5f, 0.5f + k);
            }
            int left = (RITUAL_TICKS - t) / 20;
            if (t % 20 == 0 && (left == 15 || left == 10)) player.displayClientMessage(
                    Component.translatable("message.hypercrown.altar.seconds_left", left).withStyle(ChatFormatting.YELLOW), true);
        }
        if (t == MERGE) strike(level, focus);
        if (t > MERGE && t <= MERGE + 16) {
            double r = (t - MERGE) * 0.7;
            double y = AltarStructure.floorOf(worldPosition) + 2.2;
            for (int k = 0; k < 48; k++) {
                double angle = k * Math.PI * 2 / 48;
                level.sendParticles(ParticleTypes.CLOUD, focus.x + Math.cos(angle) * r, y, focus.z + Math.sin(angle) * r, 1, 0, 0.05, 0, 0.02);
            }
        }
        if (t > MERGE && t % 4 == 0) level.sendParticles(ParticleTypes.END_ROD, focus.x, focus.y + 0.5, focus.z, 3, 0.3, 0.3, 0.3, 0.02);
    }

    /** The braziers lit by this tick of the ritual. */
    public static int litBraziers(int ticks) {
        if (ticks < RISE) return 0;
        return Math.min(AltarStructure.braziers(), (ticks - RISE) / LIGHT_EVERY + 1);
    }

    private static DustParticleOptions dust(int gem, float size) {
        int c = AltarStructure.color(gem);
        return new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f), size);
    }

    private void beam(ServerLevel level, Vec3 from, Vec3 to, int gem) {
        Vec3 d = to.subtract(from);
        int steps = (int) Math.ceil(d.length() * 2.5);
        DustParticleOptions dust = dust(gem, 1.1f);
        for (int s = 0; s <= steps; s++) {
            Vec3 at = from.add(d.scale(s / (double) steps));
            level.sendParticles(dust, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
        }
    }

    /** The moment of forging: a lightning strike on the altar (harmless), a flash and a blast of sound. */
    private void strike(ServerLevel level, Vec3 focus) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(focus.x, focus.y - 1.0, focus.z);
            bolt.setVisualOnly(true);
            bolt.addTag(FORGE_BOLT);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.FLASH, focus.x, focus.y, focus.z, 2, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, focus.x, focus.y, focus.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, focus.x, focus.y, focus.z, 120, 0.5, 0.8, 0.5, 0.7);
        // The forging itself: the only time the hammer is heard.
        level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 2f, 0.6f);
        level.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 2f, 0.8f);
        level.playSound(null, worldPosition, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 2f, 0.7f);
        level.playSound(null, worldPosition, SoundEvents.TOTEM_USE, SoundSource.BLOCKS, 1.5f, 0.8f);
    }

    /** The minute is up: the weapon is made, the offerings are used up, and the questline ends. */
    private void finish(ServerLevel level, ServerPlayer player) {
        if (rite != null) {
            finishRite(level, player);
            return;
        }
        CrownWeaponKind made = kind;
        MinecraftServer server = level.getServer();
        ForgedWeaponRegistry registry = ForgedWeaponRegistry.get(server);
        if (HypercrownConfig.UNIQUE_FORGED_WEAPONS.get() && registry.isForged(made)) {
            fail(level, player, "message.hypercrown.altar.failed_taken"); // made elsewhere meanwhile (an op's command, say)
            return;
        }
        registry.claim(made, player.getUUID(), player.getGameProfile().getName());
        for (ItemStack used : offered) if (used.getItem() instanceof CatastropheGemItem) GemDuplicates.spend(server, used);
        // The questline's book has done its work.
        for (var list : List.of(player.getInventory().items, player.getInventory().offhand))
            for (int i = 0; i < list.size(); i++) if (QuestBook.is(list.get(i), made)) list.set(i, ItemStack.EMPTY);
        WeaponAchievements.forged(player, made);
        CrownWeaponEvents.triggerEvent(CrownWeaponEvents.ForgingStage.FINAL_BINDING, made.kindName());
        WeaponQuestData.get(server).finish(player.getUUID());
        title(level, Component.translatable("title.hypercrown.forged").withStyle(ChatFormatting.GOLD),
                Component.translatable("title.hypercrown.forged.sub", made.kindName(), player.getDisplayName()));
        reset(level);
        ItemStack weapon = made.outputStack();
        if (!player.getInventory().add(weapon)) player.drop(weapon, false);
        Vec3 at = player.position();
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1, at.z, 40, 0.3, 0.6, 0.3, 0.4);
        level.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.2f, 1f);
        server.getPlayerList().broadcastSystemMessage(
                Component.translatable("message.hypercrown.weapon_forged", player.getDisplayName(), made.kindName()), false);
    }

    /** Another mod's rite is done: what it makes, and what it hands back, go to the forger. */
    private void finishRite(ServerLevel level, ServerPlayer player) {
        com.hooman.hypercrown.quest.AltarRite done = rite;
        List<ItemStack> parts = new ArrayList<>(offered), back = new ArrayList<>();
        ItemStack made = done.finish(player, parts, back);
        Component name = done.name();
        title(level, Component.translatable("title.hypercrown.forged").withStyle(ChatFormatting.GOLD),
                Component.translatable("title.hypercrown.forged.sub", name, player.getDisplayName()));
        reset(level);
        for (ItemStack stack : back) ForgingQuests.give(player, stack);
        if (!made.isEmpty()) ForgingQuests.give(player, made);
        Vec3 at = player.position();
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1, at.z, 40, 0.3, 0.6, 0.3, 0.4);
        level.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.2f, 1f);
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.hypercrown.rite_done", player.getDisplayName(), name), false);
    }

    /** The ritual fails: the items go back to the forger (kept for them if they're offline), and everyone hears of it. */
    public void fail(ServerLevel level, @Nullable ServerPlayer player, String reason) {
        if (!busy()) return;
        MinecraftServer server = level.getServer();
        UUID owner = forger;
        String name = forgerName;
        String was = making();
        List<ItemStack> back = new ArrayList<>(offered);
        reset(level);
        for (ItemStack stack : back) {
            if (stack.isEmpty()) continue;
            if (player != null && player.isAlive() && player.getInventory().add(stack)) continue;
            if (player != null && player.isAlive()) player.drop(stack, false);
            else WeaponQuestData.get(server).owe(owner, stack);
        }
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.5f, 0.6f);
        Vec3 focus = focus();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, focus.x, focus.y, focus.z, 40, 0.6, 0.6, 0.6, 0.05);
        server.getPlayerList().broadcastSystemMessage(Component.translatable(reason, name, was)
                .withStyle(ChatFormatting.RED), false);
    }

    /** Hands a player whatever a failed ritual kept for them while they were away. */
    public static void deliverOwed(ServerPlayer player) {
        for (ItemStack stack : WeaponQuestData.get(player.server).takeOwed(player.getUUID())) {
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
    }

    private void reset(ServerLevel level) {
        forger = null;
        forgerName = "";
        kind = null;
        rite = null;
        offered.clear();
        ticks = 0;
        dropBar();
        douse(level);
        changed();
    }

    /** Puts the pillars out (they burn only during a ritual). */
    private void douse(ServerLevel level) {
        for (int i = 0; i < AltarStructure.braziers(); i++) setLit(level, AltarStructure.brazier(worldPosition, i), false);
    }

    /**
     * A pillar burns with its gem's ghost over its cap (drawn by the client) and the light of an invisible light block
     * just above it; dark, it is bare stone.
     */
    private static void setLit(ServerLevel level, BlockPos cap, boolean lit) {
        BlockPos above = cap.above();
        BlockState state = level.getBlockState(above);
        if (lit && state.isAir()) level.setBlock(above, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), 3);
        else if (!lit && state.is(Blocks.LIGHT)) level.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
    }

    private List<ServerPlayer> near(ServerLevel level) {
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(Vec3.atCenterOf(worldPosition)) <= NEAR * NEAR) near.add(p);
        return near;
    }

    private void title(ServerLevel level, Component title, Component subtitle) {
        for (ServerPlayer p : near(level)) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            p.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }

    private void updateBar(ServerLevel level) {
        if (bar == null) {
            bar = new ServerBossEvent(Component.translatable("bar.hypercrown.forging", making(), forgerName),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
        }
        bar.setProgress(Math.min(1f, ticks / (float) RITUAL_TICKS));
        if (ticks % 10 != 1) return;
        Set<ServerPlayer> near = new HashSet<>(near(level));
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) if (!near.contains(p)) bar.removePlayer(p);
        for (ServerPlayer p : near) bar.addPlayer(p);
    }

    private void dropBar() {
        if (bar == null) return;
        bar.removeAllPlayers();
        bar = null;
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void setRemoved() {
        dropBar();
        // Gems on their way here fall where they are, for their owners to pick up.
        if (level instanceof ServerLevel server) for (UUID id : offerings.keySet())
            if (server.getEntity(id) instanceof ItemEntity item) item.setNoGravity(false);
        offerings.clear();
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (forger == null) return;
        tag.putUUID("forger", forger);
        tag.putString("forgerName", forgerName);
        if (kind != null) tag.putString("kind", kind.id());
        if (rite != null) tag.putString("rite", rite.id());
        tag.putInt("ticks", ticks);
        tag.putLong("start", level == null ? start : level.getGameTime() - ticks);
        ListTag items = new ListTag();
        for (ItemStack stack : offered) if (!stack.isEmpty()) items.add(stack.save(registries));
        tag.put("offered", items);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        offered.clear();
        if (!tag.hasUUID("forger")) {
            forger = null;
            forgerName = "";
            kind = null;
            rite = null;
            ticks = 0;
            return;
        }
        forger = tag.getUUID("forger");
        forgerName = tag.getString("forgerName");
        kind = WeaponQuest.byId(tag.getString("kind"));
        rite = tag.contains("rite") ? com.hooman.hypercrown.quest.AltarRites.byId(tag.getString("rite")) : null;
        ticks = tag.getInt("ticks");
        start = tag.getLong("start");
        ListTag items = tag.getList("offered", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(registries, items.getCompound(i));
            if (!stack.isEmpty()) offered.add(stack);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("busy", busy()); // never empty: NeoForge drops an empty update, and the client would keep showing the ritual
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
