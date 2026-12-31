package com.hooman.wintersmp.client;

import com.hooman.hypercrown.client.Dialogue;
import com.hooman.hypercrown.client.GemVisualEvents;
import com.hooman.hypercrown.client.fx.Fx;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.client.DivineTongue.Power;
import com.hooman.wintersmp.network.VowPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.hooman.wintersmp.network.VowPayload.*;

/**
 * A gem given up at the shrine. The Divine Powers part into the seven, who circle it, and its owner may let go of it at any
 * time from then on; the longer they wait, the more of the seven have something to say. Once let go, the seven race round
 * it and draw its power out. It doesn't go quietly: it beats, cracks and leaks, faster and faster, and what it goes off with
 * they only just hold in, and let out into the sky. Anyone near sees it. Only its owner hears the words.
 */
@EventBusSubscriber(modid=WinterSmp.MODID,value=Dist.CLIENT)
public final class VowScene {
    private VowScene() {}

    /** The ring, in order, and the beats of a gem about to go off. */
    private static final Power[] COUNCIL={Power.SHOCK,Power.HAPPINESS,Power.LOVE,Power.HATE,Power.DREAD,Power.HONOR,Power.SORROW};
    private static final int[] BEATS={6,30,50,67,81,93,103,111,118,123};
    private static final int TRAIL=11, PART=10, GIVEN=34, LAST=BOOK+60;
    private static final double RING=1.3;
    private static final Vec3 UP=new Vec3(0,1,0);

    private static VowPayload vow;
    private static ClientLevel level;
    /** Ticks since the gem was dropped, and since it was broken or given back (-1 before). */
    private static int age, ended;
    private static int held;
    /** Who has yet to speak, after the first in a new order each time; who is speaking (-1 for no one), until when, and when the next may. */
    private static final java.util.List<Integer> unsaid=new java.util.ArrayList<>();
    private static int speaker=-1, until, next;
    private static boolean ready;
    private static double spin;
    /** Where each light has been, newest first, and how far each has stepped forward. */
    private static final Vec3[][] path=new Vec3[7][TRAIL];
    private static final double[] talk=new double[7];
    private static DivineTongue.Speech speech;
    private static int spoken;
    private static SimpleSoundInstance letting;

