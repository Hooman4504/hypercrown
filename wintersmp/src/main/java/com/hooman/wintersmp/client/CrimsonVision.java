package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.hooman.wintersmp.client.DivineEffects.square;
import static com.hooman.wintersmp.client.DivineLight.mix;
import static com.hooman.wintersmp.client.DivineLight.smooth;

/** Each witness sees the same Crown at a local spot in the world. No entity or real item is spawned. */
final class CrimsonVision {
    private static final int BREAK=172, END=com.hooman.wintersmp.network.DivineFx.VISION_TICKS, GOLD=0xffae16, RED=0xe00637, WHITE=0xfff6df;
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final int[] CUES={17,72,118,BREAK+4};
    private static final String[] LINES={
            "You mock what sleeps beneath my gold.",
            "Then cut your own stone.",
            "Three rivals. One star. One bearer.",
            "ARATIX"
    };
    private static int tick=-1;
    private static ClientLevel level;
    private static Vec3 pos,previous;
    private static double size,oldSize;

    static void begin() { stop(); tick=0; }
    static void stop() { tick=-1; level=null; pos=previous=null; }
    private static int line() {
        for(int i=CUES.length-1;i>=0;i--) if(tick>=CUES[i]) return i;
        return -1;
    }

    static void advance(Minecraft mc) {
        if(tick<0 || mc.level==null || mc.player==null) return;
        if(++tick>=END) { stop(); return; }
        var camera=mc.gameRenderer.getMainCamera();
        Vec3 eye=camera.getPosition();
        Vec3 front=new Vec3(camera.getLookVector());
        Vec3 left=new Vec3(camera.getLeftVector());
        Vec3 up=new Vec3(camera.getUpVector());
        // Rise, wander across the sight line, then draw close when the stone forms.
        double rise=smooth(tick/30.);
        double draw=smooth((tick-140)/40.);
        Vec3 offset=front.scale(4.4+.54*Math.cos(tick*.066)-draw*1.2)
                .add(left.scale(.86*Math.sin(tick*.055)*(1-draw)))
                .add(up.scale(.76+.17*Math.sin(tick*.111)-1.46*(1-rise)+.41*smooth((tick-209)/21.)));
        Vec3 wanted=eye.add(offset);
        boolean reset=level!=mc.level || pos==null || eye.distanceToSqr(pos)>81;
        level=mc.level;
        previous=reset?wanted:pos;
        // Damped motion gives the apparition inertia as the viewer turns or sidesteps.
        Vec3 next=previous.lerp(wanted,.19);
        if(next.subtract(eye).dot(front)<1.2) next=wanted;
        var hit=level.clip(new ClipContext(eye,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
        if(hit.getType()!=HitResult.Type.MISS) next=eye.lerp(hit.getLocation(),.72);
        pos=next;
        oldSize=size;
        size=Math.clamp(eye.distanceTo(pos)/3.6,.04,1);
        if(reset || previous.distanceToSqr(pos)>4) { previous=pos; oldSize=size; }

        int line=line();
        if(line>=0 && line<3) {
            int i=tick-CUES[line];
            if(i<LINES[line].length() && !Character.isWhitespace(LINES[line].charAt(i))) DivineDialogue.oathVoice();
        }
        var sound=switch(tick) {
            case 1,146,157,165 -> SoundEvents.WARDEN_HEARTBEAT;
            case 14 -> SoundEvents.EVOKER_CAST_SPELL;
            case 69,115 -> SoundEvents.CHAIN_PLACE;
            case BREAK -> SoundEvents.WARDEN_SONIC_BOOM;
            case 210 -> SoundEvents.AMETHYST_BLOCK_CHIME;
            default -> null;
        };
        if(sound!=null) mc.getSoundManager().play(SimpleSoundInstance.forUI(sound,tick==BREAK?1.36f:.83f,.65f));
        if(tick<BREAK && tick%2==0) {
            double a=tick*2.4;
            DivineScene.star(pos.add(Math.cos(a)*size*.19,.12*size,Math.sin(a)*size*.19),
                    mix(GOLD,RED,(tick-62)/57.),(float)(size*.7),9);
        }
    }

    // Only the dialogue belongs on the HUD.
    static void draw(GuiGraphics g,Minecraft mc) {
        if(tick<0 || mc.player==null || mc.options.hideGui) return;
        if(tick>=BREAK && tick<BREAK+3) g.fill(0,0,g.guiWidth(),g.guiHeight(),0x24ff2845);
        int n=line();
        if(n<0) return;
        String text=LINES[n];
        int count=n==3?text.length():Math.min(text.length(),tick-CUES[n]+1);
        int opacity=(int)(255*smooth((END-tick)/10.));
        if(opacity>4) g.drawString(mc.font,text.substring(0,count),(g.guiWidth()-mc.font.width(text))/2,
                g.guiHeight()-Math.max(76,mc.gui.leftHeight+20),opacity<<24|(n==3?0xff3559:n==0?0xffd570:0xffc7c2),true);
    }

    static void render(RenderLevelStageEvent e) {
        if(tick<0 || pos==null || level!=Minecraft.getInstance().level) return;
        var cam=e.getCamera();
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double t=tick-1+partial;
        Vec3 center=previous.lerp(pos,partial).subtract(cam.getPosition());
        if(center.lengthSqr()<.035) return;
        double scale=oldSize+(size-oldSize)*partial;
        var left=new Vec3(cam.getLeftVector());
        var up=new Vec3(cam.getUpVector());
        var mc=Minecraft.getInstance();
        var buffers=mc.renderBuffers().bufferSource();
        double fade=smooth((END-t)/18.);
        if(t>BREAK) {
            double age=t-BREAK;
            float s=(float)(scale*fade*smooth(age/9.)*(1.12+.1*Math.sin(age*.21)));
            var pose=new PoseStack();
            pose.translate(center.x,center.y,center.z);
            pose.mulPose(Axis.YP.rotation((float)(Math.atan2(-center.x,-center.z)+.34*Math.sin(age*.14)+3.14*(1-smooth(age/14.)))));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            pose.scale(s,s,s);
            mc.getItemRenderer().renderStatic(WinterRegistries.ARATIX.get().getDefaultInstance(),
                    ItemDisplayContext.NONE,15728880,0xA0000,pose,buffers,level,0);
            buffers.endBatch();
        }
        var out=buffers.getBuffer(RenderType.debugQuads());
        if(t<BREAK) spirit(out,center,left,up,t,scale);
        else release(out,center,left,up,t-BREAK,scale,fade);
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void spirit(VertexConsumer out,Vec3 c,Vec3 left,Vec3 up,double t,double s) {
        spirit(out,c,left,up,t,s,false);
    }

    static void spirit(VertexConsumer out,Vec3 c,Vec3 left,Vec3 up,double t,double s,boolean auction) {
        double grow=auction?1:smooth(t/24.), pull=auction?0:smooth((t-141)/31.);
        double radius=s*grow*(1-pull);
        int hue=mix(GOLD,RED,auction?.5+.4*Math.sin(t*.05):smooth((t-54)/65.));
        // The crown is a band in world space with five raised points and a suspended central stone.
        double tilt=.12*Math.sin(t*.084);
        for(int i=0;i<60;i++) {
            double a=i*Math.PI/30+t*.022;
            int tooth=Math.abs(i%12-6);
            double y=.44+tilt*Math.cos(a)+.04*Math.sin(t*.135);
            Vec3 p=c.add(radius*.41*Math.cos(a),radius*y,radius*.41*Math.sin(a));
            square(out,p,left,up,.058*radius,i%3==0?0xffdb62:0xba6411,255);
            if(tooth<=3) {
                for(int k=1;k<=4-tooth;k++) square(out,p.add(0,radius*k*.048,0),left,up,
                        .054*radius,k==4?WHITE:mix(hue,GOLD,.55),255);
                if(tooth==0) glint(out,p.add(0,.234*radius,0),left,up,.075*radius,WHITE);
            }
        }
        // Seven lights on tilted, intersecting paths. Each trail follows its own head through depth.
        for(int i=0;i<7;i++) {
            double tiltAngle=i*2.4+.31*Math.sin(t*.037+i);
            Vec3 axis=new Vec3(Math.cos(tiltAngle),0,Math.sin(tiltAngle));
            Vec3 cross=new Vec3(-axis.z,.55+.35*Math.sin(i*4.),axis.x).normalize();
            int color=mix(i%2==0?GOLD:0xffea93,i%2==0?RED:0xff5462,smooth((t-47-i*9)/28.));
            for(int j=0;j<23;j++) {
                double f=1-j/23.,a=t*(.071+i*.003)+i*2.85+pull*3-j*.052;
                double r=radius*(.9+.23*Math.sin(i*3.+t*.065)+.18*f);
                Vec3 point=c.add(axis.scale(r*Math.cos(a))).add(cross.scale(r*Math.sin(a)));
                if(j==0) glint(out,point,left,up,.103*radius,color);
                else square(out,point,left,up,.061*f*radius,color,(int)(f*232));
            }
        }
        // Two twisting tails taper out, leaving a trail of loose amber and crimson embers.
        for(int i=0;i<146;i++) {
            double f=(i*.61803399+t*.016)%1,a=t*.13+f*7+(i%2)*Math.PI;
            double r=radius*(.12+.22*Math.sin(Math.PI*f))*(1-f*.74);
            Vec3 p=c.add(r*Math.cos(a)+radius*.17*f*Math.sin(f*6-t*.1),
                    -radius*1.18*f,r*Math.sin(a));
            square(out,p,left,up,radius*(.082-.067*f),i%4==0?hue:0x330820,(int)(215-147*f));
        }
        for(int i=0;i<52;i++) {
            double f=(i*.382+t*.014)%1,a=i*2.4+t*.04;
            double r=radius*(.35+.94*f);
            Vec3 p=c.add(r*Math.cos(a),radius*(f*2.25-1.22),r*Math.sin(a));
            double size=Math.sin(f*Math.PI)*radius;
            if(i%7==0) glint(out,p,left,up,size*.061,WHITE);
            else square(out,p,left,up,size*.043,i%3==0?WHITE:hue,214);
        }
        double pulse=s*grow*(.32+.048*Math.sin(t*.27)+.16*pull);
        glint(out,c,left,up,pulse,hue);
        Vec3 heart=c.add(c.normalize().scale(-.16*radius));
        DivineLight.disc(out,heart,left,up,pulse*1.5,hue,.54);
        glint(out,heart,left,up,pulse*.59,WHITE);
    }

    private static void glint(VertexConsumer out,Vec3 p,Vec3 left,Vec3 up,double r,int hue) {
        for(int i=-4;i<=4;i++) {
            double w=r*(.42-.08*Math.abs(i));
            square(out,p.add(left.scale(i*r*.21)),left,up,w,hue,246);
            square(out,p.add(up.scale(i*r*.26)),left,up,w,hue,246);
        }
        square(out,p.add(p.normalize().scale(-.013)),left,up,r*.37,WHITE,255);
    }

    private static void release(VertexConsumer out,Vec3 c,Vec3 left,Vec3 up,double age,double s,double fade) {
        double wave=1-Math.pow(1-Math.min(1,age/24),3);
        if(wave<1) for(int i=0;i<144;i++) {
            double a=Math.PI*i/72;
            double r=s*wave*2.55;
            Vec3 p=c.add(Math.cos(a)*r,-.22*s+.42*r*Math.sin(a+.8),Math.sin(a)*r);
            square(out,p,left,up,s*.077,i%4==0?WHITE:RED,(int)(255*(1-wave*wave)));
            if(i%3==0) {
                Vec3 ray=left.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                for(int j=0;j<8;j++) square(out,c.add(ray.scale(r*(.31+.045*j+.21*Math.sin(i)))),
                        left,up,s*.042,j>5?WHITE:RED,(int)(240*(1-wave)));
            }
        }
        for(int i=0;i<96;i++) {
            double a=i*2.4+age*.029;
            double r=s*(wave*(.7+.74*Math.abs(Math.sin(i*13.)))-.45*smooth(age/55.));
            Vec3 p=c.add(r*Math.cos(a),r*Math.sin(a),r*Math.sin(i*7.1));
            if(i%9==0) glint(out,p,left,up,.087*s*fade,0xffd589);
            else square(out,p,left,up,s*(.028+.041*Math.abs(Math.cos(i)))*fade,i%3==0?0xff6073:RED,196);
        }
    }
}
