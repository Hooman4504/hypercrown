package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.DivineGuide;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;

/**
 * The Divine Powers as the one they guide sees them: many voices in one body of light, never the same shape for long. They
 * fly as an Allay does, drifting from one spot near the player to the next, hanging there a while, and catching up when
 * left behind. They come down when the player is at the shrine and rise away when the player leaves it; elsewhere they
 * are only glimpsed ({@link DivineWatch}). Nothing of them exists on the server, and no one else sees them.
 */
@EventBusSubscriber(modid=WinterSmp.MODID,value=Dist.CLIENT)
public final class DivinePowers {
    private DivinePowers() {}

    private static final int[] VOICES=java.util.Arrays.stream(DivineTongue.Power.values()).mapToInt(power->power.color).toArray();
    private static final int WHITE=0xffffff, WARM=0xffe9b8;
    private static final int TAIL=14, POINTS=112, SHAPES=5, SHIFT=64;

    private static DivineGuide guide=DivineGuide.NONE;
    private static Vec3 at, was, speed=Vec3.ZERO, spot=Vec3.ZERO;
    private static final ArrayDeque<Vec3> tail=new ArrayDeque<>();
    private static int linger, age;
    private static double fade, faded, loud, louder, dim=1, dimmer=1, size=1, sized=1;
    private static boolean spoke;
    /** Whichever of them last spoke alone, and how far it has come forward. */
    private static int first;
    private static double forward, forwards;

    public static void receive(DivineGuide now) { guide=now; }
    static DivineGuide guide() { return guide; }

    static void clear() {
        guide=DivineGuide.NONE;
        vanish();
    }

    private static void vanish() {
        at=was=null;
        speed=Vec3.ZERO;
        fade=faded=0;
        tail.clear();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        DivineWatch.clear();
        GuideStar.clear();
        DivineVoice.clear();
    }

    /** For the screenshots. */
    public static Vec3 position() { return at; }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(p==null || mc.level==null || mc.isPaused()) return;
        // Whatever they have begun to say, they finish.
        boolean here=(guide.powers() || at!=null && DivineVoice.speaking()) && !p.isSpectator() && DivineScene.tick()<com.hooman.wintersmp.honored.Manifestation.GATHER;
        faded=fade;
        fade=Math.clamp(fade+(here?.05:-.025),0,1);
        if(fade==0) { if(at!=null) vanish(); return; }
        age++;
        if(here || at==null) fly(p); else rise();

