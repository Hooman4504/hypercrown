package com.hooman.wintersmp.client;

import com.hooman.wintersmp.network.DivineFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import com.hooman.hypercrown.gem.CatastropheGem;
import static com.hooman.wintersmp.client.DivineLight.smooth;
import static com.hooman.wintersmp.network.DivineFx.*;

final class AuctionWisp {
    private record Flight(int target,ItemStack gem,long start) {}
    private static final ArrayList<Flight> flights=new ArrayList<>();
    private static ClientLevel scene;
    private static Vec3 origin;
    private static long until;

    private static final java.util.ArrayDeque<String> remarks=new java.util.ArrayDeque<>();
    private static int remarkAge;

    static void remark(String text) {
        if(!text.isBlank() && remarks.size()<8) remarks.addLast(text);
    }

    private static boolean mainSpeech() {
        return scene!=null && start!=Long.MIN_VALUE && scene.getGameTime()-start<DRAFT_TICKS;
    }

    private static void speakRemark() {
        String full=remarks.peekFirst();
        if(full==null || mainSpeech()) return;
        if(++remarkAge>60) {
            remarks.removeFirst();
            remarkAge=0;
            return;
        }
        int i=remarkAge-5;
        if(i>=0 && i<full.length() && !Character.isWhitespace(full.charAt(i))) DivineDialogue.oathVoice();
    }

    private static long start=Long.MIN_VALUE;
    private static int heard=-1, count;
    private static final int[] cues={16,88,166,234,320,388,459,538,615,703};
    private static final String[] lines={
        "Captains. Before you take your teams out of here...",
        "Which of you thinks you got the better deal?",
        "How much would you have paid for that last pick...",
        "if I’d shown you this first?",
        "Catastrophe gems. One for each of you.",
        "Try yours out. Get a feel for what it can do.",
        "Then imagine what I could do with all of them.",
        "When you find my forge, bring your team.",
        "I’d like to see how you decide who gets to wear me.",
        "Catch."
    };
    private static final ItemStack[] stones=java.util.Arrays.stream(CatastropheGem.values())
            .map(CatastropheGem::stack).toArray(ItemStack[]::new);

    static void logout() { clear(); remarks.clear(); remarkAge=0; }

    private static void clear() { start=Long.MIN_VALUE; heard=-1; scene=null; flights.clear(); until=0; }

