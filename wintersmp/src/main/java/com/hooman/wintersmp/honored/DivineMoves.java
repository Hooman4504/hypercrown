package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.combat.Combat;
import net.minecraft.ChatFormatting;
import com.hooman.wintersmp.network.DivineFx;
import com.hooman.wintersmp.network.DivineStatus;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;


@EventBusSubscriber(modid=WinterSmp.MODID)
public final class DivineMoves {
    private DivineMoves() {}
    static void status(ServerPlayer p,DivineData d) {
        long now=System.currentTimeMillis();
        DivineStatus.send(p,remaining(d.chainReady,now),remaining(d.secondReady,now),remaining(d.wardReady,now));
    }

    private static int remaining(long end,long now) {
        return Math.clamp((end-now+49)/50,0,1200);
    }

    static int range(DivineData d) { return d.weakened?12:56; }
    static int chainSeconds(DivineData d) { return d.weakened?18:10; }
    static int wardSeconds(DivineData d) { return d.weakened?30:18; }

    static String instructions(DivineData d) {
        return "Hold Divinitas in either hand. Move 1 pulls foes or grapples terrain ("+range(d)
                +" blocks). Aim down in air to slam. Sneak to rebound. Sneak-use to parry.";
    }

    private static String timer(String name,long until) {
        return "\n"+(until<=System.currentTimeMillis()?"+"+name+"  Ready":"-"+name+"  "+Journal.time(until));
    }

    static String timers(DivineData d) {
        return timer("Chain I",d.chainReady)+timer("Chain II",d.secondReady)+timer("Gilded Ward",d.wardReady)+timer("Bounce",d.pulseReady);
    }

    private static boolean bound(ItemStack stack,DivineData.Entry q) {
        return stack.getItem() instanceof DivinityItem && stack.getCount()==1 && Trials.belongs(stack,q);
    }

    static boolean equipped(ServerPlayer p,DivineData d) {
        if(p==null || !p.isAlive() || p.isSpectator() || p.isSleeping() || d.phase!=DivineData.Phase.HUNT
                || !d.host(p.getUUID()) || d.complete(System.currentTimeMillis())) return false;
        var q=d.quests.get(p.getUUID());
        return bound(p.getMainHandItem(),q) || bound(p.getOffhandItem(),q);
    }

