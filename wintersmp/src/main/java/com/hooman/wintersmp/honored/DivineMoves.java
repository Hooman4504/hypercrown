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
    static int chainSeconds(DivineData d) { return d.weakened?18:8; }
    static int wardSeconds(DivineData d) { return d.weakened?30:10; }

    static String instructions(DivineData d) {
        return "Right-click pulls foes. Shift to pull yourself. Shift + left-click, then right-click through the ring. Main hand lifts, offhand grounds.";
    }

    private static String timer(String name,long until) {
        return "\n"+(until<=System.currentTimeMillis()?"+"+name+"  Ready":"-"+name+"  "+Journal.time(until));
    }

    static String timers(DivineData d) {
        return timer("Chain I",d.chainReady)+timer("Chain II",d.secondReady)+timer("Gilded Ward",d.wardReady);
    }

    private static boolean bound(ItemStack stack,DivineData.Entry q) {
        return stack.getItem() instanceof DivinityItem && stack.getCount()==1 && Trials.belongs(stack,q);
    }

    private static boolean activeHolder(ServerPlayer p,DivineData d) {
        return p!=null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isSleeping()
                && d.phase==DivineData.Phase.HUNT && d.host(p.getUUID()) && !d.complete(System.currentTimeMillis());
    }

    static boolean equipped(ServerPlayer p,DivineData d) {
        if(!activeHolder(p,d)) return false;
        var q=d.quests.get(p.getUUID());
        return bound(p.getMainHandItem(),q) || bound(p.getOffhandItem(),q);
    }

    private static void hint(ServerPlayer p,String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GOLD),true);
    }

    public static void cast(ServerPlayer p,boolean parry) {
        cast(p,parry,DivineData.get(p.server));
    }

    static void cast(ServerPlayer p,boolean parry,DivineData d) {
        int tick=p.server.getTickCount();
        boolean follow=!parry && d.wardEnd>tick && d.firstAfterWard;
        if(!equipped(p,d) || tick<d.nextInput && !follow) return;
        if(!parry) d.firstAfterWard=false;
        d.nextInput=tick+2;
        long now=System.currentTimeMillis();
        long ready=parry?d.wardReady:Math.min(d.chainReady,d.secondReady);
        if(ready>now) {
            hint(p,(parry?"Gilded Ward":"Sunline")+"  •  "+Journal.time(ready));
            return;
        }
        if(parry) {
            d.wardTarget=d.counteredBy=null;
            d.groundWard=false;
            d.firstAfterWard=true;
            d.wardReady=now+1000L*wardSeconds(d);
            d.wardEnd=tick+DivineFx.WARD_ACTIVE;
            d.wardNormal=p.getLookAngle().normalize();
            d.wardCenter=p.getEyePosition().add(d.wardNormal.scale(1.5));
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
        if(foe instanceof ServerPlayer player && (DivineRules.sanctuary(player) || DivineRules.sanctuary(p))) return false;
        if(!foe.isAlive() || foe==p || foe.isSpectator() || p.isAlliedTo(foe)) return false;
        if(foe instanceof ServerPlayer other)
            return !other.isCreative() && p.server.isPvpAllowed() && p.canHarmPlayer(other);
        return foe instanceof Enemy;
    }

    // Raw HP before vanilla reductions. The armor-dependent ceilings below apply after mitigation.
    static float chainDamage(double distance) {
        return (float)(32 + 7 * Math.clamp((distance-5)/35,0,1));
    }

    static boolean grapple(ServerPlayer p,DivineData d) {
        if(p.isPassenger() || p.isAutoSpinAttack()) return false;
        var eye=p.getEyePosition();
        var hit=WeaponTrace.look(p,eye,p.getLookAngle(),range(d),0);
        Vec3 end=hit.getLocation();
        if(hit.getType()==HitResult.Type.MISS && d.anchor!=null && d.anchorEnd>p.server.getTickCount() && d.anchorLevel==p.level().dimension()
                && WeaponTrace.inCone(eye,p.getLookAngle(),d.anchor,12)
                && eye.distanceTo(d.anchor)<=range(d)
                && p.level().clip(new net.minecraft.world.level.ClipContext(eye,d.anchor,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS) {
            end=d.anchor;
            hit=new net.minecraft.world.phys.BlockHitResult(end,net.minecraft.core.Direction.DOWN,
                    net.minecraft.core.BlockPos.containing(end),false);
            d.anchorEnd=0;
            d.anchor=null;
        }
        // A sky cast takes a real charge. A ground-level miss remains free.
        boolean air=hit.getType()==HitResult.Type.MISS;
        if(air) {
            if(p.isInWater() || p.onGround() && p.getLookAngle().y<.25) return false;
            end=eye.add(p.getLookAngle().scale(Math.min(range(d),28)));
        }
        boolean downward=!(hit instanceof EntityHitResult) && !p.onGround() && end.y<p.getY();
        if(hit.getType()==HitResult.Type.BLOCK && !downward && eye.distanceToSqr(end)<4) return false;
        if(hit instanceof EntityHitResult entity) {
            if(!(entity.getEntity() instanceof LivingEntity target) || !hostile(p,target)
                    || !target.isPushable() || !p.hasLineOfSight(target) || target.isPassenger()) return false;
            d.pullTarget=null;
            var tether=tethers.get(target);
            boolean combo=tether!=null && tether.owner.equals(p.getUUID()) && target.tickCount<tether.end;
            double distance=eye.distanceTo(end);
            if(!combo && d.wardEnd>p.server.getTickCount() && d.wardTarget==null
                    && throughRing(d.wardCenter,d.wardNormal,eye,p.getLookAngle(),distance)) {
                d.wardTarget=target;
                d.groundWard=bound(p.getOffhandItem(),d.quests.get(p.getUUID()));
                d.linkDue=p.server.getTickCount()+DivineFx.GATE_TRAVEL;
                d.linkDistance=distance;
                d.landingEnd=0;
                d.slamming=d.airborne=d.reboundQueued=false;
                DivineFx.send(p,DivineFx.THREAD,d.wardCenter.subtract(d.wardNormal.scale(1.5)),d.wardCenter,target.getId());
                p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.PLAYERS,.85f,1.05f);
                return true;
            }
            if(hitChain(p,target,distance,combo,combo && tether.pin) && target.isAlive()) {
                if(combo) {
                    release(target);
                    DivineFx.send(p,DivineFx.UNBIND,target.position(),end,target.getId());
                }
                if(!combo && p.isShiftKeyDown()) {
                    reels.remove(target);
                    d.pullTarget=target;
                    d.pullEnd=p.server.getTickCount()+(d.weakened?14:20);
                    pullCaster(p,d);
                } else {
                    reels.put(target,new Reel(p,target.tickCount+20,d.weakened,false,d,d.moveSession));
                    reel(target,reels.get(target));
                }
            }
            d.landingEnd=0;
            d.slamming=d.airborne=d.reboundQueued=false;
        } else {
            d.pullTarget=null;
            Vec3 dir=end.subtract(eye).normalize();
            double distance=eye.distanceTo(end);
            // A normal dive stays in flight. Commit to a landing only on a crouched dive.
            boolean high=downward && p.getY()-end.y>=8;
            boolean glide=p.isFallFlying() && !(high && p.isShiftKeyDown());
            if(!glide && p.isFallFlying()) p.stopFallFlying();
            d.grapplePeak=p.getY();
            d.slamming=high && !glide;
            d.reboundQueued=high && p.isShiftKeyDown();
            Vec3 launch=glide ? dir.scale(pullSpeed(distance,d.weakened)) : launch(dir,distance,d.weakened,d.slamming);
            if(!d.weakened && !p.onGround()) {
                boolean linked=d.landingEnd>p.server.getTickCount() || d.reboundEnd>p.server.getTickCount();
                Vec3 incoming=linked && !glide?d.carry:p.getDeltaMovement();
                launch=redirect(launch,incoming);
            }
            d.carry=launch.multiply(1,0,1);
            d.lastGrapplePos=p.position();
            p.setDeltaMovement(launch);
            if(d.slamming) {
                p.fallDistance=0;
            }
            p.hurtMarked=true;
            d.landingEnd=glide?0:p.server.getTickCount()+75;
            d.airborne=!glide && !p.onGround();
        }
        DivineFx.send(p,DivineFx.CHAIN,eye.add(0,-.32,0),end,
                hit instanceof EntityHitResult e ? e.getEntity().getId() : air ? -1 : 0);
        p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.PLAYERS,.85f,1.05f);
        return true;
    }

    static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> CHAIN_DAMAGE=
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,WinterSmp.id("sunline"));

    private static final net.minecraft.resources.ResourceLocation PIN=WinterSmp.id("sunline_pin");
    private record Tether(int end,Vec3 at,boolean pin,java.util.UUID owner,double rise,DivineData data,Object session) {}
    private record Reel(ServerPlayer owner,int end,boolean weak,boolean arc,DivineData data,Object session) {}
    private static final java.util.Map<LivingEntity,Reel> reels=new java.util.WeakHashMap<>();

    private static final class ChainHit extends net.minecraft.world.damagesource.DamageSource {
        final float limit;
        ChainHit(ServerPlayer owner,float limit) {
            super(owner.registryAccess().holderOrThrow(CHAIN_DAMAGE),owner);
            this.limit=limit;
        }
    }

    // Keep armor, resistance and defensive abilities in the vanilla damage path.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void capChain(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        if(event.getSource() instanceof ChainHit hit && event.getNewDamage()>hit.limit)
            event.setNewDamage(hit.limit);
    }

    static boolean hitChain(ServerPlayer owner,LivingEntity target,double distance,boolean combo,boolean pin) {
        float raw=combo ? (pin?45f:46.8f+2.6f*(float)Math.clamp(distance/40,0,1)) : chainDamage(distance);
        float armor=Math.clamp(target.getArmorValue()/20f,0,1);
        var protection=target.registryAccess().holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
        int levels=0;
        for(var piece:target.getArmorSlots()) levels+=piece.getEnchantmentLevel(protection);
        float toughness=(float)Math.clamp(target.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS)/12,0,1);
        float prot=Math.min(1,levels/16f);
        // HP, not hearts. Even a close opener plus the weaker finisher beats plain diamond.
        float close=.5f*(float)Math.clamp((40-distance)/35,0,1);
        float opener=12f-8f/3*armor-.5f*toughness-11f/6*prot-close;
        float finisher=pin ? 12f-4f*prot : 11.6f-4.6f*prot;
        float limit=combo?finisher:opener;
        return target.hurt(new ChainHit(owner,limit),raw);
    }

    static Vec3 tow(Vec3 delta,boolean weak) {
        double speed=Math.min(weak?1.3:3.45,delta.length()*.36);
        Vec3 v=delta.normalize().scale(speed);
        return v.add(0,Math.abs(delta.y)<.6?.12:0,0);
    }

    // Reeling the caster is independent of the target's movement, with no teleport or wall clipping.
    private static void pullCaster(ServerPlayer p,DivineData d) {
        LivingEntity target=d.pullTarget;
        if(target==null) return;
        Vec3 delta=target.position().subtract(p.position());
        if(p.server.getTickCount()>=d.pullEnd || p.isPassenger() || target.level()!=p.level()
                || target.isRemoved() || target.isPassenger() || !hostile(p,target)
                || delta.lengthSqr()>64*64 || !p.hasLineOfSight(target)) {
            d.pullTarget=null;
            return;
        }
        double remaining=delta.length()-1.25;
        if(remaining<=.2) {
            d.pullTarget=null;
            Vec3 axis=delta.normalize(), v=p.getDeltaMovement();
            p.setDeltaMovement(v.subtract(axis.scale(Math.max(0,v.dot(axis)))));
        } else {
            Vec3 pull=tow(delta,d.weakened);
            p.setDeltaMovement(pull.length()>remaining?pull.normalize().scale(remaining):pull);
        }
        p.hurtMarked=true;
    }

    private static void reel(LivingEntity target,Reel reel) {
        var p=reel.owner;
        Vec3 delta=p.position().subtract(target.position());
        if(reel.data.moveSession!=reel.session || target.tickCount>=reel.end || !p.isAlive() || p.isRemoved() || p.level()!=target.level()
                || !hostile(p,target) || !p.hasLineOfSight(target) || target.isPassenger()
                || delta.lengthSqr()>64*64) {
            reels.remove(target);
            return;
        }
        if(reel.arc) {
            int age=target.tickCount-(reel.end-34);
            if(age<20) return;
            if(age<28) {
                Vec3 flat=delta.multiply(1,0,1);
                double speed=Math.min(reel.weak?1.3:2.6,Math.max(0,flat.length()-.85)/(28-age));
                target.setDeltaMovement(flat.normalize().scale(speed).add(0,.64-(age-20)*.17,0));
                target.hurtMarked=true;
                return;
            }
        }
        // Brake at the front face of the ward instead of coasting through its caster.
        double remaining=delta.length()-1.65;
        if(remaining<=.1) {
            reels.remove(target);
            Vec3 velocity=target.getDeltaMovement();
            Vec3 axis=delta.normalize();
            if(velocity.dot(axis)>0) {
                target.setDeltaMovement(velocity.subtract(axis.scale(velocity.dot(axis))));
                target.hurtMarked=true;
            }
            return;
        }
        Vec3 pull=tow(delta,reel.weak);
        target.setDeltaMovement(pull.length()>remaining ? pull.normalize().scale(remaining) : pull);
        target.hurtMarked=true;
        target.fallDistance=0;
    }

    private static void release(LivingEntity target) {
        tethers.remove(target);
        reels.remove(target);
        var jump=target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
        if(jump!=null) jump.removeModifier(PIN);
    }
    private static final java.util.Map<LivingEntity,Tether> tethers=new java.util.WeakHashMap<>();

    static void bind(ServerPlayer p,DivineData d,LivingEntity target,boolean pin) {
        if(!reachableFromWard(p,d,target)) return;
        var point=target.position();
        double height=0;
        if(!pin) {
            // Keep the anchor fixed, with room for the body to pass above it.
            int clear=0;
            double goal=9+anchorOffset(target.getBbHeight())+8-target.getBbHeight()*.5;
            while(clear<goal && target.level().noCollision(target,target.getBoundingBox().move(0,clear+1,0))) clear++;
            height=Math.min(goal,clear);
            point=point.add(0,Math.min(9,Math.max(0,clear-4)),0);
        }
        release(target);
        if(pin) reels.put(target,new Reel(p,target.tickCount+34,d.weakened,true,d,d.moveSession));
        tethers.put(target,new Tether(target.tickCount+(pin?DivineFx.PIN_TICKS:DivineFx.HANG_TICKS),
                target.position().add(0,height,0),pin,p.getUUID(),height,d,d.moveSession));
        target.setDeltaMovement(0,pin?0:Math.min(3.25,height*.32),0);
        target.hurtMarked=true;
        var world=p.serverLevel();
        world.playSound(null,target.blockPosition(),SoundEvents.CHAIN_PLACE,SoundSource.PLAYERS,.85f,pin?.87f:1.18f);
        world.playSound(null,target.blockPosition(),SoundEvents.TRIPWIRE_CLICK_ON,SoundSource.PLAYERS,.6f,1.1f);
        if(!pin) world.playSound(null,target.blockPosition(),SoundEvents.FISHING_BOBBER_RETRIEVE,SoundSource.PLAYERS,.8f,.85f);
        DivineFx.send(p,pin?DivineFx.SEAL:DivineFx.SKY,d.wardCenter,point,target.getId());
    }

    static double anchorOffset(double height) { return height+1.5+12*.094; }

    // Three diminishing drops over five seconds. The first stretches nearly
    // to the ground, the last releases into free fall. All stops are relative
    // to the available clearance so a low ceiling cannot drive a player underground.
    private static final double[] ROPE_STOPS={0,.92,.27,.80,.44,.68};
    static double sag(int tick,double rise) {
        double phase=Math.clamp((tick-8)/18.4,0,5);
        int i=Math.min(4,(int)phase);
        double u=.5-.5*Math.cos((phase-i)*Math.PI);
        return rise*(ROPE_STOPS[i]+(ROPE_STOPS[i+1]-ROPE_STOPS[i])*u);
    }

    @SubscribeEvent
    public static void tether(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if(event.getEntity() instanceof net.minecraft.world.entity.projectile.windcharge.WindCharge charge
                && charge.getOwner() instanceof ServerPlayer owner && !charge.isRemoved()
                && boost(owner,DivineData.get(owner.server),charge.position(),charge.position().add(charge.getDeltaMovement()))) {
            charge.discard();
            event.setCanceled(true);
            return;
        }
        if(!(event.getEntity() instanceof LivingEntity target) || !(target.level() instanceof net.minecraft.server.level.ServerLevel world)) return;
        var reel=reels.get(target);
        if(reel!=null) reel(target,reel);
        var effect=tethers.get(target);
        if(effect==null) return;
        var jump=target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
        var offset=effect.at.subtract(target.position());
        if(effect.data.moveSession!=effect.session || target.tickCount>=effect.end || (!effect.pin && (offset.horizontalDistanceSqr()>100 || Math.abs(offset.y)>effect.rise+5)) || !target.isAlive()
                || target instanceof ServerPlayer player && DivineRules.sanctuary(player)) {
            tethers.remove(target);
            if(jump!=null) jump.removeModifier(PIN);
            return;
        }
        int remaining=effect.end-target.tickCount;
        int elapsed=(effect.pin?DivineFx.PIN_TICKS:DivineFx.HANG_TICKS)-remaining;
        if(effect.pin && elapsed==20) {
            world.playSound(null,target.blockPosition(),SoundEvents.CHAIN_BREAK,SoundSource.PLAYERS,.85f,1.25f);
            world.playSound(null,target.blockPosition(),SoundEvents.FISHING_BOBBER_RETRIEVE,SoundSource.PLAYERS,.7f,.9f);
        }
        if(!effect.pin && (elapsed==8 || elapsed==45 || elapsed==82))
            world.playSound(null,target.blockPosition(),SoundEvents.CHAIN_PLACE,SoundSource.PLAYERS,elapsed==8?.62f:.34f,1.1f);
        if(elapsed==3 || elapsed==7 || elapsed==12)
            world.playSound(null,target.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.PLAYERS,.6f-elapsed*.025f,.9f+elapsed*.035f);
        if(effect.pin) {
            if(jump!=null && jump.getModifier(PIN)==null)
                jump.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(PIN,-1,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else {
            double dy=offset.y-sag(elapsed,effect.rise);
            double vy=Math.clamp(dy*.86,-2.2,3.25);
            target.setDeltaMovement(offset.x*.36,vy,offset.z*.36);
            target.hurtMarked=true;
            target.fallDistance=0;
        }
    }

    private static void anchor(ServerPlayer p,DivineData d) {
        if(d.anchor==null) return;
        if(d.anchorEnd<=p.server.getTickCount() || d.anchorLevel!=p.level().dimension()) {
            d.anchorEnd=0;
            d.anchor=null;
            return;
        }
        if(p.tickCount%2!=0) return;
        var a=d.anchor;
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,a.x,a.y,a.z,2,.06,.06,.06,0);
        for(int i=0;i<8;i++) {
            double angle=i*Math.PI/4+p.tickCount*.13;
            p.serverLevel().sendParticles(ParticleTypes.WAX_ON,a.x+.65*Math.cos(angle),a.y+.25*Math.sin(angle*2),
                    a.z+.65*Math.sin(angle),1,0,0,0,0);
        }
    }

    private static double pullSpeed(double distance,boolean weak) {
        // Keep longer pulls distinct across the full 56-block range. Leave room
        // below the vanilla velocity packet's per-axis limit.
        return weak?Math.min(1.1,distance*.27):Math.min(3.8,.17+.14*distance/(1+.021*distance));
    }

    static Vec3 launch(Vec3 dir,double distance,boolean weak,boolean slam) {
        double speed=pullSpeed(distance,weak);
        double lift=Math.clamp(dir.y*speed+.44,-.45,weak?1.16:Math.min(2.75,Math.sqrt(.19*distance)));
        return new Vec3(dir.x*speed,slam?-2.35:lift,dir.z*speed);
    }

    static Vec3 redirect(Vec3 pull,Vec3 incoming) {
        if(incoming==null || incoming.horizontalDistanceSqr()>16) return pull;
        Vec3 flat=pull.multiply(1,0,1);
        Vec3 drift=incoming.multiply(1,0,1);
        // Remove opposing momentum on a turn, retain lateral drift and some speed.
        Vec3 axis=flat.normalize();
        drift=drift.subtract(axis.scale(Math.min(0,drift.dot(axis))));
        Vec3 combined=flat.add(drift.scale(.48));
        if(combined.length()>3.8) combined=combined.normalize().scale(3.8);
        return combined.add(0,pull.y,0);
    }

    static Vec3 aimRebound(Vec3 carry,float yaw,float pitch,boolean weak) {
        var kick=rebound(carry,yaw,weak);
        double scale=.10+.90*Math.cos(Math.toRadians(Math.clamp(pitch,-90,90)));
        return kick.multiply(scale,1,scale);
    }

    static Vec3 rebound(Vec3 carry,float yaw,boolean weak) {
        Vec3 flat=carry==null?Vec3.ZERO:carry.multiply(1,0,1);
        if(weak) return (flat.length()>.8?flat.normalize().scale(.8):flat).add(0,.74,0);
        // Yaw still gives a stable heading when aiming directly at the ground.
        Vec3 forward=Vec3.directionFromRotation(0,yaw);
        Vec3 kick=forward.scale(3.2).add(flat);
        if(kick.length()>3.85) kick=kick.normalize().scale(3.85);
        return kick.add(0,1.76,0);
    }

    static void tick(ServerPlayer p,DivineData d) {
        int tick=p.server.getTickCount();
        if(!activeHolder(p,d)) { d.clearMoves(); return; }
        // Once fired, the ring owns the shot, including its hand and counter result.
        if(d.linkDue!=0 && tick>=d.linkDue) finishLink(p,d);
        if(!equipped(p,d)) {
            if(d.linkDue==0 && !canBoost(p,d)) d.clearInputs();
            return;
        }
        anchor(p,d);
        pullCaster(p,d);
        if(tick>=d.wardEnd && d.linkDue==0) {
            d.wardEnd=0;
            d.wardTarget=d.counteredBy=null;
        }
        else if(tick<d.wardEnd && d.counteredBy==null) intercept(p,d);
        if(tick>=d.landingEnd || p.isPassenger() || p.isFallFlying() || p.isInWater()) {
            d.landingEnd=0;
            d.reboundQueued=false;
            return;
        }
        // Remote players send positions. Their server velocity can be zero on the impact tick.
        boolean descending=d.lastGrapplePos==null ? p.getDeltaMovement().y<0 : p.getY()<d.lastGrapplePos.y;
        if(d.lastGrapplePos!=null) {
            Vec3 step=p.position().subtract(d.lastGrapplePos).multiply(1,0,1);
            if(step.lengthSqr()>16) d.carry=Vec3.ZERO;
            else if(!p.onGround() && (step.lengthSqr()>.0001 || p.horizontalCollision || descending)) d.carry=step;
        }
        d.lastGrapplePos=p.position();
        if(!p.onGround()) {
            d.airborne=true;
            d.grapplePeak=Math.max(d.grapplePeak,p.getY());
            if(d.grapplePeak-p.getY()>=8 && !d.slamming && p.isShiftKeyDown() && descending) {
                d.slamming=true;
                p.setDeltaMovement((d.carry==null?Vec3.ZERO:d.carry).add(0,-2.35,0));
                p.hurtMarked=true;
            }
            if(d.slamming) {
                p.fallDistance=0;
            }
        } else if(d.airborne) {
            d.landingEnd=0;
            boolean bounce=d.reboundQueued || p.isShiftKeyDown();
            d.reboundQueued=false;
            if(d.grapplePeak-p.getY()<8) {
                d.slamming=false;
                return;
            }
            if(d.slamming || bounce) {
                DivineRules.slam(p,d);
                p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),SoundSource.PLAYERS,.62f,.75f);
                d.slamming=false;
                // The landing is consumed above. Refund only the charge that created it.
                refund(d,System.currentTimeMillis());
                status(p,d);
                if(!bounce) return;
                d.bouncing=false;
                d.reboundY=p.getY();
                d.reboundLevel=p.level().dimension();
                d.reboundEnd=tick+55;
                var kick=aimRebound(d.carry,p.getYRot(),p.getXRot(),d.weakened);
                d.carry=kick.multiply(1,0,1);
                p.setDeltaMovement(kick);
                p.hurtMarked=true;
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
            if(d.landingEnd==0 && d.lastGrapplePos!=null) {
                var step=p.position().subtract(d.lastGrapplePos).multiply(1,0,1);
                d.carry=step.lengthSqr()>16?Vec3.ZERO:step;
                d.lastGrapplePos=p.position();
            }
            d.bouncing=true;
            p.fallDistance=reboundFall(p.fallDistance,d.reboundY,p.getY());
        } else if(d.bouncing) d.reboundEnd=0;
    }

    // Match the inner ring, not the larger projectile shield. Extend a close hit's
    // aim ray to the ring plane so a target in front of the disk still links.
    static boolean throughRing(Vec3 center,Vec3 normal,Vec3 eye,Vec3 aim,double distance) {
        if(center==null || normal==null) return false;
        double facing=aim.dot(normal);
        if(facing<=.001) return false;
        double travel=center.subtract(eye).dot(normal)/facing;
        return travel>=0 && travel<=Math.max(distance,1.85)
                && eye.add(aim.scale(travel)).distanceToSqr(center)<=DivineFx.GATE_RADIUS*DivineFx.GATE_RADIUS;
    }

    // The visible disk stays where it was cast. Clip incoming paths to its front face.
    static Vec3 crossing(Vec3 center,Vec3 normal,Vec3 start,Vec3 end) {
        if(center==null || normal==null) return null;
        double a=start.subtract(center).dot(normal), b=end.subtract(center).dot(normal);
        if(a<0 || b>0 || a-b<1e-6) return null;
        Vec3 point=start.lerp(end,a/(a-b));
        return point.distanceToSqr(center)<=DivineFx.WARD_RADIUS*DivineFx.WARD_RADIUS?point:null;
    }

    static void refund(DivineData d,long now) {
        long ready=d.usedSecond?d.secondReady:d.chainReady;
        if(ready<=now || Math.min(d.refundA,d.refundB)>now) return;
        long until=now+1000L*chainSeconds(d);
        if(d.refundA<=now) d.refundA=until;
        else d.refundB=until;
        if(d.usedSecond) d.secondReady=0;
        else d.chainReady=0;
        d.setDirty();
    }

    public static void strikeWard(ServerPlayer p) {
        var d=DivineData.get(p.server);
        if(!equipped(p,d)) return;
        Vec3 eye=p.getEyePosition();
        boost(p,d,eye,eye.add(p.getLookAngle().scale(3)));
    }

    private static boolean canBoost(ServerPlayer p,DivineData d) {
        if(p==null || !p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping()
                || d.phase!=DivineData.Phase.HUNT || !d.host(p.getUUID()) || d.complete(System.currentTimeMillis())
                || d.wardEnd<=p.server.getTickCount() || d.counteredBy!=null || d.wardTarget!=null
                || d.wardCenter==null || p.distanceToSqr(d.wardCenter)>25) return false;
        if(equipped(p,d)) return true;
        var q=d.quests.get(p.getUUID());
        for(var item:p.getInventory().items) if(bound(item,q)) return true;
        return false;
    }

    // The caster's own charge crosses the ward from behind. Consume it once, with
    // no reflected damage, healing, enemy counter credit or free chain charge.
    static boolean boost(ServerPlayer p,DivineData d,Vec3 from,Vec3 to) {
        if(!canBoost(p,d)) return false;
        var hit=crossing(d.wardCenter,d.wardNormal,to,from);
        if(hit==null || !WeaponTrace.clearLine(p.level(),from,hit,p)) return false;
        // Recoil is radial. Keep pitch, including a downward dash off an overhead ward.
        var away=p.getEyePosition().subtract(hit);
        if(away.lengthSqr()<1e-6) away=d.wardNormal.reverse();
        p.setDeltaMovement(away.normalize().scale(d.weakened?1.75:2.5));
        p.hurtMarked=true;
        p.fallDistance=0;
        d.wardEnd=0;
        d.firstAfterWard=false;
        d.landingEnd=d.reboundEnd=0;
        d.pullTarget=null;
        d.airborne=d.slamming=d.reboundQueued=false;
        DivineFx.send(p,DivineFx.COUNTER,hit,hit);
        p.serverLevel().sendParticles(ParticleTypes.GUST,hit.x,hit.y,hit.z,3,.2,.2,.2,0);
        p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.WIND_CHARGE_BURST.value(),SoundSource.PLAYERS,.85f,1f);
        return true;
    }

    private static void intercept(ServerPlayer p,DivineData d) {
        if(d.wardCenter==null) return;
        var area=new net.minecraft.world.phys.AABB(d.wardCenter,d.wardCenter).inflate(6);
        for(var shot:p.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,area)) {
            if(!(shot instanceof net.minecraft.world.entity.projectile.AbstractArrow)
                    && !(shot instanceof net.minecraft.world.entity.projectile.ThrownPotion)) continue;
            if(shot.getOwner() instanceof LivingEntity foe && redirect(shot,foe,p,shot.position().add(shot.getDeltaMovement()))) return;
        }
    }

    private static boolean reachableFromWard(ServerPlayer p,DivineData d,LivingEntity target) {
        if(target==null || target.level()!=p.level() || target.isRemoved() || target.isPassenger()
                || !hostile(p,target)) return false;
        Vec3 source=d.wardCenter==null?p.getEyePosition():d.wardCenter;
        return source.distanceTo(target.getEyePosition())<=range(d)+3
                && WeaponTrace.clearLine(p.level(),source,target.getEyePosition(),p);
    }

    private static void finishLink(ServerPlayer p,DivineData d) {
        d.linkDue=0;
        var target=d.wardTarget;
        if(!reachableFromWard(p,d,target) || !hitChain(p,target,d.linkDistance,false,false) || !target.isAlive()) {
            d.wardTarget=null;
            return;
        }
        if(d.groundWard || d.counteredBy==target) {
            bind(p,d,target,d.groundWard);
            if(d.counteredBy==target) resolveWard(p,d,target);
        } else {
            release(target);
            target.setDeltaMovement(0,1.38,0);
            target.hurtMarked=true;
            DivineFx.send(p,DivineFx.LINK,d.wardCenter,target.getEyePosition());
        }
    }

    static void resolveWard(ServerPlayer p,DivineData d,LivingEntity foe) {
        var target=d.wardTarget;
        if(target!=foe) return;
        if(!d.groundWard) return;
        var seal=tethers.get(foe);
        if(seal!=null && seal.pin && seal.owner.equals(p.getUUID()) && seal.end>foe.tickCount
                && foe instanceof ServerPlayer player) {
            var charges=net.minecraft.world.item.Items.WIND_CHARGE;
            var cooldown=player.getCooldowns();
            float left=cooldown.getCooldownPercent(charges,0);
            float step=left-cooldown.getCooldownPercent(charges,1);
            if(left==0 || step>0 && left/step<99.9f) cooldown.addCooldown(charges,100);
        }
    }

    private static boolean counter(ServerPlayer p,LivingEntity foe) {
        var d=DivineData.get(p.server);
        if(d.wardEnd<=p.server.getTickCount() || !equipped(p,d) || !hostile(p,foe)
                || d.wardCenter==null || p.distanceToSqr(d.wardCenter)>25) return false;
        // Blocking consumes the defense, not the remaining time to thread a chain.
        if(d.counteredBy!=null) return false;
        d.counteredBy=foe;
        if(d.linkDue==0 && d.wardTarget==foe && !d.groundWard) bind(p,d,foe,false);
        else if(d.linkDue==0) resolveWard(p,d,foe);
        if(foe instanceof ServerPlayer other) Combat.tag(p,other);
        DivineFx.send(p,DivineFx.COUNTER,d.wardCenter,d.wardCenter);
        DivineFx.send(p,DivineFx.LINK,d.wardCenter,foe.getEyePosition());
        p.heal(5);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,160,2));
        p.addEffect(new MobEffectInstance(MobEffects.WEAVING,300));
        var eye=p.getEyePosition();
        var ceiling=p.level().clip(new net.minecraft.world.level.ClipContext(eye,eye.add(0,d.weakened?10:16,0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
        var point=ceiling.getLocation().add(0,-.6,0);
        if(point.y>eye.y+2) {
            d.anchor=point;
            d.anchorLevel=p.level().dimension();
            d.anchorEnd=p.server.getTickCount()+240;
        }
        status(p,d);
        d.setDirty();
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,p.getX(),p.getY()+1,p.getZ(),18,.45,.45,.45,.08);
        p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.SHIELD_BLOCK,SoundSource.PLAYERS,.85f,1.3f);
        hint(p,d.anchor==null?"Parried":"Parried  •  Grapple the star above");
        return true;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void parry(LivingIncomingDamageEvent e) {
        if(!(e.getEntity() instanceof ServerPlayer p) || e.getAmount()<=0) return;
        var hit=e.getSource();
        if(!(hit.is(DamageTypes.PLAYER_ATTACK) || hit.is(DamageTypes.MOB_ATTACK)
                || hit.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) return;
        if(!(hit.getDirectEntity() instanceof LivingEntity foe) || !p.hasLineOfSight(foe)
                || !blockingMelee(p,foe) || !counter(p,foe)) return;
        e.setCanceled(true);
        var weapon=foe.getMainHandItem();
        if(weapon.isDamageableItem()) weapon.hurtAndBreak(25,foe,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        foe.hurt(p.damageSources().thorns(p),e.getAmount());
    }

    private static boolean blockingMelee(ServerPlayer p,LivingEntity foe) {
        var d=DivineData.get(p.server);
        if(!d.host(p.getUUID()) || d.wardEnd<=p.server.getTickCount() || d.wardNormal==null) return false;
        Vec3 eye=p.getEyePosition(), source=foe.getEyePosition();
        if(!WeaponTrace.inCone(eye,d.wardNormal,source,75)) return false;
        // A point-blank attack can originate just inside the front of the ward.
        if(source.distanceToSqr(d.wardCenter)<=DivineFx.WARD_RADIUS*DivineFx.WARD_RADIUS) return true;
        return crossing(d.wardCenter,d.wardNormal,source,eye)!=null;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void projectile(net.neoforged.neoforge.event.entity.ProjectileImpactEvent e) {
        var shot=e.getProjectile();
        if(!(shot.getOwner() instanceof LivingEntity foe)) return;
        if(!(shot instanceof net.minecraft.world.entity.projectile.AbstractArrow)
                && !(shot instanceof net.minecraft.world.entity.projectile.ThrownPotion)) return;
        var point=e.getRayTraceResult().getLocation();
        if(e.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer victim) {
            if(redirect(shot,foe,victim,point)) e.setCanceled(true);
        } else if(shot instanceof net.minecraft.world.entity.projectile.ThrownPotion) {
            for(var victim:shot.level().getEntitiesOfClass(ServerPlayer.class,
                    new net.minecraft.world.phys.AABB(point,point).inflate(4,2,4))) {
                if(victim.distanceToSqr(point)<16 && redirect(shot,foe,victim,point)) {
                    e.setCanceled(true);
                    return;
                }
            }
        }
    }

    private static boolean redirect(net.minecraft.world.entity.projectile.Projectile shot,LivingEntity foe,ServerPlayer p,Vec3 end) {
        if(shot.level().isClientSide || foe==p) return false;
        var d=DivineData.get(p.server);
        if(!d.host(p.getUUID()) || d.wardEnd<=p.server.getTickCount()) return false;
        Vec3 contact=crossing(d.wardCenter,d.wardNormal,shot.position(),end);
        if(contact==null || !WeaponTrace.clearLine(shot.level(),shot.position(),contact,shot) || !counter(p,foe)) return false;
        Vec3 start=contact.add(d.wardNormal.scale(.1));
        Vec3 aim=foe.getEyePosition().subtract(start);
        shot.setOwner(p);
        shot.setPos(start);
        shot.setDeltaMovement(aim.normalize().scale(Math.max(1.6,shot.getDeltaMovement().length())));
        shot.hurtMarked=true;
        return true;
    }
}
