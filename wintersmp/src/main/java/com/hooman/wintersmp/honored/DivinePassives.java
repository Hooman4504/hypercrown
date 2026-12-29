package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.function.BooleanSupplier;

/** The hunt's offhand stance. Read Shift at the instant of each hit, independently of Haste. */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class DivinePassives {
    private DivinePassives() {}

    public static boolean active(Player player) {
        if (!(player instanceof ServerPlayer p) || !p.isShiftKeyDown()) return false;
        var gem = p.getOffhandItem();
        if (!(gem.getItem() instanceof DivinityItem) || gem.getCount() != 1) return false;
        var d = DivineData.get(p.server);
        return DivineMoves.equipped(p, d) && Trials.belongs(gem, d.quests.get(p.getUUID()));
    }

    @SubscribeEvent
    public static void haste(PlayerTickEvent.Pre event) {
        var p = event.getEntity();
        if (!active(p)) return;
        var existing = p.getEffect(MobEffects.DIG_SPEED);
        if (existing != null && (existing.getAmplifier() > 1
                || existing.getAmplifier() == 1 && !existing.endsWithin(1))) return;
        // Vanilla decrements the duration immediately after Pre. The last tick expires on
        // release and restores any underlying Haste I without clearing beacon effects.
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 2, 1, true, false, true));
    }

    // The knockback event has no attacker. Carry just the target for the duration of
    // Player.attack's hurt call so shield recoil and unrelated impulses stay vanilla.
    private static final ThreadLocal<Entity> PULL_TARGET = new ThreadLocal<>();

    public static boolean melee(Player player, Entity target, BooleanSupplier hurt) {
        if (!active(player)) return hurt.getAsBoolean();
        Entity previous = PULL_TARGET.get();
        PULL_TARGET.set(target);
        try {
            return hurt.getAsBoolean();
        } finally {
            if (previous == null) PULL_TARGET.remove();
            else PULL_TARGET.set(previous);
        }
    }

    @SubscribeEvent
    public static void reverseMelee(LivingKnockBackEvent event) {
        if (event.getEntity() != PULL_TARGET.get()) return;
        event.setRatioX(-event.getRatioX());
        event.setRatioZ(-event.getRatioZ());
    }
}
