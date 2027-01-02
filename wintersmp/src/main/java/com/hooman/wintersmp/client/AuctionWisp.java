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

final class AuctionWisp {
    private record Flight(int target,ItemStack gem,long start) {}
    private static final ArrayList<Flight> flights=new ArrayList<>();
    private static ClientLevel scene;
    private static Vec3 origin;
    private static long until;

    static void clear() { scene=null; flights.clear(); until=0; }

    static void receive(DivineFx fx) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        if(scene!=mc.level) clear();
        scene=mc.level;
        origin=fx.start();
        long now=scene.getGameTime();
        if(fx.kind()==DivineFx.STARTER_FLIGHT)
            flights.add(new Flight(fx.caster(),Item.byId(fx.item()).getDefaultInstance(),now));
        else if(fx.item()>0 && mc.screen instanceof AuctionScreen) mc.setScreen(null);
        until=now+36;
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
        CrimsonVision.spirit(out,center,left,up,t,1.7*DivineLight.smooth((until-t)/12.),true);
        flights.removeIf(f->t-f.start>=24);
        for(var f:flights) {
            var target=scene.getEntity(f.target);
            if(target==null) continue;
            double u=(t-f.start)/24.;
            var end=target.position().subtract(eye).add(0,1,0);
            for(int k=1;k<=10;k++) {
                double v=Math.max(0,u-k*.015);
                DivineEffects.square(out,arc(center,end,v),left,up,.055-k*.004,k%3==0?0xffffff:0xffbc36,255);
            }
        }
        buffers.endBatch(RenderType.debugQuads());
        for(var f:flights) {
            var target=scene.getEntity(f.target);
            if(target==null) continue;
            double u=(t-f.start)/24.;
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
        if(!flights.isEmpty()) buffers.endBatch();
    }

    private static Vec3 arc(Vec3 start,Vec3 end,double u) {
        return start.lerp(end,u).add(0,2*Math.sin(Math.PI*u),0);
    }
}