    public static void receive(VowPayload now) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        if(now.stage()==HELD) {
            clear();
            vow=now;
            level=mc.level;
            Vec3 start=mine() && DivinePowers.position()!=null?DivinePowers.position():now.center().add(0,1.6,0);
            for(var one:path) java.util.Arrays.fill(one,start);
            if(mine()) {
                DivineVoice.clear();
                Dialogue.hush();
            }
        } else if(vow!=null && vow.caster()==now.caster()) {
            vow=now;
            ended=0;
            quiet();
            speaker=-1;
            if(now.stage()==BROKEN) play("drain",1,1);
            if(mine()) {
                Dialogue.hush();
                Dialogue.drop(how());
            }
            if(now.stage()==KEPT) play("return",.6f,1.2f);
        }
    }

    private static void clear() {
        quiet();
        vow=null;
        level=null;
        speech=null;
        age=held=0;
        speaker=-1;
        next=FIRST;
        unsaid.clear();
        for(int i=0;i<7;i++) unsaid.add(i);
        java.util.Collections.shuffle(unsaid.subList(1,7)); // Shock can't help but be first.
        ended=-1;
        spin=0;
        ready=false;
        java.util.Arrays.fill(talk,0);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    static boolean projecting(int caster) { return is(BROKEN) && vow.caster()==caster; }
    private static boolean mine() {
        var p=Minecraft.getInstance().player;
        return vow!=null && p!=null && p.getId()==vow.caster();
    }

    private static boolean is(int stage) { return vow!=null && vow.stage()==stage; }

    // ------------------------------------------------------------------ for their one body

    record Focus(Vec3 at,double size) {}

    /** Where the player's own Divine Powers hold themselves, until they have dropped the book, or null when they are free to fly. */
    static Focus focus() {
        if(!mine() || is(KEPT) && ended>GIVEN || is(BROKEN) && ended>BOOK+40) return null;
        return new Focus(vow.center().add(0,.1,0),!is(BROKEN) || ended<MERGED-8?1:ended<SPEECH+20?1.9:1.3);
    }

    /** How much of them is in one body, from 0 (seven lights) to 1. */
    static double whole(float partial) {
        if(!mine()) return 1;
        double t=ended+partial;
        if(is(HELD)) return 1-DivineLight.smooth((age+partial-PART)/22);
        return DivineLight.smooth(is(KEPT)?(t-GIVEN+10)/14:(t-MERGED+4)/12);
    }

    // ------------------------------------------------------------------ time

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(vow==null || mc.isPaused()) return;
        if(mc.level!=level || age>ASKED+PATIENCE+100 && ended<0 || ended>LAST) { clear(); return; }
        if(age==PART) play("gather",.8f,1);
        age++;
        if(ended>=0) ended++;
        if(is(HELD)) {
            let();
            if(mine()) speak();
        } else if(is(BROKEN)) broken();
        move();
    }

    /** Counts as the server does, so the lights close in with it. */
    private static void let() {
        Entity caster=level.getEntity(vow.caster());
        if(age<ASKED || caster==null) return;
        if(!caster.isShiftKeyDown()) {
            ready=true;
            held=0;
            quiet();
        } else if(ready) {
            if(held++==0 && mine()) {
                letting=SimpleSoundInstance.forUI(sound("hold"),1f,.55f);
                Minecraft.getInstance().getSoundManager().play(letting);
            }
            held=Math.min(held,HOLD);
        }
    }

    private static void quiet() {
        if(letting!=null) Minecraft.getInstance().getSoundManager().stop(letting);
        letting=null;
    }

    private static void speak() {
        if(age==ASK) say("vow.ask");
        // No one talks over a player who has made up their mind.
        if(age>=next && held==0 && !unsaid.isEmpty()) {
            speaker=unsaid.removeFirst();
            next=age+EACH;
            say("vow."+speaker);
            until=age+speech.length()+22;
        }
        if(age>=until) speaker=-1;
        if(speech!=null) speech.heard(spoken++).ifPresent(sound -> DivineDialogue.voice(sound.by()));
        if(age>=ASKED && (age-ASKED)%100==0) Dialogue.say(how()); // Stays for as long as they wait.
    }

    private static void say(String key) {
        var line=DivineTongue.line(Component.translatable("divine.wintersmp."+key));
        speech=DivineTongue.speech(line,0);
        spoken=0;
        DivineTongue.speak(line,speech,75,0);
    }

    private static Component how() {
        return Component.translatable("divine.wintersmp.vow.how",Component.keybind("key.sneak").withColor(0xffffff)).withColor(0xffda81);
    }

    private static void broken() {
        double u=strain(0), near=near();
        for(int i=0;i<BEATS.length;i++) if(ended==BEATS[i]) {
            play("beat",.7f+.3f*(float)u,.8f+.07f*i);
            GemVisualEvents.shake(7,(float)((.25+1.1*u)*near));
            if(i%3==1) { // Another crack.
                play("crack",.8f,.8f+.12f*i);
                shards(9,.12+.1*u);
            }
        }
        if(ended<HUSH && ended%4==0) GemVisualEvents.shake(5,(float)(.55*u*u*near));
        if(ended==BLAST) {
            play("blast",.24f,1);
            shards(46,.3);
            GemVisualEvents.punch((float)(1.5*near));
        }
        // What they hold in shakes them, and everything near.
        if(ended>BLAST && ended<RELEASE && ended%3==0) GemVisualEvents.shake(5,(float)(.9*near));
        if(ended==RELEASE) {
            GemVisualEvents.punch((float)(2.2*near));
            var ground=vow.center().add(0,-2.2,0);
            for(int i=0;i<48;i++) {
                double a=i*Math.PI/24, v=.32+.2*level.random.nextDouble();
                level.addParticle(ParticleTypes.CLOUD,ground.x+Math.cos(a)*1.2,ground.y,ground.z+Math.sin(a)*1.2,Math.cos(a)*v,.02,Math.sin(a)*v);
            }
        }
    }

    /** How near it is to going off, 0 to 1: slowly at first. */
    private static double strain(double partial) { return is(BROKEN)?Math.clamp((ended+partial)/HUSH,0,1):0; }

    /** How dark the world has gone, behind the lights. */
    private static double dark(double end) {
        if(!is(BROKEN)) return 0;
        double u=Math.clamp(end/HUSH,0,1);
        return near()*(end<HUSH?.62*u*u+.2*beat(end)*u:end<BLAST?.86:.86*Math.max(0,1-(end-BLAST)/3));
    }

    /** 1 at a beat, dying away until the next. */
    private static double beat(double end) {
        double most=0;
        if(is(BROKEN) && end<HUSH) for(int at:BEATS) if(end>=at) most=Math.max(most,1-(end-at)/9);
        return most;
    }

    /** How much of it reaches the player: all beside the shrine, nothing from 40 blocks. */
    private static double near() {
        var p=Minecraft.getInstance().player;
        return p==null?0:Math.clamp((40-Math.sqrt(p.distanceToSqr(vow.center())))/32,0,1);
    }

    private static void shards(int count,double speed) {
        var shard=new ItemParticleOption(ParticleTypes.ITEM,Item.byId(vow.gem()>>>2).getDefaultInstance());
        var random=level.random;
        for(int i=0;i<count;i++) {
            Vec3 way=new Vec3(random.nextGaussian(),random.nextGaussian()+.25,random.nextGaussian()).normalize().scale(speed*(.5+random.nextDouble()));
            level.addParticle(shard,vow.center().x,vow.center().y,vow.center().z,way.x,way.y,way.z);
        }
    }

    private static SoundEvent sound(String name) { return SoundEvent.createVariableRangeEvent(WinterSmp.id("divine."+name)); }

    private static void play(String name,float volume,float pitch) {
        var at=vow.center();
        level.playLocalSound(at.x,at.y,at.z,sound(name),SoundSource.PLAYERS,volume,pitch,false);
    }

    // ------------------------------------------------------------------ the seven

    private static double letting() { return is(HELD)?DivineLight.smooth(held/(double)HOLD):is(BROKEN)?1:0; }

    private static void move() {
        double close=letting(), u=strain(0), beat=beat(ended);
        double speed=.022+.07*close;
        if(is(BROKEN)) speed=ended<HUSH?.1+.34*u*u:ended<BLAST?.02:ended<RELEASE?.2:.13;
        spin+=speed;
        Vec3 start=mine() && DivinePowers.position()!=null?DivinePowers.position():vow.center().add(0,1.6,0);
        for(int i=0;i<7;i++) {
            talk[i]+=((is(HELD) && speaker==i?1:0)-talk[i])*.16;
            double r=RING-.2*close;
            // Each beat throws them back, further every time, and they close in again.
            if(is(BROKEN)) {
                r=1.1-.2*u+(.25+.75*u)*beat;
                if(ended>=HUSH) r=Mth.lerp(DivineLight.smooth((ended-HUSH)/8.),r,.8);
                if(ended>=BLAST) r=shell(ended)+.05;
                if(ended>=RELEASE) r=Mth.lerp(DivineLight.smooth((ended-RELEASE)/14.),r,1.9);
                if(ended>=MERGED-34) r=Mth.lerp(DivineLight.smooth((ended-MERGED+34)/32.),1.9,0);
            } else if(is(KEPT)) r*=1-DivineLight.smooth(ended/(double)(GIVEN-4));
            double a=i*2*Math.PI/7+spin, flat=Math.min(1,r);
            Vec3 to=vow.center().add(Math.cos(a)*r,flat*(.13*Math.sin(age*.05+i*2.1)+.16*Math.sin(a-age*.013))+.62*talk[i],Math.sin(a)*r);
            double out=DivineLight.smooth((age-PART-i*3)/28.);
            if(out<1) to=start.lerp(to,out);
            Vec3 now=path[i][0].lerp(to,is(BROKEN)?.85:.5);
            System.arraycopy(path[i],0,path[i],1,TRAIL-1);
            path[i][0]=now;
        }
    }

    /** How far out they hold the blast: flung wide by it, then slowly forcing it together. */
    private static double shell(double end) {
        double t=end-BLAST, out=2.35*(1-Math.pow(1-Math.clamp(t/4,0,1),3));
        return Mth.lerp(DivineLight.smooth((t-7)/(RELEASE-BLAST-7)),out,.85)+.05*Math.sin(end*2.9)+.03*Math.sin(end*4.7);
    }

    // ------------------------------------------------------------------ looks

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if(vow==null || Minecraft.getInstance().level!=level) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var camera=event.getCamera();
        Vec3 eye=camera.getPosition();
        // With the entities: anything drawn after them is glass to some shader packs.
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES) gem(eye,partial);
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Vec3 left=new Vec3(camera.getLeftVector()), up=new Vec3(camera.getUpVector());
        DivineLight.paint(event,out -> light(out,eye,left,up,partial));
    }

    private static Vec3 gemAt(double t,double end) {
        if(is(KEPT)) {
            var caster=level.getEntity(vow.caster());
            Vec3 home=caster==null?vow.from():caster.getEyePosition().add(0,-.45,0);
            return vow.center().lerp(home,DivineLight.smooth(end/18));
        }
        double way=DivineLight.smooth(t/60);
        double shake=.015*letting()+(is(BROKEN) && end<HUSH?.05*strain(end-ended)+.09*beat(end):0);
        return vow.from().lerp(vow.center(),way).add(shake*Math.sin(t*4.1),.5*Math.sin(Math.PI*way)+.045*Math.sin(t*.11)*way+shake*Math.sin(t*5.3),shake*Math.cos(t*3.7));
    }

    private static void gem(Vec3 eye,float partial) {
        double t=age+partial, end=ended+partial;
        if(is(BROKEN) && ended>=BLAST || is(KEPT) && end>=18) return;
        double size=(.55+.5*DivineLight.smooth(t/60))*(is(KEPT)?1-.7*DivineLight.smooth(end/18):1);
        double u=strain(partial), beat=beat(end);
        if(is(BROKEN)) size*=ended<HUSH?1+.16*beat*(.4+u):1-.55*DivineLight.smooth((end-HUSH)/10);
        Vec3 at=gemAt(t,end).subtract(eye);
        var pose=new PoseStack();
        pose.translate(at.x,at.y,at.z);
        pose.mulPose(Axis.YP.rotation((float)(Math.atan2(-at.x,-at.z)+.22*Math.sin(t*.06))));
        pose.scale((float)size,(float)size,(float)size);
        // It cracks as its power goes, and its light with it, but for each beat. This stack is only ever drawn.
        var stack=Item.byId(vow.gem()>>>2).getDefaultInstance();
        int cracks=0;
        for(int i=1;i<BEATS.length;i+=3) if(is(BROKEN) && ended>=BEATS[i]) cracks++;
        int tier=(vow.gem()&3)-(cracks==3?4:cracks), lit=(int)Math.clamp(15-11*u+11*beat,3,15);
        GemQuality.set(stack,GemQuality.byTier(tier));
        if(tier<0) CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.putBoolean("divineFracture",true));
        var mc=Minecraft.getInstance();
        var buffers=mc.renderBuffers().bufferSource();
        mc.getItemRenderer().renderStatic(stack,ItemDisplayContext.NONE,LightTexture.pack(lit,lit),OverlayTexture.NO_OVERLAY,pose,buffers,level,0);
        buffers.endBatch();
    }

    private static Vec3 at(int i,int back,float partial) { return path[i][Math.min(back+1,TRAIL-1)].lerp(path[i][back],partial); }

    /** The gem's own colour. */
    private static int hue() {
        return Item.byId(vow.gem()>>>2) instanceof CatastropheGemItem gem?Fx.hue(gem.gem()):0xffffff;
    }

    private static void light(VertexConsumer out,Vec3 eye,Vec3 left,Vec3 up,float partial) {
        double t=age+partial, end=ended+partial, close=letting(), u=strain(partial), beat=beat(end);
        Vec3 center=vow.center().subtract(eye), gem=gemAt(t,end).subtract(eye);
        int hue=hue(), hot=DivineLight.mix(hue,0xffffff,.65);
        double dark=dark(end);
        if(dark>.01) {
            Vec3 ahead=left.cross(up).normalize().scale(.2);
            for(int[] corner:new int[][]{{-1,-1},{1,-1},{1,1},{-1,1}})
                DivineLight.vertex(out,ahead.add(left.scale(corner[0])).add(up.scale(corner[1])),0x04040c,.88*dark);
        }
        boolean there=is(HELD) || is(BROKEN) && ended<BLAST;
        if(there) {
            DivineLight.disc(out,gem,left,up,.95+.06*Math.sin(t*.09)+.25*close,DivineLight.mix(0xffe9b8,hue,close),(.2+.12*close)*Math.min(1,t/40));
        }

        double gone=is(KEPT)?DivineLight.smooth((end-GIVEN+8)/10):is(BROKEN)?DivineLight.smooth((end-MERGED+2)/8):0;
        double loudest=0;
        for(double one:talk) loudest=Math.max(loudest,one);
        for(int i=0;i<7;i++) {
            int color=COUNCIL[i].color;
            Vec3 here=at(i,0,partial).subtract(eye);
            // Not in the face of someone standing in its way.
            double shine=Math.clamp((t-PART-i*3)/8,0,1)*(1-gone)*Math.clamp((here.length()-.4)/.8,0,1);
            if(shine<=0) continue;
            double loud=talk[i], quiet=1-.3*(1-loud)*loudest;
            double k=1+.7*loud+.55*u+.25*beat*u+.06*Math.sin(t*.13+i)+loud*.12*Math.sin(t*.8);
            for(int j=0;j<TRAIL-2;j++) {
                Vec3 a=at(i,j,partial).subtract(eye), b=at(i,j+1,partial).subtract(eye), way=a.subtract(b);
                if(way.lengthSqr()<1e-6) continue;
                Vec3 side=way.cross(a).normalize();
                double f=1-j/(double)(TRAIL-2), g=1-(j+1)/(double)(TRAIL-2);
                DivineLight.ribbon(out,a,b,side.scale(.09*k*f),side.scale(.09*k*g),color,color,.75*f*shine*quiet,.75*g*shine*quiet);
            }
            double pull=is(HELD)?.5*close:there?end<HUSH?.55+.45*u:1-DivineLight.smooth((end-HUSH)/6):0;
            if(pull>.02) stream(out,gem,here,t,i,hue,color,Math.min(1,1.5*pull)*shine,.06+.06*u);
            if(loud>.02) {
                Vec3 side=gem.subtract(here).cross(here).normalize().scale(.045);
                DivineLight.ribbon(out,here,gem,side,side.scale(.4),color,color,.6*loud*shine,.15*loud*shine);
            }
            DivineLight.disc(out,here,left,up,.36*k,color,.5*shine*quiet);
            DivineLight.disc(out,here,left,up,.13*k,DivineLight.mix(color,0xffffff,.45),.95*shine*quiet);
            DivineLight.disc(out,here,left,up,.055*k,0xffffff,shine);
        }
        // In front of the gem itself, so its light covers it.
        if(there && is(BROKEN)) unstable(out,gem.subtract(gem.normalize().scale(.4)),left,up,end,u,beat,hue,hot);
        if(is(BROKEN)) blast(out,center,left,up,end,hue,hot);
    }

    /** Power drawn out of the gem to one of them, wound round by the way they go. */
    private static void stream(VertexConsumer out,Vec3 gem,Vec3 to,double t,int i,int from,int color,double alpha,double wide) {
        int n=12;
        Vec3 way=to.subtract(gem), across=new Vec3(-way.z,0,way.x);
        Vec3 last=gem;
        for(int k=1;k<=n;k++) {
            double s=k/(double)n, before=(k-1)/(double)n;
            Vec3 point=gem.add(way.scale(s)).add(across.scale(-.55*Math.sin(Math.PI*s))).add(0,.07*Math.sin(s*9-t*.5+i)*Math.sin(Math.PI*s),0);
            Vec3 side=point.subtract(last).cross(point);
            if(side.lengthSqr()<1e-10) continue;
            side=side.normalize().scale(wide);
            double a=.45+.55*Math.sin(before*7-t*.95+i*1.7), b=.45+.55*Math.sin(s*7-t*.95+i*1.7);
            DivineLight.ribbon(out,last,point,side,side,DivineLight.mix(from,color,before),DivineLight.mix(from,color,s),Math.max(0,a)*alpha,Math.max(0,b)*alpha);
            last=point;
        }
    }

    /** A gem that can't hold what is left in it: light through its cracks, and sparks that leap from it. */
    private static void unstable(VertexConsumer out,Vec3 gem,Vec3 left,Vec3 up,double end,double u,double beat,int hue,int hot) {
        if(end>=HUSH) { // Everything drawn in to one point, and not a sound.
            double f=DivineLight.smooth((end-HUSH)/9);
            DivineLight.disc(out,gem,left,up,Mth.lerp(f,2.4,.5),hue,.5*f);
            DivineLight.disc(out,gem,left,up,.42*f,0xffffff,f);
            DivineLight.star(out,gem,left,up,0,.4+.75*f+.05*Math.sin(end*2.6),hot,f);
            return;
        }
        DivineLight.disc(out,gem,left,up,.8+1.5*beat*(.3+u),hue,(.15+.6*beat)*(.35+.65*u));
        int leaks=(int)(17*Math.clamp((u-.2)/.8,0,1));
        for(int i=0;i<leaks;i++) {
            double a=i*2.39996+.15*Math.sin(end*.21+i), length=(.45+1.25*u*Math.abs(Math.sin(i*1.7+end*.17)))*(1+.7*beat);
            Vec3 along=left.scale(Math.cos(a)).add(up.scale(Math.sin(a))), across=left.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
            DivineLight.ray(out,gem,along,across,length,.05+.05*u,i%3==0?0xffffff:hot,.75*(.35+.65*Math.abs(Math.sin(end*.63+i*2.1))));
        }
        int sparks=(int)Math.round(5*u*u+2*beat*u);
        for(int i=0;i<sparks;i++) {
            var random=new java.util.Random((long)(end/2)*31+i*977);
            Vec3 way=new Vec3(random.nextGaussian(),random.nextGaussian()*.8,random.nextGaussian()).normalize().scale(.25+random.nextDouble()*.12), from=gem;
            for(int k=0;k<6;k++) {
                Vec3 to=from.add(way).add((random.nextDouble()-.5)*.3,(random.nextDouble()-.5)*.3,(random.nextDouble()-.5)*.3);
                Vec3 side=to.subtract(from).cross(to).normalize();
                DivineLight.ribbon(out,from,to,side.scale(.06),side.scale(.06),hue,hue,.55,.55);
                DivineLight.ribbon(out,from,to,side.scale(.018),side.scale(.018),0xffffff,0xffffff,1,1);
                from=to;
            }
        }
    }

    /** It goes off; the seven hold it in a shell and force it together, until it has nowhere to go but up. */
    private static void blast(VertexConsumer out,Vec3 center,Vec3 left,Vec3 up,double end,int hue,int hot) {
        double since=end-BLAST;
        if(since>=0 && end<RELEASE+4) {
            double r=shell(Math.min(end,RELEASE)), f=1-DivineLight.smooth((end-RELEASE)/4), boil=.5+.5*Math.sin(end*1.7);
            shell(out,center,r,end,f);
            DivineLight.disc(out,center,left,up,r*1.5,hue,.55*f);
            DivineLight.disc(out,center,left,up,r*(1.02+.06*boil),hot,.9*f);
            DivineLight.disc(out,center,left,up,r*(.55+.1*boil),0xffffff,f);
            for(int i=0;i<26;i++) {
                double a=i*2.39996+end*.05*(i%2==0?1:-1), length=r*(.75+.3*Math.abs(Math.sin(i*1.9+end*.5)));
                Vec3 along=left.scale(Math.cos(a)).add(up.scale(Math.sin(a))), across=left.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
                DivineLight.ray(out,center,along,across,length,.16*r,i%2==0?0xffffff:hot,.7*f);
            }
            DivineLight.star(out,center,left,up,end*.05,r*(.85+.1*boil),hot,f);
        }
        double free=end-RELEASE;
        if(free>=0) {
            // The beam: from where the gem was, out of the top of the sky.
            double f=Math.clamp(free/2,0,1)*Math.pow(1-Math.clamp(free/44,0,1),1.5), reach=140*Math.min(1,free/3);
            if(f>.004) {
                Vec3 side=new Vec3(-center.z,0,center.x).normalize(), foot=center.add(0,-2.1,0), top=center.add(0,reach,0);
                double wide=.35+1.15*f;
                DivineLight.ribbon(out,foot,top,side.scale(wide*2.6),side.scale(wide*2.6),hue,hue,.5*f,.25*f);
                DivineLight.ribbon(out,foot,top,side.scale(wide),side.scale(wide),hot,hot,.95*f,.6*f);
                DivineLight.ribbon(out,foot,top,side.scale(wide*.45),side.scale(wide*.45),0xffffff,0xffffff,f,.8*f);
                DivineLight.disc(out,center,left,up,3.4*f+.4,hot,.85*f);
                DivineLight.star(out,center,left,up,0,2.6*f+.3,hot,f);
            }
        }
        Vec3 ground=center.add(0,-1.85,0);
        wave(out,ground,free/34,20,.9);
        wave(out,ground,(free-7)/40,13,.6);
        double one=(end-MERGED)/12;
        if(one>=-.4 && one<1) DivineLight.disc(out,center,left,up,1.5,0xfff0cf,.75*(one<0?1+one/.4:(1-one)*(1-one)));
        wave(out,ground,(end-MERGED)/30,6,.35);
    }

    /** The shell they hold it in: clear in the middle, bright at its edge, in the colour of whoever is nearest, rippling under the strain. */
    private static void shell(VertexConsumer out,Vec3 center,double r,double end,double alpha) {
        int tall=14, round=42;
        for(int i=0;i<round;i++) for(int j=0;j<tall;j++) {
            skin(out,center,r,end,alpha,i,j,round,tall);
            skin(out,center,r,end,alpha,i+1,j,round,tall);
            skin(out,center,r,end,alpha,i+1,j+1,round,tall);
            skin(out,center,r,end,alpha,i,j+1,round,tall);
        }
    }

    private static void skin(VertexConsumer out,Vec3 center,double r,double end,double alpha,int i,int j,int round,int tall) {
        i%=round;
        double a=i*2*Math.PI/round, p=-Math.PI/2+j*Math.PI/tall;
        Vec3 way=ball(a+spin,p,1), at=center.add(way.scale(r));
        double rim=1-Math.abs(way.dot(at)/Math.max(.01,at.length()));
        double ripple=.8+.2*Math.sin(a*7-end*1.3)*Math.cos(p*5+end*.9);
        DivineLight.vertex(out,at,around(i*7./round),alpha*ripple*(.05+.8*rim*rim*rim));
    }

    private static Vec3 ball(double a,double p,double r) { return new Vec3(Math.cos(a)*Math.cos(p)*r,Math.sin(p)*r,Math.sin(a)*Math.cos(p)*r); }

    private static void wave(VertexConsumer out,Vec3 at,double f,double reach,double strength) {
        if(f<=0 || f>=1) return;
        int n=84;
        double r=reach*(1-(1-f)*(1-f)), wide=.15+.75*f, alpha=strength*(1-f);
        for(int i=0;i<n;i++) {
            double a=i*2*Math.PI/n, b=(i+1)*2*Math.PI/n;
            Vec3 p=new Vec3(Math.cos(a),0,Math.sin(a)), q=new Vec3(Math.cos(b),0,Math.sin(b));
            DivineLight.ribbon(out,at.add(p.scale(r)),at.add(q.scale(r)),p.scale(wide),q.scale(wide),around(i*7./n),around((i+1)*7./n),alpha,alpha);
        }
    }

    private static int around(double where) {
        int i=(int)where;
        return DivineLight.mix(COUNCIL[i%7].color,COUNCIL[(i+1)%7].color,DivineLight.smooth(where-i));
    }

    // ------------------------------------------------------------------ letting go

    /** Under the crosshair, seven marks that light one after another while the player lets go. */
    static void overlay(GuiGraphics g) {
        if(vow!=null && Minecraft.getInstance().level==level && is(BROKEN)) strained(g);
        if(!mine() || !is(HELD) || age<ASKED) return;
        double shown=Math.min(1,(age-ASKED)/8.), lit=held*7./HOLD;
        int x=g.guiWidth()/2-7*7/2, y=g.guiHeight()/2+14;
        for(int i=0;i<7;i++) {
            int left=x+i*7+1, color=COUNCIL[i].color;
            g.fill(left-1,y-1,left+6,y+4,(int)(150*shown)<<24);
            g.fill(left,y,left+5,y+3,(int)(90*shown)<<24|color);
            int wide=(int)Math.round(5*Math.clamp(lit-i,0,1));
            if(wide>0) g.fill(left,y,left+wide,y+3,0xff000000|DivineLight.mix(color,0xffffff,.25));
        }
    }

    /** The light goes out of the world as the gem nears its end, all of it in the silence; then the flash. */
    private static void strained(GuiGraphics g) {
        double near=near(), dark=dark(ended);
        int w=g.guiWidth(), h=g.guiHeight();
        if(dark>.01) {
            int edge=(int)(170*dark)<<24;
            g.fillGradient(0,0,w,h/3,edge,0);
            g.fillGradient(0,h-h/3,w,h,0,edge);
        }
        if(Minecraft.getInstance().options.hideLightningFlash().get()) return;
        double flash=ended>=BLAST && ended<BLAST+5?1-(ended-BLAST)/5.:ended>=RELEASE && ended<RELEASE+9?1-(ended-RELEASE)/9.:0;
        if(flash>0) g.fill(0,0,w,h,(int)(185*flash*near)<<24|0xffffff);
    }

    /** For the screenshots: what it is at. */
    public static String state() { return vow==null?"none":vow.stage()+" "+(ended<0?age:ended)+" held "+held; }
}
