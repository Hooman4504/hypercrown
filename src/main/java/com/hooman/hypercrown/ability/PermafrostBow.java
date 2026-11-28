package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.entity.FrostArrow;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.item.PermafrostBowItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Permafrost Bow, the Frost Topaz's first move: the key makes a bow of ice in the hand they hold, with
 * {@link CrownTuning#BOW_ARROWS} arrows of ice and no need of arrows of their own. Drawn and let go it shoots
 * ({@link #shoot}), by how long it was held:
 *
 * <ul>
 * <li><b>A shot</b>: one arrow. It draws to full in {@link CrownTuning#BOW_DRAW_TICKS} (twice as fast as a bow), weaker and
 * slower if let go sooner.</li>
 * <li><b>A heavy shot</b>, held {@link CrownTuning#BOW_HEAVY_TICKS} (1.5 s): two arrows' worth, faster and harder.</li>
 * <li><b>A great shot</b>, held {@link CrownTuning#BOW_GREAT_TICKS} (4 s) with all four still in it: all four in one,
 * fastest and hardest of all.</li>
 * </ul>
 *
 * The arrows fly very fast, with little drop ({@link FrostArrow}); what they hit is hurt (times the crown's power, by the
 * gem rules) and slowed, and anyone gliding on an elytra falls out of the glide and can't glide again for a while. Where one
 * lands, fire goes out all around ({@link #quench}). The bow is gone when its arrows are, or after
 * {@link CrownTuning#BOW_TICKS}; what was in its slot is set aside (saved, {@link CrownPlayerData#bowStash}) and given back,
 * and moving the bow out of its slot breaks it, as with Glaciate's ice. Making the bow ends a Glaciate hammer or spear (both
 * want the hand they hold), and making one of those ends the bow; a Glaciate shield, in the off hand, stays. The cooldown
 * starts when the bow is gone.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class PermafrostBow {
    private PermafrostBow() {}

    /** What a press of the key did. */
    public enum Result { NONE, MADE }

    /** The three shots, by how long the bow was held. */
    public enum Shot {
        SHOT, HEAVY, GREAT;

        public int arrows() { return CrownTuning.BOW_ARROWS_USED[ordinal()]; }
        public double speed() { return CrownTuning.BOW_SPEED[ordinal()]; }
        public double damage() { return CrownTuning.BOW_DAMAGE[ordinal()]; }
    }

    /** One player's bow, while it is out (transient: the stash it guards is saved). */
    private static final class Held {
        final ServerPlayer owner;
        final long id;
        final int slot;
        long melts;
        int arrows = CrownTuning.BOW_ARROWS;

        Held(ServerPlayer owner, long id, int slot, long melts) {
            this.owner = owner;
            this.id = id;
            this.slot = slot;
            this.melts = melts;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();
    /** Players knocked out of a glide, and the game time until which they can't glide again. */
    private static final Map<UUID, Long> GROUNDED = new HashMap<>();

    // ------------------------------------------------------------------ the key

    public static Result use(ServerPlayer p, CrownPlayerData d, long now) {
        Held h = HELD.get(p.getUUID());
        if (h != null) {
            p.displayClientMessage(Component.translatable("message.hypercrown.permafrost_bow.arrows", h.arrows), true);
            return Result.NONE;
        }
        long left = d.remaining(Ability.PERMAFROST, now);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.PERMAFROST.langKey()), CrownHelper.timeLeft(left)), true);
            return Result.NONE;
        }
        // Glaciate's hammer or spear wants the same hand: it goes (its cooldown starts), and gives back what it set aside.
        Glaciate.Form glaciate = Glaciate.out(p);
        if (glaciate != null && glaciate != Glaciate.Form.SHIELD) Glaciate.end(p, Glaciate.End.LET_GO);
        settle(p);
        Inventory inv = p.getInventory();
        int slot = inv.selected;
        long id = p.getRandom().nextLong();
        d.bowStash = inv.getItem(slot).copy();
        d.bowSlot = slot;
        inv.setItem(slot, make(id, CrownTuning.BOW_ARROWS));
        HELD.put(p.getUUID(), new Held(p, id, slot, p.level().getGameTime() + CrownTuning.BOW_TICKS));
        Vec3 at = Glaciate.hand(p, false);
        CrownVisuals.send(p, Ability.PERMAFROST, CrownVisuals.MODE_ICE_FORM, at, null, 0.8f, 10);
        p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 0.8f, 1.3f);
        p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 8, 0.25, 0.25, 0.25, 0.02);
        return Result.MADE;
    }

    private static ItemStack make(long id, int arrows) {
        ItemStack stack = new ItemStack(ModRegistries.PERMAFROST_BOW.get());
        stack.set(ModRegistries.GLACIATE_ID.get(), id);
        stack.set(ModRegistries.BOW_ARROWS.get(), arrows);
        return stack;
    }

    // ------------------------------------------------------------------ what counts as the real one

    /** Whether this stack is the bow this player has out, in the slot it was made for. */
    public static boolean real(ServerPlayer p, ItemStack stack) {
        Held h = HELD.get(p.getUUID());
        return h != null && Glaciate.id(stack) == h.id && Glaciate.id(p.getInventory().getItem(h.slot)) == h.id;
    }

    /** Whether this player has the bow out. */
    public static boolean out(ServerPlayer p) {
        return HELD.containsKey(p.getUUID());
    }

    /** Arrows left in the bow this player has out (0 if none is out). */
    public static int arrows(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        return h == null ? 0 : h.arrows;
    }

    /** A bow ticking in a player's inventory: anything but the one in its own slot melts away. */
    public static void check(ServerPlayer p, ItemStack stack) {
        Held h = HELD.get(p.getUUID());
        if (h == null || Glaciate.id(stack) != h.id || p.getInventory().getItem(h.slot) != stack) settle(p);
    }

    /** Any bow that isn't the real one melts away, and if none is out, what was set aside is given back. */
    public static void settle(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() instanceof PermafrostBowItem && !(h != null && i == h.slot && Glaciate.id(stack) == h.id)) inv.setItem(i, ItemStack.EMPTY);
        }
        if (p.containerMenu.getCarried().getItem() instanceof PermafrostBowItem) p.containerMenu.setCarried(ItemStack.EMPTY);
        if (h == null) giveBack(p, CrownHelper.data(p));
    }

    private static void giveBack(ServerPlayer p, CrownPlayerData d) {
        ItemStack stash = d.bowStash;
        int slot = d.bowSlot;
        d.bowStash = ItemStack.EMPTY;
        d.bowSlot = -1;
        if (stash.isEmpty()) return;
        Inventory inv = p.getInventory();
        if (slot >= 0 && slot < inv.getContainerSize() && (inv.getItem(slot).isEmpty() || inv.getItem(slot).getItem() instanceof PermafrostBowItem))
            inv.setItem(slot, stash);
        else if (!inv.add(stash)) p.drop(stash, false);
    }

    // ------------------------------------------------------------------ shooting

    /** Which shot a draw of {@code held} ticks makes with {@code arrows} left: the longest held it has the arrows for. */
    public static Shot shotFor(int held, int arrows) {
        if (held >= CrownTuning.BOW_GREAT_TICKS && arrows >= Shot.GREAT.arrows()) return Shot.GREAT;
        if (held >= CrownTuning.BOW_HEAVY_TICKS && arrows >= Shot.HEAVY.arrows()) return Shot.HEAVY;
        return Shot.SHOT;
    }

    /** How far drawn a shot of {@code held} ticks is (0..1), as a bow's is, at twice a bow's pace. */
    public static float draw(int held) {
        float f = held / (float) CrownTuning.BOW_DRAW_TICKS;
        return Math.min(1, (f * f + f * 2) / 3);
    }

    /**
     * The bow let go after {@code held} ticks: the shot that draw makes is fired (a draw too short, under a tenth, shoots
     * nothing, as a bow's), its arrows are spent, and with none left the bow is gone. Returns the arrow, or null.
     */
    public static FrostArrow shoot(ServerPlayer p, int held) {
        Held h = HELD.get(p.getUUID());
        if (h == null || !real(p, p.getInventory().getItem(h.slot))) return null;
        float power = draw(held);
        if (power < 0.1f) return null;
        Shot shot = shotFor(held, h.arrows);
        ServerLevel level = p.serverLevel();
        FrostArrow arrow = new FrostArrow(level, p, shot, power);
        arrow.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, (float) (shot.speed() * power), 0);
        level.addFreshEntity(arrow);
        level.playSound(null, p.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f, 1.5f - 0.2f * shot.ordinal());
        level.playSound(null, p.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 0.3f + 0.25f * shot.ordinal(), 1.8f - 0.3f * shot.ordinal());
        if (shot == Shot.GREAT) launch(p);
        h.arrows -= shot.arrows();
        ItemStack stack = p.getInventory().getItem(h.slot);
        stack.set(ModRegistries.BOW_ARROWS.get(), Math.max(0, h.arrows));
        if (h.arrows <= 0) end(p, End.EMPTY);
        return arrow;
    }

    /**
     * The great shot let go: the archer is thrown back, what stands just ahead of the bow is shoved along the shot, frost
     * rings snap out along its way, and screens nearby shake.
     */
    private static void launch(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle(), mouth = p.getEyePosition().add(look.scale(0.9));
        p.push(-look.x * CrownTuning.GREAT_RECOIL, -look.y * CrownTuning.GREAT_RECOIL * 0.5 + 0.1, -look.z * CrownTuning.GREAT_RECOIL);
        p.hurtMarked = true;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(mouth, mouth).inflate(CrownTuning.GREAT_LAUNCH_RADIUS),
                e -> e != p && GemTargeting.canAffect(p, e, false))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(mouth);
            if (to.length() > CrownTuning.GREAT_LAUNCH_RADIUS || (to.lengthSqr() > 0.25 && to.normalize().dot(look) < 0.3)) continue;
            e.setDeltaMovement(e.getDeltaMovement().add(look.x * CrownTuning.GREAT_LAUNCH_PUSH, 0.25 + Math.max(0, look.y) * CrownTuning.GREAT_LAUNCH_PUSH,
                    look.z * CrownTuning.GREAT_LAUNCH_PUSH));
            e.hurtMarked = true;
        }
        CrownVisuals.send(p, Ability.PERMAFROST, CrownVisuals.MODE_BOW_LAUNCH, mouth, look, 8f, 22);
        level.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.6f, 1.15f);
        level.playSound(null, p.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1.6f, 0.5f);
        shake(level, mouth, 24, 10, 0.45f);
    }

    /**
     * The great shot landing: a frost blast. What stands within {@link CrownTuning#GREAT_BLAST_RADIUS} (by the gem rules) is
     * thrown out and up and slowed, and all but what the arrow hit (it took the shot) is hurt a little; rings run out over
     * the ground, ice bursts up all around and shatters, and screens nearby shake.
     */
    public static void blast(ServerLevel level, ServerPlayer owner, Vec3 at, Vec3 flight, @org.jetbrains.annotations.Nullable Entity struck) {
        double r = CrownTuning.GREAT_BLAST_RADIUS;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> GemTargeting.canAffect(owner, e, false))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(at);
            double distance = to.length();
            if (distance > r) continue;
            Vec3 out = new Vec3(to.x, 0, to.z);
            out = out.lengthSqr() < 1e-4 ? new Vec3(flight.x, 0, flight.z) : out;
            out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize();
            double push = CrownTuning.GREAT_BLAST_PUSH * (1 - 0.5 * distance / r);
            if (e != struck) GemTargeting.hurt(e, owner.damageSources().indirectMagic(owner, owner), CrownTuning.GREAT_BLAST_DAMAGE * CrownHelper.power(owner), owner, budget);
            e.setDeltaMovement(e.getDeltaMovement().add(out.x * push, 0.3 + 0.15 * push, out.z * push));
            e.hurtMarked = true;
            ControlRules.slow(e, 1, CrownTuning.GREAT_BLAST_SLOW_TICKS);
        }
        CrownVisuals.send(owner, Ability.PERMAFROST, CrownVisuals.MODE_BOW_IMPACT, at, flight, (float) r, 50);
        level.playSound(null, BlockPos.containing(at), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 2.4f, 0.45f);
        level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 1.5f);
        level.playSound(null, BlockPos.containing(at), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 1.5f, 0.6f);
        level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.3, at.z, 40, r * 0.4, 0.4, r * 0.4, 0.15);
        shake(level, at, 28, 14, 0.7f);
    }

    private static void shake(ServerLevel level, Vec3 at, double range, int ticks, float strength) {
        for (ServerPlayer near : level.players())
            if (near.position().distanceToSqr(at) <= range * range) com.hooman.hypercrown.gem.GemActivationHandler.requestShake(near, ticks, strength);
    }

    /** A sound for each stronger shot the draw has reached (while it is held), so it is heard as well as seen. */
    public static void drawing(ServerPlayer p, int held) {
        Held h = HELD.get(p.getUUID());
        if (h == null) return;
        if (held == CrownTuning.BOW_HEAVY_TICKS && h.arrows >= Shot.HEAVY.arrows())
            p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 0.7f, 1.6f);
        if (held == CrownTuning.BOW_GREAT_TICKS && h.arrows >= Shot.GREAT.arrows())
            p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 1.1f, 1.0f);
    }

    /** An arrow hit a creature: hurt (times the crown's power, by the gem rules), slowed, and knocked out of a glide. */
    public static void hit(FrostArrow arrow, ServerPlayer owner, LivingEntity target, Shot shot, float power) {
        if (!GemTargeting.canAffect(owner, target, false)) return;
        double damage = shot.damage() * power * CrownHelper.power(owner);
        GemTargeting.hurt(target, owner.damageSources().arrow(arrow, owner), damage, owner, new GemTargeting.BossBudget());
        int i = shot.ordinal();
        ControlRules.slow(target, CrownTuning.BOW_SLOW_AMPLIFIER[i], CrownTuning.BOW_SLOW_TICKS[i]);
        target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + 20 * (i + 1)));
        if (target instanceof Player player && player.isFallFlying()) {
            player.stopFallFlying();
            GROUNDED.put(player.getUUID(), target.level().getGameTime() + CrownTuning.BOW_GROUND_TICKS);
        }
    }

    /** Whether this player was knocked out of a glide and can't glide yet. */
    public static boolean grounded(Player p) {
        Long until = GROUNDED.get(p.getUUID());
        return until != null && p.level().getGameTime() < until;
    }

    /**
     * Where an arrow lands (on the ground or on a creature): fire goes out within {@link CrownTuning#BOW_QUENCH_RADIUS} blocks,
     * the fire blocks and anything burning (theirs included), and lit campfires go dark.
     */
    public static int quench(ServerLevel level, Vec3 at) {
        int r = (int) Math.ceil(CrownTuning.BOW_QUENCH_RADIUS), out = 0;
        double r2 = CrownTuning.BOW_QUENCH_RADIUS * CrownTuning.BOW_QUENCH_RADIUS;
        BlockPos center = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (pos.distToCenterSqr(at) > r2) continue;
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.FIRE)) {
                level.removeBlock(pos, false);
                out++;
                if (out <= 24) level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.01);
            } else if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) {
                level.setBlockAndUpdate(pos, state.setValue(CampfireBlock.LIT, false));
                out++;
            }
        }
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at, at).inflate(CrownTuning.BOW_QUENCH_RADIUS),
                e -> e.isOnFire() && e.position().distanceToSqr(at) <= r2)) {
            e.clearFire();
            out++;
        }
        if (out > 0) level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.2f);
        return out;
    }

    // ------------------------------------------------------------------ gone

    /** Why the bow is gone. */
    public enum End { EMPTY, MELTED, LET_GO, DIED }

    public static void end(ServerPlayer p, End why) {
        Held h = HELD.remove(p.getUUID());
        if (h == null) return;
        CrownPlayerData d = CrownHelper.data(p);
        if (p.isUsingItem() && p.getUseItem().getItem() instanceof PermafrostBowItem) p.stopUsingItem();
        settle(p);
        Inventory inv = p.getInventory();
        if (inv.getItem(h.slot).getItem() instanceof PermafrostBowItem) inv.setItem(h.slot, ItemStack.EMPTY);
        if (why != End.DIED) giveBack(p, d);
        d.startCooldown(Ability.PERMAFROST, CrownHelper.serverTime(p), ActiveAbilities.cooldown(p, Ability.PERMAFROST));
        Vec3 at = Glaciate.hand(p, false);
        if (why == End.MELTED) {
            p.serverLevel().sendParticles(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 12, 0.25, 0.25, 0.25, 0);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.6f);
            p.displayClientMessage(Component.translatable("message.hypercrown.permafrost_bow.melted"), true);
        } else if (why != End.DIED) {
            CrownVisuals.send(p, Ability.PERMAFROST, CrownVisuals.MODE_ICE_BREAK, at, null, 0.7f, 40);
            p.serverLevel().playSound(null, BlockPos.containing(at), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 0.9f, 1.4f);
        }
        com.hooman.hypercrown.network.ModNetwork.syncTo(p);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (!GROUNDED.isEmpty()) {
            long now = event.getServer().overworld().getGameTime();
            GROUNDED.entrySet().removeIf(entry -> {
                if (now >= entry.getValue()) return true;
                ServerPlayer p = event.getServer().getPlayerList().getPlayer(entry.getKey());
                if (p != null && p.isFallFlying()) p.stopFallFlying();
                return false;
            });
        }
        if (HELD.isEmpty()) return;
        for (Held h : new java.util.ArrayList<>(HELD.values())) {
            ServerPlayer p = h.owner;
            if (p.isRemoved()) { HELD.remove(p.getUUID(), h); continue; }
            ItemStack there = p.getInventory().getItem(h.slot);
            if (!(there.getItem() instanceof PermafrostBowItem) || Glaciate.id(there) != h.id) end(p, End.LET_GO);
            else if (p.level().getGameTime() >= h.melts && !p.isUsingItem()) end(p, End.MELTED);
            else if (!CrownHelper.has(p, Ability.PERMAFROST) || !p.isAlive()) end(p, End.LET_GO);
        }
    }

    /** For tests: a gliding stand-in player, which gets no ticks of its own, is kept out of the glide the same way. */
    static void keepGrounded(ServerPlayer p) {
        if (grounded(p) && p.isFallFlying()) p.stopFallFlying();
    }

    /** Death: the bow is gone with them; what was set aside drops where they died. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        event.getDrops().removeIf(drop -> drop.getItem().getItem() instanceof PermafrostBowItem);
        if (!HELD.containsKey(p.getUUID())) return;
        CrownPlayerData d = CrownHelper.data(p);
        boolean keep = p.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
        HELD.remove(p.getUUID());
        if (keep) return;
        if (!d.bowStash.isEmpty()) event.getDrops().add(new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), d.bowStash.copy()));
        d.bowStash = ItemStack.EMPTY;
        d.bowSlot = -1;
        d.startCooldown(Ability.PERMAFROST, CrownHelper.serverTime(p), ActiveAbilities.cooldown(p, Ability.PERMAFROST));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) end(p, End.LET_GO);
        GROUNDED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !HELD.containsKey(p.getUUID())) settle(p);
    }

    /** For tests: the bow out melts on the next tick. */
    static void meltSoon(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h != null) h.melts = 0;
    }
}