        boolean speaking=DivineVoice.speaking();
        var alone=speaking?DivineVoice.alone():null;
        if(alone!=null && forward<.05) first=alone.ordinal();
        forwards=forward;
        forward+=((alone!=null && alone.ordinal()==first?1:0)-forward)*.12;
        louder=loud;
        loud+=((speaking?1:0)-loud)*.12;
        // While quiet they don't get in the way: whatever the player looks at shows through them.
        var to=at.subtract(p.getEyePosition());
        double aim=to.lengthSqr()<.01?1:p.getLookAngle().dot(to.normalize());
        dimmer=dim;
        dim+=((speaking?1:1-.72*DivineLight.smooth((aim-.93)/.06))-dim)*.15;
        if(age%9==0 && fade>.5 && VowScene.whole(0)>.5) spark(mc);
    }

    // ------------------------------------------------------------------ flight

    private static void fly(LocalPlayer p) {
        Vec3 eye=p.getEyePosition();
        boolean speaking=DivineVoice.speaking();
        var oath=VowScene.focus();
        sized=size;
        size+=((oath==null?1:oath.size())-size)*.05;
        if(at==null || at.distanceToSqr(eye)>40*40) {
            spot=choose(p,speaking);
            // First they come down from where the star was; after a teleport they are simply there again.
            at=was=clear(p,eye,eye.add(spot)).add(0,at==null?5:0,0);
            speed=Vec3.ZERO;
            tail.clear();
            linger=60;
        }
        if(--linger<=0 || speaking!=spoke) {
            spot=choose(p,speaking);
            linger=p.getRandom().nextInt(70)+(speaking?90:45);
        }
        spoke=speaking;
        Vec3 want=oath!=null?oath.at():clear(p,eye,eye.add(spot));
        Vec3 way=want.subtract(at);
        double far=way.length();
        if(far>.001) speed=speed.add(way.scale(Math.min(far*.02,.075+Math.max(0,far-7)*.03)/far));
        speed=speed.scale(.875).add(Math.sin(age*.083)*.0016,Math.sin(age*.19)*.0052,Math.cos(age*.061)*.0016);
        drift();
    }

    /** Back up to where they came from. */
    private static void rise() {
        speed=speed.scale(.94).add(0,.016,0);
        drift();
    }

    private static void drift() {
        was=at;
        at=at.add(speed);
        tail.addFirst(at);
        while(tail.size()>TAIL) tail.removeLast();
    }

    /** Somewhere new beside the player: ahead and to one side to speak, further round when quiet. */
    private static Vec3 choose(LocalPlayer p,boolean speaking) {
        RandomSource random=p.getRandom();
        double turn=speaking?16+random.nextDouble()*20:34+random.nextDouble()*82;
        double yaw=Math.toRadians(p.getYRot()+(random.nextBoolean()?turn:-turn));
        double out=speaking?3+random.nextDouble()*.8:2.5+random.nextDouble()*2;
        double up=speaking?.1+random.nextDouble()*.5:.2+random.nextDouble()*1.5;
        return new Vec3(-Math.sin(yaw)*out,up,Math.cos(yaw)*out);
    }

    /** Short of any wall in between. */
    private static Vec3 clear(LocalPlayer p,Vec3 eye,Vec3 want) {
        var hit=p.level().clip(new ClipContext(eye,want,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,(Entity)p));
        if(hit.getType()==HitResult.Type.MISS) return want;
        Vec3 way=hit.getLocation().subtract(eye);
        return eye.add(way.scale(Math.max(0,1-.6/Math.max(.6,way.length()))));
    }

    private static void spark(Minecraft mc) {
        var random=mc.level.random;
        var fx=mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                at.x+(random.nextDouble()-.5)*.6*size,at.y+(random.nextDouble()-.5)*.6*size,at.z+(random.nextDouble()-.5)*.6*size,0,0,0);
        if(fx==null) return;
        int color=DivineLight.mix(VOICES[random.nextInt(VOICES.length)],WHITE,.35);
        fx.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f);
        fx.scale(.45f);
        fx.setParticleSpeed(speed.x*.3,-.012,speed.z*.3);
        fx.setLifetime(16+random.nextInt(12));
    }

    // ------------------------------------------------------------------ looks

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || at==null) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var camera=event.getCamera();
        Vec3 eye=camera.getPosition(), left=new Vec3(camera.getLeftVector()), up=new Vec3(camera.getUpVector());
        Vec3 pos=was.lerp(at,partial).subtract(eye);
        double shine=Mth.lerp(partial,faded,fade)*Mth.lerp(partial,dimmer,dim)*VowScene.whole(partial), voice=Mth.lerp(partial,louder,loud), scale=Mth.lerp(partial,sized,size);
        if(shine<.01) return;
        double t=age+partial;
        DivineLight.paint(event,out->{
            int i=0;
            for(Vec3 old:tail) {
                double k=1-(++i)/(double)(TAIL+1);
                DivineLight.disc(out,old.subtract(eye),left,up,.3*k*scale,DivineLight.mix(WARM,VOICES[(age-i>>2)%7],.5),.13*k*shine);
            }
            body(out,pos,left,up,t,shine,voice,scale,Mth.lerp(partial,forwards,forward));
        });
    }

    /** {@code alone} is how far one of them has come forward: its light leaves the others, and theirs takes its colour. */
    static void body(VertexConsumer out,Vec3 pos,Vec3 left,Vec3 up,double t,double shine,double voice,double scale,double alone) {
        int warm=DivineLight.mix(WARM,VOICES[first],.75*alone);
        double pulse=voice*(.5+.5*Math.sin(t*.9)*Math.sin(t*.37));
        DivineLight.disc(out,pos,left,up,(1.15+.2*pulse)*scale,warm,(.2+.12*pulse)*shine);
        Vec3 view=pos.normalize();
        double radius=(.44+.05*Math.sin(t*.07)+.07*pulse)*scale;
        var points=new Vec3[POINTS+1];
        for(int i=0;i<=POINTS;i++) points[i]=pos.add(shape(i%POINTS/(double)POINTS,t).scale(radius));
        var sides=new Vec3[POINTS+1];
        for(int i=0;i<=POINTS;i++) {
            Vec3 along=points[(i+1)%POINTS].subtract(points[(i+POINTS-1)%POINTS]), side=along.cross(view);
            sides[i]=side.lengthSqr()<1e-8?left:side.normalize();
        }
        // Seven voices, one after another along a single line of light.
        for(int pass=0;pass<2;pass++) for(int i=0;i<POINTS;i++) {
            double a=i*7./POINTS, b=(i+1)*7./POINTS;
            double glowA=.62+.38*Math.sin(a*2.6-t*.16), glowB=.62+.38*Math.sin(b*2.6-t*.16);
            double wide=(pass==0?.085:.026)*scale;
            int from=DivineLight.mix(voice(a),VOICES[first],.8*alone), to=DivineLight.mix(voice(b),VOICES[first],.8*alone);
            if(pass==1) { from=DivineLight.mix(from,WHITE,.75); to=DivineLight.mix(to,WHITE,.75); }
            DivineLight.ribbon(out,points[i],points[i+1],sides[i].scale(wide*(.6+.4*glowA)),sides[i+1].scale(wide*(.6+.4*glowB)),
                    from,to,glowA*(pass==0?.75:.95)*shine,glowB*(pass==0?.75:.95)*shine);
        }
        for(int i=0;i<7;i++) {
            int n=(int)Math.floorMod((long)(POINTS*(i/7.+t*.0021)),(long)POINTS);
            double k=i==first?1+alone:1-.45*alone;
            Vec3 light=i==first?pos.add(points[n].subtract(pos).scale(1+.8*alone)):points[n];
            DivineLight.disc(out,light,left,up,.13*k*scale,VOICES[i],.8*shine);
            DivineLight.disc(out,light,left,up,.05*k*scale,WHITE,shine);
        }
        // Small, so it never hides the lines: their changing shape is what they look like.
        DivineLight.disc(out,pos,left,up,(.33+.06*pulse)*scale,warm,.55*shine);
        DivineLight.disc(out,pos,left,up,(.17+.05*pulse+.012*Math.sin(t*.13))*scale,WHITE,shine);
    }

    private static int voice(double where) {
        int i=(int)where;
        return DivineLight.mix(VOICES[Math.floorMod(i,7)],VOICES[Math.floorMod(i+1,7)],DivineLight.smooth(where-i));
    }

    /** A point on their outline, which passes slowly from one figure to the next and turns as it goes. */
    private static Vec3 shape(double u,double t) {
        double stage=t/SHIFT;
        int k=(int)stage;
        Vec3 p=figure(Math.floorMod(k,SHAPES),u).lerp(figure(Math.floorMod(k+1,SHAPES),u),DivineLight.smooth((stage-k)*1.5-.25));
        p=p.add(Math.sin(u*12.57+t*.09)*.05,Math.sin(u*18.85-t*.07)*.07,Math.cos(u*12.57+t*.05)*.05);
        return p.yRot((float)(t*.021)).xRot((float)(.4*Math.sin(t*.013)));
    }

    private static Vec3 figure(int k,double u) {
        double a=u*2*Math.PI;
        return switch(k) {
            case 0 -> new Vec3(Math.cos(a),.42*Math.sin(3*a),Math.sin(a)); // A crown.
            case 1 -> new Vec3(Math.sin(a)+2*Math.sin(2*a),Math.cos(a)-2*Math.cos(2*a),-1.4*Math.sin(3*a)).scale(.36); // A knot.
            case 2 -> { // Wings.
                double wing=Math.sin(a);
                yield new Vec3(1.35*wing,.75*Math.sin(2*a)+.55*Math.abs(wing)-.3,.35*Math.cos(3*a));
            }
            case 3 -> { // A star.
                double r=.68+.42*Math.cos(5*a);
                yield new Vec3(r*Math.sin(a),r*Math.cos(a),.3*Math.sin(5*a));
            }
            default -> new Vec3(.75*Math.sin(2*a),1.15*Math.cos(a),.75*Math.sin(3*a)); // A flame.
        };
    }
}
