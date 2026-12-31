package com.hooman.wintersmp.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.function.Consumer;

/**
 * Soft light made of plain quads whose edges fade to nothing. It is painted once the world is finished, straight onto the
 * picture, so it looks the same whether or not a shader pack drew that world, and what stands in front still hides it.
 * Positions are from the camera.
 */
final class DivineLight extends RenderType {
    private DivineLight() { super("",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,0,false,false,()->{},()->{}); }

    /** Lies over what is behind it. No depth is written, so layers of light never cut into each other. */
    private static final RenderType SOFT=create("wintersmp_divine_light",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,1<<16,false,false,
            CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    /** Call from the stage after the level. */
    static void paint(RenderLevelStageEvent event,Consumer<VertexConsumer> painter) {
        var mc=Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(true);
        var modelView=RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(),VertexSorting.DISTANCE_TO_ORIGIN);
        try {
            var buffers=mc.renderBuffers().bufferSource();
            painter.accept(buffers.getBuffer(SOFT));
            buffers.endBatch(SOFT);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    static void vertex(VertexConsumer out,Vec3 p,int color,double alpha) {
        out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor((int)(255*Math.clamp(alpha,0,1))<<24|color&0xffffff);
    }

    /** A round glow, brightest in the middle. */
    static void disc(VertexConsumer out,Vec3 c,Vec3 a,Vec3 b,double radius,int color,double alpha) {
        if(alpha<=.004 || radius<=0) return;
        int n=20;
        for(int i=0;i<n;i+=2) {
            vertex(out,c,color,alpha);
            for(int j=0;j<=2;j++) {
                double t=(i+j)*2*Math.PI/n;
                vertex(out,c.add(a.scale(radius*Math.cos(t))).add(b.scale(radius*Math.sin(t))),color,0);
            }
        }
    }

    /** A ray from the middle that narrows and fades towards its tip. */
    static void ray(VertexConsumer out,Vec3 c,Vec3 along,Vec3 across,double length,double width,int color,double alpha) {
        vertex(out,c,color,alpha);
        vertex(out,c.add(across.scale(width)),color,0);
        vertex(out,c.add(along.scale(length)),color,0);
        vertex(out,c.subtract(across.scale(width)),color,0);
    }

    /**
     * A four-pointed star as the Celestial Sapphire's are: hollow curved sides, arms with a lit and a shaded half, and a
     * white-hot heart. {@code a} and {@code b} are the way it faces, {@code r} its reach.
     */
    static void star(VertexConsumer out,Vec3 c,Vec3 a,Vec3 b,double spin,double r,int color,double alpha) {
        if(alpha<=.004 || r<=0) return;
        disc(out,c,a,b,r*1.25,color,.42*alpha);
        int lit=mix(color,0xffffff,.5), shade=mix(color,0x101030,.15), heart=mix(color,0xffffff,.85);
        int segs=6;
        for(int arm=0;arm<4;arm++) {
            double p=spin+arm*Math.PI/2, q=p+Math.PI/2, m=p+Math.PI/4;
            double px=Math.cos(p)*r, py=Math.sin(p)*r, qx=Math.cos(q)*r, qy=Math.sin(q)*r, mx=-Math.cos(m)*r*.06, my=-Math.sin(m)*r*.06;
            Vec3[] rim=new Vec3[segs+1];
            for(int k=0;k<=segs;k++) {
                double t=k/(double)segs, u=1-t;
                rim[k]=c.add(a.scale(u*u*px+2*u*t*mx+t*t*qx)).add(b.scale(u*u*py+2*u*t*my+t*t*qy));
            }
            for(int k=0;k<segs;k+=2) {
                // Each curve runs from one arm to the next: its first half is one arm's shaded side, its second the next one's lit side.
                int edge=k+1<segs/2.?shade:k+1>segs/2.?lit:color;
                vertex(out,c,heart,alpha);
                vertex(out,rim[k],edge,.95*alpha);
                vertex(out,rim[k+1],edge,.95*alpha);
                vertex(out,rim[k+2],edge,.95*alpha);
            }
            Vec3 along=a.scale(Math.cos(p)).add(b.scale(Math.sin(p))), across=a.scale(-Math.sin(p)).add(b.scale(Math.cos(p)));
            ray(out,c,along,across,r*.92,r*.055,0xffffff,.9*alpha);
        }
        disc(out,c,a,b,r*.3,0xffffff,alpha);
    }

    /** A length of a ribbon, bright along its middle and fading to both sides. */
    static void ribbon(VertexConsumer out,Vec3 p,Vec3 q,Vec3 sideP,Vec3 sideQ,int colorP,int colorQ,double alphaP,double alphaQ) {
        for(int s=-1;s<=1;s+=2) {
            vertex(out,p,colorP,alphaP);
            vertex(out,q,colorQ,alphaQ);
            vertex(out,q.add(sideQ.scale(s)),colorQ,0);
            vertex(out,p.add(sideP.scale(s)),colorP,0);
        }
    }

    static int mix(int a,int b,double f) { return net.minecraft.util.FastColor.ARGB32.lerp((float)Math.clamp(f,0,1),a|0xff000000,b|0xff000000)&0xffffff; }

    static double smooth(double x) {
        double u=Math.clamp(x,0,1);
        return u*u*(3-2*u);
    }
}
