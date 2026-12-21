package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.entity.SingularityMissile;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.HorizonLock;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A shoulder-fired launcher, fire-and-forget like a Javelin. Hold use to look through the sight and let {@link HorizonLock}
 * lock on; let go to fire. A locked missile hunts its target. Without a lock, it goes wherever the wielder keeps looking.
 * It fires Singularity Missiles, each a black hole. Sneak as you fire (or run out of missiles) and it fires an Ender Pearl
 * instead: a straight shot that bursts small and leaves a hole that pulls for a moment, on a much shorter cooldown.
 */
public final class EventHorizonItem extends Item implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public EventHorizonItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    /** What the launcher can fire. */
    public enum Round { MISSILE, PEARL }

    /** The round that goes next: sneaking asks for a pearl, otherwise a missile, and whichever is carried if not both; null for neither. */
    public static @Nullable Round round(boolean sneaking, boolean missiles, boolean pearls) {
        if (sneaking && pearls) return Round.PEARL;
        if (missiles) return Round.MISSILE;
        return pearls ? Round.PEARL : null;
    }

    public static @Nullable Round next(Player player) {
        if (player.hasInfiniteMaterials()) return player.isShiftKeyDown() ? Round.PEARL : Round.MISSILE;
        return round(player.isShiftKeyDown(), player.getInventory().contains(ModRegistries.SINGULARITY_MISSILE.get().getDefaultInstance()),
                player.getInventory().contains(Items.ENDER_PEARL.getDefaultInstance()));
    }

    private static boolean loaded(Player player) {
        return next(player) != null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!loaded(player)) {
            level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8f, 0.8f);
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer server) HorizonLock.begin(server);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof ServerPlayer player) HorizonLock.track(player);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) return;
        if (!loaded(player)) {
            level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8f, 0.8f);
            return;
        }
        if (next(player) == Round.PEARL) firePearl(stack, (ServerLevel) level, player);
        else fire(stack, (ServerLevel) level, player);
    }

    /** Putting the launcher away with the sight up stands down without firing. */
    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof ServerPlayer player) HorizonLock.end(player);
    }

    private static void spend(ServerPlayer player, Item item) {
        if (player.hasInfiniteMaterials()) return;
        int slot = player.getInventory().findSlotMatchingItem(item.getDefaultInstance());
        if (slot >= 0) player.getInventory().removeItem(slot, 1);
    }

    /** An Ender Pearl, straight out: no lock, a small burst and a moment's pull where it lands. */
    private void firePearl(ItemStack stack, ServerLevel level, ServerPlayer player) {
        spend(player, Items.ENDER_PEARL);
        com.hooman.hypercrown.entity.HorizonPearl pearl = new com.hooman.hypercrown.entity.HorizonPearl(level, player);
        pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, (float) WeaponTuning.PEARL_SPEED, 0.5f);
        level.addFreshEntity(pearl);
        int cooldown = WeaponTuning.PEARL_COOLDOWN;
        player.getCooldowns().addCooldown(this, cooldown);
        com.hooman.hypercrown.weapon.GunHandling.shot(player, com.hooman.hypercrown.weapon.GunHandling.EVENT_HORIZON, 1, cooldown);
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        Vec3 look = player.getLookAngle();
        double recoil = WeaponTuning.ROCKET_RECOIL * 0.3;
        player.push(-look.x * recoil, -look.y * recoil * 0.5, -look.z * recoil);
        player.hurtMarked = true;
        level.playSound(null, player.blockPosition(), SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 1.5f, 0.6f);
        level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.5f, 0.8f);
    }

    private void fire(ItemStack stack, ServerLevel level, ServerPlayer player) {
        spend(player, ModRegistries.SINGULARITY_MISSILE.get());
        SingularityMissile missile = new SingularityMissile(level, player);
        missile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, (float) WeaponTuning.ROCKET_LAUNCH_SPEED, 0);
        HorizonLock.Target lock = HorizonLock.lock(player);
        if (lock != null) {
            missile.lockOn(lock);
            com.hooman.hypercrown.weapon.WeaponAchievements.award(player, "fire_and_forget", "fired");
        }
        level.addFreshEntity(missile);
        int cooldown = WeaponTuning.pick(WeaponTuning.HORIZON_COOLDOWN, WeaponTuning.HORIZON_COOLDOWN_LIGHT);
        player.getCooldowns().addCooldown(this, cooldown);
        com.hooman.hypercrown.weapon.GunHandling.shot(player, com.hooman.hypercrown.weapon.GunHandling.EVENT_HORIZON, 0, cooldown);
        stack.hurtAndBreak(4, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        Vec3 look = player.getLookAngle();
        player.push(-look.x * WeaponTuning.ROCKET_RECOIL, 0.12 - look.y * WeaponTuning.ROCKET_RECOIL * 0.5, -look.z * WeaponTuning.ROCKET_RECOIL);
        player.hurtMarked = true;
        GemActivationHandler.requestShake(player, 8, 0.6f);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SHADOW_AMETHYST, player.getEyePosition().add(look.scale(1.8)).add(0, -0.2, 0), look,
                4f, WeaponTuning.MODE_LAUNCH, 24, level.getRandom().nextLong(), 0, null);
        level.playSound(null, player.blockPosition(), ModRegistries.MISSILE_LAUNCH.get(), SoundSource.PLAYERS, 5f, 1f);
        level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1f, 0.6f);
    }

    /** Durability changes as it fires; the gun only comes up again for a new item or slot, never dips after a shot. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return com.hooman.hypercrown.weapon.GunHandling.reequips(oldStack, newStack, slotChanged);
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
