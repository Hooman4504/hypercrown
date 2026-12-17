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

import java.util.List;

/**
 * A shoulder-fired launcher, fire-and-forget like a Javelin. Hold use to look through the sight and let {@link HorizonLock}
 * lock on; let go to fire. A locked missile hunts its target. Without a lock, it goes wherever the wielder keeps looking.
 * Each Ender Pearl becomes a missile, and each missile a black hole.
 */
public final class EventHorizonItem extends Item implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public EventHorizonItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    private static boolean loaded(Player player) {
        return player.hasInfiniteMaterials() || player.getInventory().contains(Items.ENDER_PEARL.getDefaultInstance());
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
        fire(stack, (ServerLevel) level, player);
    }

    /** Putting the launcher away with the sight up stands down without firing. */
    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof ServerPlayer player) HorizonLock.end(player);
    }

    private void fire(ItemStack stack, ServerLevel level, ServerPlayer player) {
        if (!player.hasInfiniteMaterials()) {
            int slot = player.getInventory().findSlotMatchingItem(Items.ENDER_PEARL.getDefaultInstance());
            if (slot >= 0) player.getInventory().removeItem(slot, 1);
        }
        SingularityMissile missile = new SingularityMissile(level, player);
        missile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, (float) WeaponTuning.ROCKET_LAUNCH_SPEED, 0);
        HorizonLock.Target lock = HorizonLock.lock(player);
        if (lock != null) {
            missile.lockOn(lock);
            com.hooman.hypercrown.weapon.WeaponAchievements.award(player, "fire_and_forget", "fired");
        }
        level.addFreshEntity(missile);
        player.getCooldowns().addCooldown(this, WeaponTuning.pick(WeaponTuning.HORIZON_COOLDOWN, WeaponTuning.HORIZON_COOLDOWN_LIGHT));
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

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
