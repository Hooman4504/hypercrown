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
        return player.isShiftKeyDown() && empowered(player);
    }

    private static boolean empowered(Player player) {
        if (!(player instanceof ServerPlayer p)) return false;
        var gem = p.getOffhandItem();
        if (!(gem.getItem() instanceof DivinityItem) || gem.getCount() != 1) return false;
        var d = DivineData.get(p.server);
        return DivineMoves.equipped(p, d) && Trials.belongs(gem, d.quests.get(p.getUUID()));
    }

    private static final net.minecraft.resources.ResourceLocation REACH=WinterSmp.id("hauling_strike");

    @SubscribeEvent public static void reach(PlayerTickEvent.Pre event) {
        if(!(event.getEntity() instanceof ServerPlayer p)) return;
        var range=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
        if(range==null) return;
        if(!empowered(p)) {
            if(range.getModifier(REACH)!=null) range.removeModifier(REACH);
        } else if(range.getModifier(REACH)==null) {
            range.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(REACH,.5,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        }
    }

    @SubscribeEvent public static void fall(net.neoforged.neoforge.event.entity.living.LivingFallEvent event) {
        if(event.getEntity() instanceof ServerPlayer p && empowered(p))
            event.setDamageMultiplier(event.getDamageMultiplier()*.3f);
    }

    @SubscribeEvent public static void armor(net.neoforged.neoforge.event.entity.living.ArmorHurtEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer p) || !empowered(p)) return;
        for(var slot:event.getArmorMap().keySet()) {
            if(p.getRandom().nextFloat()<.1f) event.setNewDamage(slot,0);
        }
    }

    // Estimate ticks left from the cooldown's linear client interpolation.
    private static final java.util.Map<Player,Integer> shieldLimit=new java.util.WeakHashMap<>();
    private static void extendShield(Player victim) {
        var cd=victim.getCooldowns();
        var shield=net.minecraft.world.item.Items.SHIELD;
        float fraction=cd.getCooldownPercent(shield,0);
        float step=fraction-cd.getCooldownPercent(shield,1);
        if(step<=0) return;
        int left=Math.round(fraction/step);
        int cap=shieldLimit.getOrDefault(victim,0);
        if(cap<=victim.tickCount) cap=victim.tickCount+left+40;
        shieldLimit.put(victim,cap);
        int duration=Math.min(left+10,cap-victim.tickCount);
        if(duration>left) cd.addCooldown(shield,duration);
    }

    @SubscribeEvent
    public static void haste(PlayerTickEvent.Pre event) {
        var p = event.getEntity();
        if(p.tickCount%100==0 && p instanceof ServerPlayer server && DivineMoves.equipped(server,DivineData.get(server.server))) {
            for(var slot:net.minecraft.world.entity.EquipmentSlot.values()) {
                var stack=p.getItemBySlot(slot);
                if(stack.isDamaged()) stack.setDamageValue(stack.getDamageValue()-1);
            }
        }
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
        if(!empowered(player)) return hurt.getAsBoolean();
        boolean disabled=target instanceof ServerPlayer victim &&
                victim.getCooldowns().isOnCooldown(net.minecraft.world.item.Items.SHIELD);
        Entity previous = PULL_TARGET.get();
        PULL_TARGET.set(active(player)?target:null);
        try {
            boolean connected=hurt.getAsBoolean();
            if(connected && disabled) extendShield((Player)target);
            return connected;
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
