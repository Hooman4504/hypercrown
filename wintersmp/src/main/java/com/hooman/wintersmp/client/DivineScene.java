package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.ManifestPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static com.hooman.wintersmp.honored.Manifestation.*;

/** Clients render a shared clock. A late join or dimension change never restarts the ceremony. */
@EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT)
public final class DivineScene {
    private DivineScene() {}
    private static ManifestPayload scene;
    private static long at;
    public static void receive(ManifestPayload p) {
        scene = p.tick() == CLEAR ? null : p;
        at = Combat.ClientClock.now();
        if (scene == null) DivineDialogue.silence();
    }
    static void clear() {
        scene = null;
        DivineDialogue.silence();
    }
    public static int tick() {
        if (scene == null) return CLEAR;
        int t = scene.tick() + (int)(Combat.ClientClock.now() - at);
        return scene.tick() < END ? Math.min(END-1,t) : t;
    }
    /** Whether this client's own player is the Honored One, with their powers awake. */
    static boolean hosting() {
        var p=Minecraft.getInstance().player;
        return p!=null && scene!=null && tick()>=END && p.getUUID().equals(scene.host()) && p.isAlive() && !p.isSpectator();
    }

    public static boolean shown(Player p) {
        return scene!=null && tick()>=GATHER && p.getUUID().equals(scene.host()) && !p.isInvisible() && !p.isSpectator();
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.hideGui) VowScene.overlay(g);
    }


    // Each voice follows its own tilted orbit. A speaking voice trades places with the white core.
    private static final int[] VOICES={0xff3949,0xa475ff,0x65ddff,0xffce51,0x77ffc4,0xff92ce,0x6489ff};
    private static int mix(int a,int b,double f) {
        return net.minecraft.util.FastColor.ARGB32.lerp((float)f,a,b)&0xffffff;
    }
    private static double smooth(double x) {
        double u=Math.clamp(x,0,1);
        return u*u*(3-2*u);
    }
    private static void star(Vec3 p,int color,float size,int life) {
        var fx=Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.END_ROD,p.x,p.y,p.z,0,0,0);
        if (fx==null) return;
        fx.setColor((color>>16)/255f,((color>>8)&255)/255f,(color&255)/255f);
        fx.scale(size*.83f);
        fx.setParticleSpeed(0,0,0);
        fx.setLifetime(life);
    }
    private static void glint(Vec3 p,int hue,float strength) {
        star(p,hue,2.6f*strength,5);
        for(int i=-3;i<=3;i++) {
            float size=strength*(1.3f-.23f*Math.abs(i));
            star(p.add(0,i*.075*strength,0),0xffffff,size,3);
            star(p.add(i*.062*strength,0,0),hue,size,3);
        }
    }
    @SubscribeEvent public static void input(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e) {
        if(scene==null || !scene.host().equals(e.getEntity().getUUID()) || tick()<GATHER || tick()>=END) return;
        var input=e.getInput();
        input.forwardImpulse=input.leftImpulse=0;
        input.up=input.down=input.left=input.right=input.jumping=input.shiftKeyDown=false;
    }

    @SubscribeEvent public static void sparks(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if(scene==null || mc.player==null || level==null || mc.isPaused()) return;
        int t=tick();
        if(t<GATHER) return;
        DivineDialogue.speak(mc,t);
        var host=level.getPlayerByUUID(scene.host());
        if(t>=END && host!=null && shown(host) && host.distanceToSqr(mc.player)<4096
                && (host!=mc.player || !mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity()!=host)) {
            Vec3 back=Vec3.directionFromRotation(0,host.yBodyRot).scale(-.44);
            Vec3 side=new Vec3(-back.z,0,back.x).normalize();
            Vec3 center=host.position().add(back).add(0,1.06,0);
            for(int i=0;i<26;i++) {
                double angle=i*Math.PI/13+t*.057;
                star(center.add(side.scale(.87*Math.cos(angle))).add(0,1.13*Math.sin(angle),0),
                        i%5==0?0xffd367:0xffffff,.67f,4);
            }
        }
        if(level.dimension()!=Level.OVERWORLD || !scene.altar().closerThan(mc.player.blockPosition(),80)) return;
        Vec3 altar=Vec3.atBottomCenterOf(scene.altar());
        if(t>=END) {
            if(t-END<17) for(int i=0;i<110;i++) {
                double r=(t-END+1)*.52, a=i*2*Math.PI/110;
                star(altar.add(r*Math.cos(a),1.4,r*Math.sin(a)),i%2==0?0xffffff:0xffcc49,.94f,6);
            }
            return;
        }
        int impact=t>=LIFT?t-LIFT:t-GATHER;
        if(impact<36) for(int i=0;i<40;i++) {
            double a=i*Math.PI/20,r=.7+impact*.19;
            star(altar.add(r*Math.cos(a),1.05+.012*impact,r*Math.sin(a)),i%2==0?0xffda75:0xffffff,.76f,5);
        }
        int cue=line(t);
        int lead=switch(cue) {
            case 5,6,8 -> 1;
            case 7,19 -> 3;
            case 13 -> 2;
            case 14,15,16,20,21 -> 0;
            default -> -1;
        };
        double mood=lead<0?0:smooth(Math.min(elapsed(t,cue),duration(cue)-elapsed(t,cue))/9.);
        double release=smooth((t-LIFT)/85.);
        Vec3 heart=host==null?altar.add(0,4,0):host.position().add(0,1,0);
        Vec3 center=altar.add(0,5+.13*Math.sin(t*.062),0).lerp(heart,release);
        int primary=lead<0?0xffffff:VOICES[lead];
        if (release<1) glint(center,mix(0xffffff,primary,mood),1.38f*(float)(1-release));
        // Fan out into a broad, level ring before spiraling back to the host.
        double spin=Math.max(0,t-LIFT);
        double spread=smooth(spin/40.);
        double tighten=smooth((spin-130)/250.);
        for(int i=0;i<7;i++) {
            double angle=i*2*Math.PI/7+(t-GATHER)*.021+spin*spin*.00012;
            double fall=smooth((t-TRIGGER-i*4)/31.);
            double inner=1.68+.19*Math.sin(i*3.1+t*.047);
            double r=(inner*(1-spread)+(3.95-1.35*tighten)*spread)*(1-fall);
            double y=Math.sin(angle*1.9+i)*(.76-.6*spread+.46*tighten)*(1-fall)+Math.sin(fall*Math.PI)*1.4;
            Vec3 pos=center.add(Math.cos(angle)*r,y,Math.sin(angle)*r);
            if(i==lead) pos=pos.lerp(center,mood*(1-release));
            int color=mix(VOICES[i],mix(primary,lead==0?VOICES[1]:VOICES[6],i/8.),mood);
            star(pos,color,.9f,7);
            glint(pos,color,.73f);
        }
    }
}
