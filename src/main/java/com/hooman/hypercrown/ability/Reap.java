package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.weapon.WeaponTasks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * REAP, the Shadow Amethyst's fourth move (J while the crown is switched to it). Chains from the shadow realm bind
 * whatever the wearer is looking at, hold it fast, and snap:
 *
 * <ul>
 * <li>On a player, two small dark portals open under their feet and two chains lock around their legs: they can't move.
 * Half a second later three more portals open about them and chains bind their arms and head. More and more chain
 * spools out of the portals and floats as if there were no gravity, slowing to a stop; then it is reeled back hard,
 * and the chains snap: pieces fly off and fade, and what is left goes back into the portals.</li>
 * <li>On anything else, one portal and one chain, locked onto its body, the same way.</li>
 * <li>When they snap, three seconds in, every Totem of Undying the target carries is destroyed, and it loses
 * {@code healthShare} (80%) of the health it has (shields included), through armour, enchantments, effects and the
 * Hypercrown's own damage reduction. A share of what is left, never all of it: REAP never kills. Bosses take at most
 * {@code bossDamageCapPercent} of their health.</li>
 * </ul>
 *
 * It takes exact aim: the target's own outline (no leeway) within {@code range} blocks, with nothing in the way, not even
 * another creature, so it is easy to miss far off. A miss costs nothing; there is no wind-up. The gem rules decide who
 * can be taken (not teammates, pets, villagers, creative players, anyone in the shadows or in a protected place with
 * {@code shieldEntitiesInProtectedAreas}); with PvP off, players can't be. The Time Quartz's invincibility (the crown
 * passive: the moment after a hit) holds off the snap: the chains still snap, but nothing is taken and the totems stay.
 */
public final class Reap {
    private Reap() {}