    private static void hint(ServerPlayer p,String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GOLD),true);
    }

    public static void cast(ServerPlayer p,boolean parry) {
        var d=DivineData.get(p.server);
        int tick=p.server.getTickCount();
        if(!equipped(p,d) || tick<d.nextInput) return;
        d.nextInput=tick+2;
        long now=System.currentTimeMillis();
        long ready=parry?d.wardReady:Math.min(d.chainReady,d.secondReady);
        if(ready>now) {
            hint(p,(parry?"Gilded Ward":"Sunline")+"  •  "+Journal.time(ready));
            return;
        }
        if(parry) {
            d.wardReady=now+1000L*wardSeconds(d);
            d.wardEnd=tick+30;
            d.wardCenter=p.getEyePosition().add(p.getLookAngle().scale(2.15));
            DivineFx.send(p,DivineFx.WARD,p.getEyePosition(),d.wardCenter);
            p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.32f,1.2f);

        } else {
            if(!grapple(p,d)) {
                hint(p,"Sunline  •  Aim at a foe or solid ground within "+range(d)+" blocks");
                return;
            }
            d.usedSecond=d.chainReady>now;
            long deadline=now+1000L*chainSeconds(d);
            if(d.usedSecond) d.secondReady=deadline;
            else d.chainReady=deadline;
        }
        status(p,d);
        d.setDirty();
    }

    private static boolean hostile(ServerPlayer p,LivingEntity foe) {
        if(!foe.isAlive() || foe==p || foe.isSpectator() || p.isAlliedTo(foe)) return false;
        if(foe instanceof ServerPlayer other)
            return !other.isCreative() && p.server.isPvpAllowed() && p.canHarmPlayer(other);
        return foe instanceof Enemy;
    }

    static boolean grapple(ServerPlayer p,DivineData d) {
        if(p.isPassenger() || p.isFallFlying() || p.isAutoSpinAttack()) return false;
        var eye=p.getEyePosition();
        var hit=WeaponTrace.look(p,eye,p.getLookAngle(),range(d),0);
        Vec3 end=hit.getLocation();
        if(hit.getType()==HitResult.Type.MISS || eye.distanceToSqr(end)<4) return false;
        if(hit instanceof EntityHitResult entity) {
            if(!(entity.getEntity() instanceof LivingEntity target) || !hostile(p,target)
                    || !target.isPushable() || !p.hasLineOfSight(target) || target.isPassenger()) return false;
            if(target instanceof ServerPlayer other) Combat.tag(p,other);
            boolean guarded=d.wardEnd>p.server.getTickCount() && d.wardCenter!=null;
            Vec3 pull=p.position().subtract(target.position()).multiply(1,0,1);
            double speed=Math.min(1.55,Math.max(0,pull.length()-1.7)/(guarded?10:7))*(d.weakened?.65:1);
            target.setDeltaMovement(pull.normalize().scale(speed).add(0,guarded?1.08:.46,0));
            target.hurtMarked=true;
            if(guarded) {
                DivineFx.send(p,DivineFx.LINK,d.wardCenter,end);
                DivineFx.send(p,DivineFx.BIND,target.position(),new Vec3(target.getId(),0,0));
                bind(target);
                d.wardEnd=0;
                d.wardReady=0;
                DivineFx.send(p,DivineFx.COUNTER,d.wardCenter,d.wardCenter);
            }
            d.landingEnd=0;
        } else {
            Vec3 dir=end.subtract(eye).normalize();
            double distance=eye.distanceTo(end);
            d.slamming=!p.onGround() && dir.y<-.42;
            d.reboundRequested=p.isShiftKeyDown();
            Vec3 launch=launch(dir,distance,d.weakened,d.slamming);
            d.carry=launch.multiply(1,0,1);
            d.lastGrapplePos=p.position();
            p.setDeltaMovement(launch);
            if(d.slamming) {
                d.reboundRequested|=p.isShiftKeyDown();
                p.fallDistance=0;
            }
            p.hurtMarked=true;
            d.landingEnd=p.server.getTickCount()+75;
            d.airborne=!p.onGround();
        }
        DivineFx.send(p,DivineFx.CHAIN,eye.add(0,-.32,0),end,
                hit instanceof EntityHitResult e ? e.getEntity().getId() : 0);
        p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.PLAYERS,.85f,1.05f);
        return true;
    }

    private static final net.minecraft.resources.ResourceLocation BIND_ID=WinterSmp.id("divine_bind");
    private static final java.util.Map<LivingEntity,Integer> bindings=new java.util.WeakHashMap<>();
    private static void bind(LivingEntity target) {
        var jump=target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
        if(jump==null) return;
        jump.removeModifier(BIND_ID);
        jump.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(BIND_ID,-1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        bindings.put(target,target.tickCount+100);
    }

    @SubscribeEvent public static void unbind(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if(!(event.getEntity() instanceof LivingEntity target) || target.level().isClientSide || bindings.isEmpty()) return;
        Integer until=bindings.get(target);
        if(until!=null && target.tickCount>=until) {
            bindings.remove(target);
            var jump=target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
            if(jump!=null) jump.removeModifier(BIND_ID);
        }
    }

    static Vec3 launch(Vec3 dir,double distance,boolean weak,boolean slam) {
        double speed=Math.min(weak?1.1:3.55,distance*.27);
        double lift=Math.clamp(dir.y*speed+.44,-.45,weak?1.16:Math.min(2.75,Math.sqrt(.19*distance)));
        return new Vec3(dir.x*speed,slam?-2.35:lift,dir.z*speed);
    }

    static Vec3 rebound(Vec3 carry,boolean weak) {
        Vec3 flat=carry==null?Vec3.ZERO:carry.multiply(1,0,1);
        double limit=weak?.8:1.85;
        if(flat.length()>limit) flat=flat.normalize().scale(limit);
        return flat.add(0,weak?.74:1.32,0);
    }

    static void tick(ServerPlayer p,DivineData d) {
        if(!equipped(p,d)) { d.clearMoves(); return; }
        int tick=p.server.getTickCount();
        if(tick>=d.wardEnd) d.wardEnd=0;
        if(tick>=d.landingEnd || p.isPassenger() || p.isFallFlying() || p.isInWater()) {
            d.landingEnd=0;
            return;
        }
        // Remote players send positions. Their server velocity can be zero on the impact tick.
        boolean descending=d.lastGrapplePos==null ? p.getDeltaMovement().y<0 : p.getY()<d.lastGrapplePos.y;
        if(d.lastGrapplePos!=null) {
            Vec3 step=p.position().subtract(d.lastGrapplePos).multiply(1,0,1);
            if(step.lengthSqr()>16) d.carry=Vec3.ZERO;
            else if(step.lengthSqr()>.0001 || p.horizontalCollision || descending && !p.onGround()) d.carry=step;
        }
        d.lastGrapplePos=p.position();
        if(!p.onGround()) {
            d.airborne=true;
            if(!d.slamming && p.isShiftKeyDown() && descending && d.pulseReady<=System.currentTimeMillis()) {
                d.slamming=true;
                p.setDeltaMovement((d.carry==null?Vec3.ZERO:d.carry).add(0,-2.35,0));
                p.hurtMarked=true;
            }
            if(d.slamming) {
                d.reboundRequested|=p.isShiftKeyDown();
                p.fallDistance=0;
            }
        } else if(d.airborne) {
            d.landingEnd=0;
            if(d.slamming || p.isShiftKeyDown()) {
                DivineRules.slam(p,d);
                p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),SoundSource.PLAYERS,.62f,.75f);
                d.slamming=false;
                if(!(d.reboundRequested || p.isShiftKeyDown()) || d.pulseReady>System.currentTimeMillis()) return;
                d.pulseReady=System.currentTimeMillis()+1000L*DivineRules.cooldown(d);
                d.bouncing=false;
                d.reboundY=p.getY();
                d.reboundLevel=p.level().dimension();
                d.reboundEnd=tick+55;
                p.setDeltaMovement(rebound(d.carry,d.weakened));
                p.hurtMarked=true;
                if(d.usedSecond) d.secondReady=0;
                else d.chainReady=0;
                status(p,d);
            }
            d.slamming=false;
        }
    }

    // Only the height gained from the bounce is free. Landing below the
    // impact point still counts the drop below that point.
    static float reboundFall(float distance,double origin,double landing) {
        return Math.min(distance,(float)Math.max(0,origin-landing));
    }

    static void rebound(ServerPlayer p, DivineData d) {
        if(p==null || !p.isAlive() || d.reboundEnd<=p.server.getTickCount() || d.reboundLevel!=p.level().dimension()) {
            d.reboundEnd=0;
            return;
        }
        // The player may still be grounded for a few ticks before the client
        // acknowledges the velocity packet. Count only the return to ground.
        if(!p.onGround()) {
            d.bouncing=true;
            p.fallDistance=reboundFall(p.fallDistance,d.reboundY,p.getY());
        } else if(d.bouncing) d.reboundEnd=0;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void parry(LivingIncomingDamageEvent e) {
        if(!(e.getEntity() instanceof ServerPlayer p) || e.getAmount()<=0) return;
        var d=DivineData.get(p.server);
        if(d.wardEnd<=p.server.getTickCount() || !equipped(p,d)) return;
        var hit=e.getSource();
        if(!(hit.is(DamageTypes.PLAYER_ATTACK) || hit.is(DamageTypes.MOB_ATTACK)
                || hit.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) return;
        if(!(hit.getDirectEntity() instanceof LivingEntity foe) || !hostile(p,foe)
                || foe.distanceToSqr(p)>25 || !p.hasLineOfSight(foe)
                || !WeaponTrace.inCone(p.getEyePosition(),p.getLookAngle(),foe.getEyePosition(),75)) return;
        d.wardEnd=0;
        e.setCanceled(true);
        if(foe instanceof ServerPlayer other) Combat.tag(p,other);
        DivineFx.send(p,DivineFx.COUNTER,d.wardCenter,d.wardCenter);
        DivineFx.send(p,DivineFx.LINK,d.wardCenter,foe.getEyePosition());
        d.wardReady=0;
        foe.setDeltaMovement(0,d.weakened?.87:1.42,0);
        foe.hurtMarked=true;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,40,0));
        d.chainReady=Math.max(0,d.chainReady-4000);
        status(p,d);
        d.setDirty();
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,p.getX(),p.getY()+1,p.getZ(),18,.45,.45,.45,.08);
        p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.SHIELD_BLOCK,SoundSource.PLAYERS,.85f,1.3f);
        hint(p,"Parried  •  Speed I  •  Sunline "+Journal.time(d.chainReady));
    }
}
