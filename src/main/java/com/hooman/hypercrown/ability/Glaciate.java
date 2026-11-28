package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.item.GlaciateItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Glaciate, the Frost Topaz's third move: the key makes a weapon or a shield of ice, in the form made last (the hammer the
 * first time), and pressed again while it is out and unused, changes it to the next form, hammer, spear, shield, for free.
 *
 * <ul>
 * <li><b>The hammer</b> (the hand they hold): hits like a mace ({@link GlaciateItem}), and every hit sets off a shockwave of
 * ice spikes around what it hit; used (right-click) it slams the ground for the shockwave at once.</li>
 * <li><b>The spear</b> (the hand they hold): reaches further and hits harder the faster they move toward what it hits.</li>
 * <li><b>The shield</b> (the off hand), without being raised: the next hit of anything that comes at them (an attack, a shot,
 * an explosion, a spell) is taken by it, from any side. Not falls, fire, drowning, poison and the like.</li>
 * </ul>
 *
 * Each is used once and shatters: the hammer on a hit or a slam, the spear on a hit (a swing at the air doesn't use it), the
 * shield on what it takes. Unused, it melts after {@link CrownTuning#ICE_MELT_TICKS}. What was in the slot it took is set
 * aside (saved, {@link CrownPlayerData#glaciateStash}) and given back when it is gone; moving the ice out of that slot or
 * dropping it breaks it at once, so it can't be kept or handed on, and any ice that isn't the one its maker has out (left in
 * a chest, kept through death) melts away as soon as it is in an inventory, or on the ground. The cooldown starts when the
 * ice is gone.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Glaciate {
    private Glaciate() {}

    public enum Form {
        HAMMER(0.75), SPEAR(0.65), SHIELD(0.8);

        /** How big it is, for its forming and its breaking. */
        public final double size;

        Form(double size) { this.size = size; }

        public Form next() { return values()[(ordinal() + 1) % values().length]; }

        public Item item() {
            return switch (this) {
                case HAMMER -> ModRegistries.ICE_HAMMER.get();
                case SPEAR -> ModRegistries.ICE_SPEAR.get();
                case SHIELD -> ModRegistries.ICE_SHIELD.get();
            };
        }

        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    /** What a press of the key did: nothing, made the ice (the move is used), or changed its form. */
    public enum Result { NONE, MADE, CHANGED }

    /** The off hand's index in a player's {@link Inventory}. */
    public static final int OFFHAND = Inventory.INVENTORY_SIZE + 4;

    /** One player's ice, while it is out (transient: the stash it guards is saved). */
    private static final class Held {
        /** The player who made it (fake players aren't in the server's list, and get no ticks of their own). */
        final ServerPlayer owner;
        final long id;
        Form form;
        int slot;
        long melts;
        Vec3 last, velocity = Vec3.ZERO;
        boolean spent;

        Held(ServerPlayer owner, long id, Form form, int slot, long melts) {
            this.owner = owner;
            this.id = id;
            this.form = form;
            this.slot = slot;
            this.melts = melts;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    // ------------------------------------------------------------------ the key

    public static Result use(ServerPlayer p, CrownPlayerData d, long now) {
        Held h = HELD.get(p.getUUID());
        if (h != null && !h.spent) {
            change(p, d, h, h.form.next());
            return Result.CHANGED;
        }
        if (h != null) return Result.NONE;
        long left = d.remaining(Ability.GLACIATE, now);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.GLACIATE.langKey()), CrownHelper.timeLeft(left)), true);
            return Result.NONE;
        }
        // Anything left over from before (a crash, say) is put right first.
        settle(p);
        Form form = Form.values()[Mth.clamp(d.glaciateForm, 0, Form.values().length - 1)];
        // The Permafrost Bow wants the same hand as the hammer and the spear: it goes (its cooldown starts).
        if (form != Form.SHIELD && PermafrostBow.out(p)) PermafrostBow.end(p, PermafrostBow.End.LET_GO);
        int slot = slotFor(p, form);
        Inventory inv = p.getInventory();
        long id = p.getRandom().nextLong();
        d.glaciateStash = inv.getItem(slot).copy();
        d.glaciateSlot = slot;
        inv.setItem(slot, make(form, id));
        HELD.put(p.getUUID(), new Held(p, id, form, slot, p.level().getGameTime() + CrownTuning.ICE_MELT_TICKS));
        formed(p, form, slot);
        return Result.MADE;
    }

    /** Where a form goes: the shield in the off hand, the others in the hand they hold. */
    private static int slotFor(ServerPlayer p, Form form) {
        return form == Form.SHIELD ? OFFHAND : p.getInventory().selected;
    }

    private static ItemStack make(Form form, long id) {
        ItemStack stack = new ItemStack(form.item());
        stack.set(ModRegistries.GLACIATE_ID.get(), id);
        return stack;
    }

    /** The ice out changes to another form; if that goes in the other hand, what was set aside goes back and that hand's is set aside. */
    private static void change(ServerPlayer p, CrownPlayerData d, Held h, Form form) {
        if (form != Form.SHIELD && PermafrostBow.out(p)) PermafrostBow.end(p, PermafrostBow.End.LET_GO);
        Inventory inv = p.getInventory();
        int slot = slotFor(p, form);
        if (slot != h.slot) {
            inv.setItem(h.slot, d.glaciateStash);
            d.glaciateStash = inv.getItem(slot).copy();
            d.glaciateSlot = slot;
            h.slot = slot;
        }
        inv.setItem(slot, make(form, h.id));
        h.form = form;
        d.glaciateForm = form.ordinal();
        formed(p, form, slot);
    }

    private static void formed(ServerPlayer p, Form form, int slot) {
        Vec3 at = hand(p, slot == OFFHAND);
        CrownVisuals.send(p, Ability.GLACIATE, CrownVisuals.MODE_ICE_FORM, at, null, (float) form.size, 10);
        p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 0.8f, 1.5f);
        p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.02);
    }

    /** About where a hand is, from the server's side (for visuals and sounds). */
    public static Vec3 hand(ServerPlayer p, boolean offhand) {
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        boolean right = (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) != offhand;
        Vec3 side = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)).scale(right ? 0.38 : -0.38);
        Vec3 look = p.getLookAngle();
        return p.position().add(0, p.getBbHeight() * 0.6, 0).add(side).add(look.scale(0.35));
    }

    // ------------------------------------------------------------------ what counts as the real one

    /** The id of a stack of Glaciate's ice, or 0. */
    public static long id(ItemStack stack) {
        Long id = stack.get(ModRegistries.GLACIATE_ID.get());
        return id == null ? 0 : id;
    }

    /** Whether this stack is the ice this player has out (unused), with it in the slot it was made for. */
    public static boolean real(ServerPlayer p, ItemStack stack) {
        Held h = HELD.get(p.getUUID());
        return h != null && !h.spent && id(stack) == h.id && id(p.getInventory().getItem(h.slot)) == h.id;
    }

    /** Ice ticking in a player's inventory: anything but the one in its own slot melts away ({@link #settle}). */
    public static void check(ServerPlayer p, ItemStack stack) {
        Held h = HELD.get(p.getUUID());
        if (h == null || id(stack) != h.id || p.getInventory().getItem(h.slot) != stack) settle(p);
    }

    /** The form of ice this player has out, or null. */
    public static Form out(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        return h == null || h.spent ? null : h.form;
    }

    /** How fast this player moved last tick (from where the server has them), for the spear. */
    public static Vec3 velocity(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        return h == null ? Vec3.ZERO : h.velocity;
    }

    /**
     * Ice that isn't the real one turned up in this player's inventory (from a chest, kept through death, a relog): it
     * melts away, and if none of theirs is out, what was set aside for it is given back.
     */
    public static void settle(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() instanceof GlaciateItem && !(h != null && i == h.slot && id(stack) == h.id)) inv.setItem(i, ItemStack.EMPTY);
        }
        if (p.containerMenu.getCarried().getItem() instanceof GlaciateItem) p.containerMenu.setCarried(ItemStack.EMPTY);
        if (h == null) giveBack(p, CrownHelper.data(p));
    }

    /** What was set aside goes back: to the slot it came from if that is free, else anywhere, else at their feet. */
    private static void giveBack(ServerPlayer p, CrownPlayerData d) {
        ItemStack stash = d.glaciateStash;
        int slot = d.glaciateSlot;
        d.glaciateStash = ItemStack.EMPTY;
        d.glaciateSlot = -1;
        if (stash.isEmpty()) return;
        Inventory inv = p.getInventory();
        if (slot >= 0 && slot < inv.getContainerSize() && (inv.getItem(slot).isEmpty() || inv.getItem(slot).getItem() instanceof GlaciateItem))
            inv.setItem(slot, stash);
        else if (!inv.add(stash)) p.drop(stash, false);
    }

    // ------------------------------------------------------------------ gone

    /** Why the ice is gone. */
    public enum End { USED, MELTED, LET_GO, DIED }

    /** Marks the ice used (a hit, a slam, a blow taken): it breaks at the end of this tick. */
    public static void spend(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h != null) h.spent = true;
    }

    /** The ice is gone: it breaks (or melts), what was set aside comes back, and the cooldown starts. */
    public static void end(ServerPlayer p, End why) {
        Held h = HELD.remove(p.getUUID());
        if (h == null) return;
        CrownPlayerData d = CrownHelper.data(p);
        settle(p);
        Inventory inv = p.getInventory();
        if (inv.getItem(h.slot).getItem() instanceof GlaciateItem) inv.setItem(h.slot, ItemStack.EMPTY);
        if (why != End.DIED) giveBack(p, d);
        long now = CrownHelper.serverTime(p);
        d.startCooldown(Ability.GLACIATE, now, ActiveAbilities.cooldown(p, Ability.GLACIATE));
        Vec3 at = hand(p, h.slot == OFFHAND);
        if (why == End.MELTED) {
            p.serverLevel().sendParticles(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.6f);
            p.displayClientMessage(Component.translatable("message.hypercrown.glaciate.melted", Component.translatable("item.hypercrown.ice_" + h.form.key())), true);
        } else if (why != End.DIED) {
            CrownVisuals.send(p, Ability.GLACIATE, CrownVisuals.MODE_ICE_BREAK, at, null, (float) h.form.size, 40);
            p.serverLevel().playSound(null, BlockPos.containing(at), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1f, 1.3f);
        }
        com.hooman.hypercrown.network.ModNetwork.syncTo(p);
    }

    // ------------------------------------------------------------------ each tick

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (HELD.isEmpty()) return;
        for (Held h : new java.util.ArrayList<>(HELD.values())) {
            ServerPlayer p = h.owner;
            if (p.isRemoved()) HELD.remove(p.getUUID(), h); // gone (a relog makes a new one, and settles it)
            else tick(p, h);
        }
    }

    private static void tick(ServerPlayer p, Held h) {
        Vec3 pos = p.position();
        h.velocity = h.last == null ? Vec3.ZERO : pos.subtract(h.last);
        h.last = pos;
        ItemStack there = p.getInventory().getItem(h.slot);
        if (h.spent) end(p, End.USED);
        else if (!(there.getItem() instanceof GlaciateItem) || id(there) != h.id) end(p, End.LET_GO);
        else if (p.level().getGameTime() >= h.melts) end(p, End.MELTED);
        else if (!CrownHelper.has(p, Ability.GLACIATE) || !p.isAlive()) end(p, End.LET_GO);
    }

    /** The shield takes the next blow that comes at them, from anything: an attack, a shot, an explosion, a spell. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Held h = HELD.get(p.getUUID());
        if (h == null || h.spent || h.form != Form.SHIELD || !real(p, p.getInventory().getItem(h.slot))) return;
        if (!takes(event.getSource())) return;
        event.setCanceled(true);
        h.spent = true;
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1f, 1.2f);
        end(p, End.USED);
    }

    /** What the shield takes: a blow from something (an attack, a shot, a spell) or an explosion; never the world's own harm. */
    public static boolean takes(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return source.getEntity() != null || source.getDirectEntity() != null || source.is(DamageTypeTags.IS_EXPLOSION);
    }

    /** Death: the ice is gone with them; what was set aside drops where they died, as their hand's would have. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        event.getDrops().removeIf(drop -> drop.getItem().getItem() instanceof GlaciateItem);
        if (!HELD.containsKey(p.getUUID())) return;
        CrownPlayerData d = CrownHelper.data(p);
        boolean keep = p.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
        HELD.remove(p.getUUID());
        // Kept inventory: the ice is still there after they respawn, and melts back into what it took (settle).
        if (keep) return;
        if (!d.glaciateStash.isEmpty())
            event.getDrops().add(new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), d.glaciateStash.copy()));
        d.glaciateStash = ItemStack.EMPTY;
        d.glaciateSlot = -1;
        d.startCooldown(Ability.GLACIATE, CrownHelper.serverTime(p), ActiveAbilities.cooldown(p, Ability.GLACIATE));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) end(p, End.LET_GO);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !HELD.containsKey(p.getUUID())) settle(p);
    }

    /** For tests: the ice out melts on the next tick. */
    static void meltSoon(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h != null) h.melts = 0;
    }

    // ------------------------------------------------------------------ the weapons' numbers

    /** A mace's bonus for falling {@code fall} blocks onto what it hits, at most {@link CrownTuning#HAMMER_SMASH_MAX}. */
    public static double smashBonus(double fall) {
        if (fall <= 1.5) return 0;
        double bonus = fall <= 3 ? 4 * fall : fall <= 8 ? 12 + 2 * (fall - 3) : 22 + (fall - 8);
        return Math.min(CrownTuning.HAMMER_SMASH_MAX, bonus);
    }

    /** The spear's bonus for moving {@code toward} blocks a tick toward what it hits. */
    public static double spearBonus(double toward) {
        return Math.min(CrownTuning.SPEAR_MAX - CrownTuning.SPEAR_DAMAGE, CrownTuning.SPEAR_SPEED_BONUS * Math.max(0, toward));
    }

    /** How fast this player is moving toward that entity, in blocks a tick. */
    public static double toward(ServerPlayer p, Entity target) {
        Vec3 to = target.getBoundingBox().getCenter().subtract(p.getEyePosition());
        return to.lengthSqr() < 1e-6 ? 0 : velocity(p).dot(to.normalize());
    }

    /**
     * The spear held out, one tick: the first creature (or player) ahead along their look, within the spear's reach, that
     * they are closing on at {@link CrownTuning#BRACE_MIN_SPEED} blocks a tick or more, is struck as a jab at that speed would
     * strike it (the full blow: no waiting for the swing to come back), thrown back along their way, and the spear is spent.
     * Returns what it struck, or null.
     */
    public static net.minecraft.world.entity.LivingEntity brace(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h == null || h.spent || h.form != Form.SPEAR) return null;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 tip = eye.add(look.scale(CrownTuning.SPEAR_REACH));
        net.minecraft.world.entity.LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (net.minecraft.world.entity.LivingEntity e : p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(eye, tip).inflate(1))) {
            if (e == p || !e.isAlive() || e.isSpectator() || !e.isPickable() || !e.attackable()) continue;
            var hit = e.getBoundingBox().inflate(0.3).clip(eye, tip);
            if (hit.isEmpty()) continue;
            double distance = hit.get().distanceToSqr(eye);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = e;
            }
        }
        if (best == null) return null;
        double toward = toward(p, best);
        if (toward < CrownTuning.BRACE_MIN_SPEED) return null;
        float damage = (float) (CrownTuning.SPEAR_DAMAGE + spearBonus(toward));
        if (!best.hurt(p.damageSources().playerAttack(p), damage)) return null;
        best.knockback(0.4 + 0.4 * Math.min(2, toward), -look.x, -look.z);
        best.hurtMarked = true;
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        p.serverLevel().playSound(null, best.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1f, 1.2f);
        h.spent = true;
        p.stopUsingItem();
        return best;
    }

    /** The hammer's shockwave, from the ground at {@code at}. */
    public static void shockwave(ServerPlayer p, Vec3 at) {
        ZeroHook.burst(p, Ability.GLACIATE, at, -1, CrownTuning.SHOCK_RADIUS, CrownTuning.SHOCK_DAMAGE, CrownTuning.SHOCK_DAMAGE,
                CrownTuning.SHOCK_SLOW_TICKS, 0.1f);
        p.serverLevel().playSound(null, BlockPos.containing(at), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1f, 1.1f);
    }
}