    /** Its damage type: through armour, enchantments, shields, effects and the moment after a hit (see the tags). */
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("reap"));
    private static final ResourceLocation ROOT = HypercrownMod.id("reap_root");

    /** What the wearer is aiming at exactly, within reach and with nothing in the way: the nearest creature on the line, or null. */
    public static @Nullable LivingEntity aimedAt(ServerPlayer wearer) {
        double range = HypercrownConfig.REAP_RANGE.get();
        Vec3 eye = wearer.getEyePosition(), end = eye.add(wearer.getLookAngle().normalize().scale(range));
        BlockHitResult wall = wearer.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, wearer));
        if (wall.getType() == HitResult.Type.BLOCK) end = wall.getLocation();
        AABB sweep = new AABB(eye, end).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(wearer, eye, end, sweep, entity -> entity instanceof LivingEntity living
                && living.isAlive() && !living.isSpectator() && entity != wearer
                && !(entity instanceof Player player && Shadowstalk.phased(player)), eye.distanceToSqr(end));
        return hit != null && hit.getEntity() instanceof LivingEntity target ? target : null;
    }

    /** The move key. Returns true if the chains took hold (the cooldown is spent), false for a miss or a refusal. */
    public static boolean cast(ServerPlayer wearer) {
        LivingEntity target = aimedAt(wearer);
        if (target == null || !GemTargeting.canAffect(wearer, target, false)) {
            wearer.displayClientMessage(Component.translatable("message.hypercrown.reap.none"), true);
            return false;
        }
        if (target instanceof ServerPlayer player && (!player.canHarmPlayer(wearer) || !wearer.canHarmPlayer(player))) {
            wearer.displayClientMessage(Component.translatable("message.hypercrown.reap.no_pvp"), true);
            return false;
        }
        WeaponTasks.add(bind(wearer, target));
        return true;
    }

    /** Puts the chains on a target: it is held fast at once, and the chains snap three seconds later (see {@link Binding}). */
    public static Binding bind(ServerPlayer wearer, LivingEntity target) {
        Binding binding = new Binding(wearer, target);
        binding.start();
        return binding;
    }

    /**
     * Draws REAP's chains on a target, for everyone near: two portals under the feet and three about it (or one under
     * it, for anything that isn't held by the limbs), each with a chain to what it holds. Nothing else happens.
     */
    public static void showChains(ServerPlayer wearer, LivingEntity target, boolean limbs) {
        Vec3 feet = target.position();
        double w = target.getBbWidth(), h = target.getBbHeight();
        float yaw = target.getVisualRotationYInDegrees();
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90), forward = Vec3.directionFromRotation(0, yaw);
        // The portals and what each chain holds, relative to the feet: legs from under the feet, then arms and head
        // from portals in random places about them: to either side and behind as the wearer sees it, never between the
        // two. Anything that isn't a player is held by one chain at its middle.
        List<Vec3> portals = new ArrayList<>(), holds = new ArrayList<>();
        if (limbs) {
            for (int side = -1; side <= 1; side += 2) {
                portals.add(right.scale(side * 0.28).add(0, 0.02, 0));
                holds.add(right.scale(side * 0.12).add(0, h * 0.18, 0));
            }
            double toWearer = Math.toDegrees(Math.atan2(-(wearer.getX() - feet.x), wearer.getZ() - feet.z));
            double armSide = 0;
            for (int i = 0; i < 3; i++) {
                double angle = (toWearer + (i == 0 ? 90 : i == 1 ? 270 : 180) + target.getRandom().nextDouble() * 50 - 25) * Mth.DEG_TO_RAD;
                double reach = 1.7 + target.getRandom().nextDouble() * 0.9;
                Vec3 portal = new Vec3(-Math.sin(angle) * reach, h * (0.45 + target.getRandom().nextDouble() * 0.85), Math.cos(angle) * reach);
                portals.add(portal);
                // Each arm's chain comes from the portal on its own side; the head's from the one behind.
                if (i == 0) armSide = portal.dot(right) >= 0 ? 1 : -1;
                Vec3 hold = i == 2 ? new Vec3(0, h * 0.88, 0) : right.scale((i == 0 ? armSide : -armSide) * w * 0.62).add(0, h * 0.64, 0);
                holds.add(hold.add(forward.scale(0.02)));
            }
        } else {
            portals.add(new Vec3(0, 0.02, 0));
            holds.add(new Vec3(0, h * 0.5, 0));
        }
        float[] tail = new float[portals.size() * 6];
        for (int i = 0; i < portals.size(); i++) {
            Vec3 p = portals.get(i), q = holds.get(i);
            tail[i * 6] = (float) p.x; tail[i * 6 + 1] = (float) p.y; tail[i * 6 + 2] = (float) p.z;
            tail[i * 6 + 3] = (float) q.x; tail[i * 6 + 4] = (float) q.y; tail[i * 6 + 5] = (float) q.z;
        }
        CrownVisuals.send(wearer, Ability.REAP, CrownVisuals.MODE_REAP, feet, new Vec3(w, h, portals.size()), 1.6f,
                CrownTuning.REAP_VISUAL_TICKS, tail);
    }

    /** One target in REAP's chains, from the binding to the snap. Ticked by {@link WeaponTasks} (or by a test). */
    public static final class Binding implements WeaponTasks.Task {
        private final ServerPlayer wearer;
        private final LivingEntity target;
        private final ServerLevel level;
        private int age;
        private boolean done;
        private @Nullable Boolean landed;

        private Binding(ServerPlayer wearer, LivingEntity target) {
            this.wearer = wearer;
            this.target = target;
            this.level = (ServerLevel) target.level();
        }

        @Override public ServerLevel level() { return level; }

        /** Whether the snap's blow landed (null until the snap). */
        public @Nullable Boolean landed() { return landed; }

        public boolean done() { return done; }

        private void start() {
            Vec3 feet = target.position();
            showChains(wearer, target, target instanceof Player);
            level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.6f, 0.5f);
            level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 0.8f, 0.6f);
            root(true);
            if (target instanceof ServerPlayer player)
                player.displayClientMessage(Component.translatable("message.hypercrown.reap.bound", wearer.getDisplayName()).withStyle(ChatFormatting.DARK_RED), true);
        }

        @Override
        public boolean tick() {
            if (done) return true;
            age++;
            if (!target.isAlive() || target.isRemoved() || target.level() != level) {
                finish();
                return true;
            }
            hold();
            Vec3 at = target.position();
            if (age == CrownTuning.REAP_ARMS_AT && target instanceof Player)
                level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.4f, 0.7f);
            if (age % 12 == 5 && age < CrownTuning.REAP_REEL_AT)
                level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.9f, 0.6f + age * 0.006f);
            if (age == CrownTuning.REAP_REEL_AT)
                level.playSound(null, at.x, at.y, at.z, SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 1.4f, 0.5f);
            if (age >= CrownTuning.REAP_SNAP_AT) {
                snap();
                finish();
                return true;
            }
            return false;
        }

        /** Held fast: no walking, jumping, flying or gliding, and no drifting (falling still happens). */
        private void hold() {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(0, Math.min(0, motion.y), 0);
            target.hurtMarked = target instanceof Player;
            if (target instanceof Player player) {
                if (player.isFallFlying()) player.stopFallFlying();
                if (player.getAbilities().flying && !player.isCreative()) {
                    player.getAbilities().flying = false;
                    player.onUpdateAbilities();
                }
            }
            if (target.isPassenger()) target.stopRiding();
        }

        private void root(boolean on) {
            for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.FLYING_SPEED)) {
                AttributeInstance instance = target.getAttribute(attribute);
                if (instance == null) continue;
                instance.removeModifier(ROOT);
                if (on) instance.addTransientModifier(new AttributeModifier(ROOT, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }

        private void finish() {
            if (done) return;
            done = true;
            root(false);
        }

        /** The snap: totems taken, then the blow (or, held off, nothing, and the totems back where they were). */
        private void snap() {
            Vec3 at = target.position();
            List<Taken> totems = takeTotems(target);
            float share = (float) (double) HypercrownConfig.REAP_HEALTH_SHARE.get();
            float before = target.getHealth() + target.getAbsorptionAmount();
            // A share of what it has, never all of it: the chains can't kill.
            float amount = Math.min(before * share, before - 0.5f);
            DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), wearer, wearer);
            boolean hit = amount > 0 && (target instanceof Player
                    ? target.hurt(source, amount)
                    : GemTargeting.hurt(target, source, amount, wearer, new GemTargeting.BossBudget()));
            landed = hit && target.getHealth() + target.getAbsorptionAmount() < before;
            if (!landed) giveBack(target, totems);
            CrownVisuals.send(wearer, Ability.REAP, CrownVisuals.MODE_REAP_SNAP, at.add(0, target.getBbHeight() * 0.5, 0),
                    new Vec3(0, 0, landed ? 1 : 0), 1.2f, 14);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.8f, landed ? 0.6f : 1.3f);
            if (landed) {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.3f, 0.7f);
                if (!totems.isEmpty()) {
                    level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.TOTEM_OF_UNDYING)),
                            at.x, at.y + 1, at.z, 18 * totems.size(), 0.3, 0.4, 0.3, 0.12);
                    level.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
                }
                if (target instanceof ServerPlayer player)
                    player.displayClientMessage(Component.translatable(totems.isEmpty() ? "message.hypercrown.reap.victim" : "message.hypercrown.reap.victim_totems",
                            wearer.getDisplayName(), totems.size()).withStyle(ChatFormatting.DARK_RED), true);
            } else {
                wearer.displayClientMessage(Component.translatable("message.hypercrown.reap.held_off", target.getDisplayName()), true);
            }
        }

        /** The server is stopping: the target is let go. */
        @Override
        public void release() {
            finish();
        }
    }

    // ------------------------------------------------------------------ totems

    /** A totem taken from a player's inventory slot, or (slot -1) from a creature's equipment {@code equipment}. */
    private record Taken(int slot, @Nullable EquipmentSlot equipment, ItemStack stack) {}

    /** Takes every Totem of Undying a creature carries (a player's whole inventory; anyone else's hands and armour). */
    private static List<Taken> takeTotems(LivingEntity target) {
        List<Taken> taken = new ArrayList<>();
        if (target instanceof Player player) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.is(Items.TOTEM_OF_UNDYING)) continue;
                taken.add(new Taken(slot, null, stack.copy()));
                inventory.setItem(slot, ItemStack.EMPTY);
            }
            return taken;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = target.getItemBySlot(slot);
            if (!stack.is(Items.TOTEM_OF_UNDYING)) continue;
            taken.add(new Taken(-1, slot, stack.copy()));
            target.setItemSlot(slot, ItemStack.EMPTY);
        }
        return taken;
    }

    /** Puts totems back where they were (or anywhere, if that slot has been filled since). */
    private static void giveBack(LivingEntity target, List<Taken> taken) {
        for (Taken totem : taken) {
            if (totem.equipment() != null) {
                if (target.getItemBySlot(totem.equipment()).isEmpty()) target.setItemSlot(totem.equipment(), totem.stack());
                else target.spawnAtLocation(totem.stack());
                continue;
            }
            Inventory inventory = ((Player) target).getInventory();
            if (inventory.getItem(totem.slot()).isEmpty()) inventory.setItem(totem.slot(), totem.stack());
            else if (!inventory.add(totem.stack())) ((Player) target).drop(totem.stack(), false);
        }
    }

    /** How many Totems of Undying a player carries (for tests and messages). */
    public static int totems(Player player) {
        int count = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).is(Items.TOTEM_OF_UNDYING)) count += inventory.getItem(slot).getCount();
        return count;
    }

    /** Whether a creature is held fast by REAP right now (its root is on). */
    public static boolean rooted(LivingEntity target) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(ROOT);
    }
}