    static void receive(DivineFx fx) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        if(scene!=mc.level) clear();
        scene=mc.level;
        origin=fx.start();
        long now=scene.getGameTime();
        if(fx.kind()==DivineFx.STARTER_FLIGHT)
            flights.add(new Flight(fx.caster(),Item.byId(fx.item()).getDefaultInstance(),now));
        else {
            count=Math.min(stones.length,fx.caster());
            if(fx.item()>0) {
                long sync=now-(DRAFT_TICKS-fx.item());
                if(start==Long.MIN_VALUE || Math.abs(sync-start)>2) start=sync;
                if(mc.screen instanceof AuctionScreen) mc.setScreen(null);
            } else { start=Long.MIN_VALUE; heard=-1; }
        }
        until=now+36;
    }

    private static int line(int age) {
        for(int i=cues.length-1;i>=0;i--) if(age>=cues[i]) return i;
        return -1;
    }

    static void advance(Minecraft mc) {
        if(mc.level!=null) speakRemark();
        if(scene==null || scene!=mc.level || start==Long.MIN_VALUE) return;
        int age=(int)(scene.getGameTime()-start);
        if(age<=heard || age>DRAFT_TICKS) return;
        int n=line(age);
        if(n>=0) {
            int i=age-cues[n];
            if(i<lines[n].length() && !Character.isWhitespace(lines[n].charAt(i))) DivineDialogue.oathVoice();
        }
        int[] beats={4,154,257,277,309,452,532,605,679,692,725,736};
        for(int beat:beats) if(beat>heard && beat<=age && age-beat<4) {
            var sound=switch(beat) {
                case 4,679,692 -> SoundEvents.WARDEN_HEARTBEAT;
                case 154,532 -> SoundEvents.CHAIN_PLACE;
                case 257,725 -> SoundEvents.EVOKER_CAST_SPELL;
                case 277 -> SoundEvents.AMETHYST_BLOCK_RESONATE;
                case 309,452 -> SoundEvents.AMETHYST_BLOCK_CHIME;
                case 736 -> SoundEvents.WARDEN_SONIC_BOOM;
                default -> SoundEvents.BEACON_ACTIVATE;
            };
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound,beat==736?1.45f:.84f,beat==736?.48f:.64f));
        }
        heard=age;
    }

    static void draw(GuiGraphics g,Minecraft mc) {
        if(mc.options.hideGui || mc.player==null) return;
        if(!mainSpeech() && !remarks.isEmpty() && remarkAge>=5) {
            String line=remarks.peekFirst();
            int opacity=(int)(255*smooth((60-remarkAge)/8.));
            if(opacity>5) {
                int y=g.guiHeight()-Math.max(91,mc.gui.leftHeight+35);
                int half=Math.min(g.guiWidth()/2-2,mc.font.width(line)/2+5);
                g.fill(g.guiWidth()/2-half,y-3,g.guiWidth()/2+half,y+11,(opacity/2)<<24);
                g.pose().pushPose();
                g.pose().translate(0,-15,0);
                caption(g,mc,line,remarkAge-4,(opacity<<24)|0xffd474);
                g.pose().popPose();
            }
        }
        if(scene==null || scene!=mc.level || start==Long.MIN_VALUE) return;
        int age=(int)(scene.getGameTime()-start);
        int n=line(age);
        if(n<0 || age>=DRAFT_TICKS) return;
        if(age>=736 && age<740) g.fill(0,0,g.guiWidth(),g.guiHeight(),((740-age)*16<<24)|0xffcb67);
        String full=lines[n];
        int end=n+1<cues.length?cues[n+1]-4:733;
        int alpha=(int)(255*smooth((end-age)/7.));
        if(alpha<6) return;
        caption(g,mc,full,age-cues[n]+1,(alpha<<24)|(n==9?0xff6153:0xffd474));
    }

    private static void caption(GuiGraphics g,Minecraft mc,String full,int visible,int color) {
        var text=full.substring(0,Math.min(full.length(),visible));
        float scale=Math.min(1f,(g.guiWidth()-18f)/mc.font.width(full));
        g.pose().pushPose();
        g.pose().translate(g.guiWidth()/2f,g.guiHeight()-Math.max(76,mc.gui.leftHeight+20),0);
        g.pose().scale(scale,scale,1);
        g.drawString(mc.font,text,-mc.font.width(full)/2,0,color,true);
        g.pose().popPose();
    }

    static void render(RenderLevelStageEvent e) {
        if(scene==null) return;
        var mc=Minecraft.getInstance();
        double t=scene.getGameTime()+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if(scene!=mc.level || t>=until) { clear(); return; }
        var cam=e.getCamera();
        Vec3 eye=cam.getPosition(), left=new Vec3(cam.getLeftVector()), up=new Vec3(cam.getUpVector());
        var buffers=mc.renderBuffers().bufferSource();
        var out=buffers.getBuffer(RenderType.debugQuads());
        var center=origin.subtract(eye).add(0,.16*Math.sin(t*.09),0);
        double age=start==Long.MIN_VALUE?-1:t-start;
        double bloom=smooth((age-254)/46.)*(1-smooth((age-682)/48.));
        double charge=smooth((age-675)/58.);
        center=center.add(0,.75*bloom,0);
        double size=(1.7+.55*smooth(age/50.)+.12*Math.sin(age*.15))*(1-.65*charge)*(1-smooth((age-736)/6.));
        CrimsonVision.spirit(out,center,left,up,t,size*smooth((until-t)/12.),true);
        if(age>=736 && age<762) {
            double u=(age-736)/26.;
            for(int i=0;i<140;i++) {
                double a=i*Math.PI/70;
                var ray=left.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                DivineEffects.square(out,center.add(ray.scale(5*u)),left,up,.09*(1-u),i%4==0?0xffffff:0xffb527,255);
                if(i%4==0) DivineEffects.square(out,center.add(ray.scale((3+i%7)*u)),left,up,.115*(1-u),0xfff5cc,255);
            }
        }
        if(bloom>0) for(int i=0;i<count;i++) {
            double angle=i*2*Math.PI/count+age*.019+charge*4;
            for(int j=1;j<=13;j++) DivineEffects.square(out,orbit(center,angle-j*.024,bloom),left,up,
                    (.046-.0028*j)*bloom,j==1?0xffffff:0xffb538,255);
        }
        flights.removeIf(f->t-f.start>=GEM_FLIGHT);
        for(var f:flights) {
            var target=scene.getEntity(f.target);
            if(target==null) continue;
            double u=(t-f.start)/GEM_FLIGHT;
            var end=target.position().subtract(eye).add(0,1,0);
            for(int k=1;k<=10;k++) {
                double v=Math.max(0,u-k*.015);
                DivineEffects.square(out,arc(center,end,v),left,up,.055-k*.004,k%3==0?0xffffff:0xffbc36,255);
            }
        }
        buffers.endBatch(RenderType.debugQuads());
        if(bloom>0) for(int i=0;i<count;i++) {
            double a=i*2*Math.PI/count+age*.019+charge*4;
            var p=orbit(center,a,bloom);
            var pose=new PoseStack();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(cam.rotation());
            pose.mulPose(Axis.YP.rotation((float)(.55*Math.sin(a+t*.04))));
            pose.mulPose(Axis.ZP.rotationDegrees(40));
            float r=(float)(.86*bloom);
            pose.scale(r,r,r);
            mc.getItemRenderer().renderStatic(stones[i],ItemDisplayContext.NONE,15728880,0,pose,buffers,scene,i);
        }
        for(var f:flights) {
            var target=scene.getEntity(f.target);
            if(target==null) continue;
            double u=(t-f.start)/GEM_FLIGHT;
            var at=arc(center,target.position().subtract(eye).add(0,1,0),u);
            if(at.lengthSqr()<.36) continue;
            var pose=new PoseStack();
            pose.translate(at.x,at.y,at.z);
            pose.mulPose(cam.rotation());
            pose.mulPose(Axis.YP.rotation((float)(u*6.28)));
            float s=(float)(.85*DivineLight.smooth((1-u)*5));
            pose.scale(s,s,s);
            mc.getItemRenderer().renderStatic(f.gem,ItemDisplayContext.NONE,15728880,0,pose,buffers,scene,f.target);
        }
        if(bloom>0 || !flights.isEmpty()) buffers.endBatch();
    }

    private static Vec3 orbit(Vec3 c,double a,double r) {
        return c.add(3.45*r*Math.cos(a),1.3*r*Math.sin(a),2.65*r*Math.sin(a));
    }

    private static Vec3 arc(Vec3 start,Vec3 end,double u) {
        return start.lerp(end,u).add(0,2*Math.sin(Math.PI*u),0);
    }
}
