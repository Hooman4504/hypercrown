package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.DivineFx;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

import static com.hooman.wintersmp.network.DivineFx.*;

/** Casts stay in world space. Only the dotted trail faces the observer. */
@EventBusSubscriber(modid=WinterSmp.MODID, value=Dist.CLIENT)
public final class DivineEffects {
    private DivineEffects() {}
    private static final Vec3 UP=new Vec3(0,1,0), EAST=new Vec3(1,0,0), SOUTH=new Vec3(0,0,1);
    private static final int WHITE=0xfff8dc, PALE=0xffdf75, GOLD=0xe6a700, AMBER=0xab6b08;
    private record Cast(DivineFx fx, long born, int duration, Entity target) {}
    private static final List<Cast> active=new ArrayList<>();
    private static ClientLevel scene;
    private static long clock;

    public static void receive(DivineFx fx) {
        var level=Minecraft.getInstance().level;
        if(level==null) return;
        if(scene!=level) active.clear();
        scene=level;
        Entity target=null;
        if(fx.kind()==CHAIN && fx.item()!=0) target=level.getEntity(fx.item());
        if(fx.kind()==BIND) {
            target=level.getEntity((int)fx.end().x);
            if(target==null) return;
        }
        if(fx.kind()==RETURN) {
            var sound=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(WinterSmp.id("divine.return"));
            Minecraft.getInstance().getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,1f,.75f));
            return;
        }
        if(fx.kind()==COUNTER || fx.kind()==WARD)
            active.removeIf(c -> c.fx.caster()==fx.caster() && c.fx.kind()==WARD);
        int duration=switch(fx.kind()) {
            case CHAIN -> 15;
            case WARD -> 30;
            case SLAM -> 27;
            case BIND -> 100;
            default -> 0;
        };
        String sample=switch(fx.kind()) {
            case WARD,COUNTER -> "ward";
            case CHAIN -> "chain";
            case SLAM -> "impact";
            default -> null;
        };
        if(sample!=null) {
            var at=fx.start();
            var sound=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(WinterSmp.id("divine."+sample));
            scene.playLocalSound(at.x,at.y,at.z,sound,net.minecraft.sounds.SoundSource.PLAYERS,1f,1f,false);
        }
        if(duration>0) active.add(new Cast(fx,clock,duration,target));
        switch(fx.kind()) {
            case COUNTER -> burst(fx.start(),1.6,false);
            case WARD -> burst(fx.end(),.9,false);
            case SLAM -> burst(fx.start(),4,true);
            case LINK -> {
                int count=Math.clamp((int)Math.ceil(fx.start().distanceTo(fx.end())*8),1,160);
                for(int i=0;i<=count;i++)
                    particle(ParticleTypes.FIREWORK,fx.start().lerp(fx.end(),i/(double)count),Vec3.ZERO,20);
            }
        }
    }

    private static void particle(ParticleOptions type,Vec3 pos,Vec3 velocity,int lifetime) {
        var p=Minecraft.getInstance().particleEngine.createParticle(type,pos.x,pos.y,pos.z,0,0,0);
        if(p!=null) {
            p.setParticleSpeed(velocity.x,velocity.y,velocity.z);
            p.setLifetime(lifetime);
        }
    }

    private static void burst(Vec3 center,double radius,boolean ground) {
        var rng=scene.random;
        var floor=scene.getBlockState(BlockPos.containing(center.add(0,-.1,0)));
        var debris=new BlockParticleOption(ParticleTypes.BLOCK,floor);
        for(int i=0;i<(ground?64:15);i++) {
            double angle=rng.nextDouble()*2*Math.PI;
            Vec3 outward=new Vec3(Math.cos(angle),0,Math.sin(angle));
            Vec3 pos=center.add(outward.scale(rng.nextDouble()*radius*.65))
                    .add(0,ground?.14:(rng.nextDouble()-.5)*radius,0);
            Vec3 v=outward.scale(.03+rng.nextDouble()*(ground?.32:.10))
                    .add(0,ground?.08+rng.nextDouble()*.22:rng.nextDouble()*.18-.075,0);
            particle(ParticleTypes.FIREWORK,pos,v,14+rng.nextInt(10));
            if(ground && !floor.isAir()) particle(debris,pos,v.add(0,.17,0),13+rng.nextInt(8));
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Minecraft.getInstance().isPaused()) return;
        clock++;
        if(scene==null) return;
        if(scene!=Minecraft.getInstance().level) {
            clear();
            return;
        }
        active.removeIf(c -> clock-c.born>=c.duration || c.target!=null && !c.target.isAlive());
    }

    private static void clear() { active.clear(); scene=null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { clear(); }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if(active.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if(scene!=mc.level) return;
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye=e.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        var out=buffers.getBuffer(RenderType.debugQuads());
        for(var c:active) {
            double age=clock-c.born+partial;
            var start=c.fx.start().subtract(eye);
            var end=c.fx.end().subtract(eye);
            int alpha=(int)(255*Math.clamp((c.duration-age)/Math.min(5,c.duration*.25),0,1));
            if(alpha<=0) continue;
            switch(c.fx.kind()) {
                case WARD -> ward(out,start,end,age,alpha);
                case CHAIN -> {
                    var caster=scene.getEntity(c.fx.caster());
                    Vec3 left=new Vec3(e.getCamera().getLeftVector());
                    Vec3 up=new Vec3(e.getCamera().getUpVector());
                    // From whichever hand is free, the main one first.
                    boolean off=caster instanceof net.minecraft.world.entity.LivingEntity holder
                            && !holder.getMainHandItem().isEmpty() && holder.getOffhandItem().isEmpty();
                    boolean leftArm=caster instanceof net.minecraft.world.entity.LivingEntity living &&
                            living.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
                    int side=off!=leftArm?1:-1;
                    Vec3 hand=start;
                    if(caster!=null && caster==e.getCamera().getEntity() && !e.getCamera().isDetached()) {
                        hand=new Vec3(e.getCamera().getLookVector()).scale(.52)
                                .add(left.scale(side*.505)).add(up.scale(-.245));
                    } else if(caster!=null) {
                        hand=caster.getPosition(partial).subtract(eye).add(0,caster.getEyeHeight()-.37,0)
                                .add(Vec3.directionFromRotation(0,caster.getYRot()-90).scale(side*.29));
                    }
                    if(c.target!=null) end=c.target.getPosition(partial).subtract(eye).add(0,c.target.getBbHeight()*.57,0);
                    chain(out,hand,end,age,alpha,left,up);
                }
                case SLAM -> ring(out,start,age,alpha);
                case BIND -> {
                    var center=c.target.getPosition(partial).subtract(eye).add(0,c.target.getBbHeight()*.51,0);
                    for(int k=0;k<3;k++) {
                        double a=age*.14+k*2*Math.PI/3;
                        spear(out,center.add(.41*Math.cos(a),0,.41*Math.sin(a)),new Vec3(-Math.sin(a),0,Math.cos(a)),.048,alpha);
                    }
                }
            }
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    // One quarter of the open sun reticle, reflected around the two clear axes.
    private static final String[] QUADRANT={
            "......p", ".w..gpw", "..wag.w", "..aw.pg", ".ggww..", ".p.w.w.", "pwwgp.."
    };
    private static void ward(VertexConsumer out,Vec3 origin,Vec3 center,double age,int alpha) {
        Vec3 forward=center.subtract(origin).normalize();
        Vec3 across=right(forward),up=forward.cross(across).normalize();
        double progress=Math.clamp(age/5,0,1);
        Vec3 point=origin.lerp(center,1-.8*Math.pow(1-progress,2));
        double size=.109;
        for(int y=0;y<7;y++) for(int x=0;x<7;x++) {
            int colour=switch(QUADRANT[y].charAt(x)) {
                case 'w' -> WHITE;
                case 'p' -> PALE;
                case 'g' -> GOLD;
                case 'a' -> AMBER;
                default -> 0;
            };
            if(colour==0) continue;
            for(int sx=-1;sx<=1;sx+=2) for(int sy=-1;sy<=1;sy+=2) {
                Vec3 pixel=point.add(across.scale(sx*(7-x)*size)).add(up.scale(sy*(7-y)*size));
                square(out,pixel,across,up,size,colour,alpha);
            }
        }
        if(age<5) square(out,point,across,up,1.12,WHITE,(int)(86*(1-progress)));
    }

    private static void ring(VertexConsumer out,Vec3 start,double age,int alpha) {
        Vec3 at=start.add(0,.042,0);
        double step=(.58+.42*Math.min(1,age/3))*4/12.5;
        for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++) {
            double r=Math.hypot(x,z);
            if(r>12.45 || r<8) continue;
            int colour;
            if(r>11.4) colour=WHITE;
            else if(r>10.4) colour=PALE;
            else if(r>9.45 || Math.abs(Math.cos(4*Math.atan2(z,x)))<.35) colour=GOLD;
            else continue;
            square(out,at.add(x*step,0,z*step),EAST,SOUTH,step,colour,alpha);
        }
    }

    private static void chain(VertexConsumer out,Vec3 start,Vec3 end,double age,int alpha,Vec3 left,Vec3 up) {
        Vec3 direction=end.subtract(start).normalize();
        double length=Math.min(60,end.distanceTo(start));
        double extension=1-Math.pow(1-Math.clamp((age+.3)/2.4,0,1),2);
        double reel=Math.clamp((age-8)/7,0,1);
        double reach=length*extension*(1-reel*reel);
        if(reach<.12) return;
        Vec3 tip=start.add(direction.scale(reach));
        Vec3 across=direction.cross(tip).normalize();
        if(across.lengthSqr()<.001) across=right(direction);
        // Feed links through the hand at a fixed spacing, keeping the head locked to the target.
        // Bridge the partial link at the grip as each full link feeds out.
        double grip=.08+(reach-.08)%.22;
        bar(out,start.add(direction.scale(grip*.5)),direction,across,grip*.5,.009,PALE,alpha);
        for(int i=0;reach-i*.22>.08;i++) {
            double distance=reach-i*.22;
            Vec3 center=start.add(direction.scale(distance));
            double width=(i&1)==0?.021:.009;
            for(int sign:new int[]{-1,1}) {
                Vec3 edge=center.add(across.scale(width*sign));
                bar(out,edge,direction,across,.094,.008,sign>0?WHITE:GOLD,alpha);
                Vec3 cap=center.add(direction.scale(.111*sign));
                bar(out,cap,direction,across,.018,width,WHITE,alpha);
            }
        }
        // Bright pulses travel toward the hook on cast and back to the palm on retrieval.
        double phase=(age<8?age:16-age)*.38;
        for(double d=.35+phase%1.35;d<reach;d+=1.35)
            square(out,start.add(direction.scale(d)),left,up,.064,WHITE,alpha);
        spear(out,tip,direction,Math.min(.062,reach*.055),alpha);
        double hit=(age-2)/5;
        if(hit>=0 && hit<1) {
            for(int i=0;i<12;i++) {
                double angle=i*Math.PI/6;
                Vec3 ray=left.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3 point=tip.add(ray.scale((.16+.53*hit)*(i%2==0?1:.7)));
                square(out,point,left,up,.085*(1-hit),i%2==0?WHITE:GOLD,alpha);
            }
        }
    }

    private static void bar(VertexConsumer out,Vec3 center,Vec3 axis,Vec3 side,double length,double width,int color,int alpha) {
        for(int i=0;i<4;i++) {
            Vec3 p=center.add(axis.scale(i<2?-length:length)).add(side.scale(i==0 || i==3?-width:width));
            out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor(alpha<<24|color);
        }
    }

    private static Vec3 right(Vec3 forward) {
        return Math.abs(forward.y)>.999 ? EAST : UP.cross(forward).normalize();
    }

    /** Two crossing gold fletchings make the arrow legible along and across the shot. */
    private static void spear(VertexConsumer out,Vec3 at,Vec3 forward,double size,int alpha) {
        Vec3 side=right(forward);
        for(int plane=0;plane<2;plane++) {
            if(plane==1) side=forward.cross(side).normalize();
            for(int i=0;i<9;i++) for(int j=-5;j<=5;j++) {
                int distance=Math.abs(j);
                if(i<distance || (distance>0 && (i>distance+2 || i>6))) continue;
                int colour=i==distance?WHITE:i==distance+1?GOLD:i%2==0?PALE:AMBER;
                Vec3 pos=at.add(forward.scale((4-i)*size)).add(side.scale(j*size));
                square(out,pos,forward,side,size,colour,alpha);
            }
        }
    }

    private static void square(VertexConsumer out,Vec3 center,Vec3 a,Vec3 b,double size,int colour,int alpha) {
        double r=size*.5;
        int argb=alpha<<24 | colour;
        for(int i=0;i<4;i++) {
            double u=i<2?-r:r,v=i==0 || i==3?-r:r;
            out.addVertex((float)(center.x+a.x*u+b.x*v),(float)(center.y+a.y*u+b.y*v),
                    (float)(center.z+a.z*u+b.z*v)).setColor(argb);
        }
    }
}
