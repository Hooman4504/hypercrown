package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.gem.RiftProfile;
import com.hooman.hypercrown.gem.VoidRift;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A scythe. Use it to hone the edge until it cuts more than air: for a while, each swing tears a small, fast rift in the
 * direction it was aimed. They wound and drag like the Void Emerald's, but leave the ground alone. Use it again while it
 * is honed to step through the last rift cut, stopping it where it is. Swings alternate between a falling and a rising
 * cut, and the stack remembers which is next, so the animation on every client and the rift's angle agree.
 */
public final class VoidReaperItem extends CrownForgedWeaponItem {
    /** Slashes lie along the swing that cut them, this many radians off level. */
    private static final double SLASH_ROLL = Math.toRadians(25);
    /** How far back from the rift's front to try, in steps, for room to stand, and how finely to try raising the feet. */
    private static final double STEP_BACK = 0.5, STEP_UP = 0.25;
    private static final float SWING_VOLUME = 1.0f, RIFT_VOLUME = 1.5f, STEP_VOLUME = 1.4f;
    /** Vanilla's sounds of a blow landing, which would otherwise play over the scythe's own. */
    private static final Set<net.minecraft.sounds.SoundEvent> REPLACED_SOUNDS = Set.of(SoundEvents.PLAYER_ATTACK_SWEEP, SoundEvents.PLAYER_ATTACK_STRONG, SoundEvents.PLAYER_ATTACK_KNOCKBACK);
    private static final Map<UUID, Long> NEXT_SWING = new HashMap<>();

    public VoidReaperItem(CrownWeaponKind kind) {
        super(kind, 2);
    }

    public static boolean sharpened(ItemStack stack) {
        return stack.has(ModRegistries.SHARPENED_UNTIL.get());
    }

    /** Whether the next swing of this scythe is a rising cut. */
    public static boolean nextCutRises(ItemStack stack) {
        return stack.getOrDefault(ModRegistries.SWING_RISES.get(), false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Neither use is a swing of the blade, so the arm is left out of it.
        if (level.isClientSide) return InteractionResultHolder.consume(stack);
        if (sharpened(stack)) {
            if (player instanceof ServerPlayer user && stepThrough(user)) player.getCooldowns().addCooldown(this, WeaponTuning.RIFT_STEP_COOLDOWN);
            else level.playSound(null, player.blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.5f, 1.4f);
            return InteractionResultHolder.consume(stack);
        }
        stack.set(ModRegistries.SHARPENED_UNTIL.get(), level.getGameTime() + WeaponTuning.SHARPEN_TICKS);
        level.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.2f, 0.7f);
        level.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.5f, 0.6f);
        return InteractionResultHolder.consume(stack);
    }

    /** Moves the player to their last rift and stops it there. False if they have no rift to go to, or no room at the end of it. */
    private static boolean stepThrough(ServerPlayer player) {
        VoidRift rift = VoidRift.latestSlash(player);
        if (rift == null) return false;
        Vec3 feet = standingRoom(player, rift);
        if (feet == null) return false;
        rift.stop();
        Vec3 from = player.getBoundingBox().getCenter();
        if (player.isPassenger()) player.stopRiding();
        player.teleportTo(feet.x, feet.y, feet.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        GemVisuals.proc(player.serverLevel(), CatastropheGem.VOID_EMERALD, from, 2.2f);
        GemVisuals.proc(player.serverLevel(), CatastropheGem.VOID_EMERALD, player.getBoundingBox().getCenter(), 2.2f);
        // Heard where you left and, separately, where you came out.
        player.level().playSound(null, from.x, from.y, from.z, ModRegistries.REAPER_BLINK.get(), SoundSource.PLAYERS, STEP_VOLUME, 1f);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModRegistries.REAPER_BLINK.get(), SoundSource.PLAYERS, STEP_VOLUME, 1f);
        return true;
    }

    /**
     * Where to put the feet so that the eyes come out on the rift's line. Against the ground they are raised until the
     * player fits; against a wall the search works back along the line, which is known to be clear.
     */
    public static @Nullable Vec3 standingRoom(ServerPlayer player, VoidRift rift) {
        double eye = player.getEyeHeight() - VoidRift.SLASH_EYE_DROP;
        for (double back = 0; back <= rift.progress(); back += STEP_BACK) {
            Vec3 point = rift.reached(back);
            for (double up = 0; up <= eye; up += STEP_UP) {
                Vec3 feet = point.subtract(0, eye - up, 0);
                if (player.level().noCollision(player, player.getBoundingBox().move(feet.subtract(player.position())))) return feet;
            }
        }
        return null;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        Long until = stack.get(ModRegistries.SHARPENED_UNTIL.get());
        if (until != null && !level.isClientSide && level.getGameTime() >= until) {
            stack.remove(ModRegistries.SHARPENED_UNTIL.get());
            // The wait starts here and not at sharpening, since a cooldown on the item would also stop it being used while honed.
            if (entity instanceof Player player) player.getCooldowns().addCooldown(this, WeaponTuning.SHARPEN_COOLDOWN - WeaponTuning.SHARPEN_TICKS);
            level.playSound(null, entity.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.4f, 1.6f);
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public void onSwing(ServerPlayer player, ItemStack stack) {
        long now = player.level().getGameTime();
        if (now < NEXT_SWING.getOrDefault(player.getUUID(), 0L)) return;
        NEXT_SWING.put(player.getUUID(), now + (long) player.getCurrentItemAttackStrengthDelay() - 2);
        boolean rises = nextCutRises(stack);
        stack.set(ModRegistries.SWING_RISES.get(), !rises);
        float pitch = 0.92f + player.getRandom().nextFloat() * 0.16f;
        if (!sharpened(stack)) {
            player.level().playSound(null, player.blockPosition(), ModRegistries.REAPER_SWING.get(), SoundSource.PLAYERS, SWING_VOLUME, pitch);
            return;
        }
        // A cut from the right hand falls from high on the right, or rises from low on the right; a roll lifts the right tip.
        double roll = (player.getMainArm() == HumanoidArm.RIGHT) == rises ? -SLASH_ROLL : SLASH_ROLL;
        VoidRift.launch(player.serverLevel(), player, player.getEyePosition().add(0, -VoidRift.SLASH_EYE_DROP, 0), player.getLookAngle(),
                HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get() * WeaponTuning.pick(1.0, WeaponTuning.SLASH_LIGHT_SCALE), 0, RiftProfile.SLASH, roll);
        com.hooman.hypercrown.weapon.WeaponAchievements.feat(player, kind());
        player.level().playSound(null, player.blockPosition(), ModRegistries.REAPER_RIFT.get(), SoundSource.PLAYERS, RIFT_VOLUME, pitch);
    }

    /** The swing's own sound is already playing by the time a blow lands, so vanilla's are not played on top of it. */
    public static void onLevelSound(PlayLevelSoundEvent.AtPosition event) {
        if (event.getLevel().isClientSide() || event.getSound() == null || !REPLACED_SOUNDS.contains(event.getSound().value())) return;
        for (Player player : event.getLevel().players()) {
            if (player.getMainHandItem().getItem() instanceof VoidReaperItem && player.position().distanceToSqr(event.getPosition()) < 1e-4) {
                event.setCanceled(true);
                return;
            }
        }
    }
}
