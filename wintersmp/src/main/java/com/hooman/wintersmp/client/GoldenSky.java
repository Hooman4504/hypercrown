package com.hooman.wintersmp.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;


/** Divide a full sphere into irregular panes once, then light it from the oath outward. */
final class GoldenSky {
    static final int DURATION=222;
    private GoldenSky() {}
    private record Pane(Vec3 center, List<Vec3> corners, double phase) {}
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final List<Pane> PANES=cracks();

    // Spherical Voronoi cells: clip a tangent polygon against neighboring bisectors.
    private static List<Pane> cracks() {
        var random=new Random(0xD17117A5L);
        var seeds=new ArrayList<Vec3>();
        var result=new ArrayList<Pane>();
        int count=864;
        for(int i=0;i<count;i++) {
            double y=1-2*(i+.5)/count, r=Math.sqrt(1-y*y), theta=i*2.39996323;
            Vec3 seed=new Vec3(r*Math.cos(theta),y,r*Math.sin(theta));
            Vec3 u=seed.cross(UP).normalize(), v=seed.cross(u);
            double angle=random.nextDouble()*Math.TAU, jitter=.061*Math.sqrt(random.nextDouble());
            seeds.add(seed.add(u.scale(jitter*Math.cos(angle))).add(v.scale(jitter*Math.sin(angle))).normalize());
        }
        for(Vec3 seed:seeds) {
            Vec3 u=seed.cross(UP).normalize().scale(.3), v=seed.cross(u);
            var polygon=List.of(seed.add(u).add(v),seed.subtract(u).add(v),
                    seed.subtract(u).subtract(v),seed.add(u).subtract(v));
            for(Vec3 other:seeds) {
                if(seed==other || seed.distanceToSqr(other)>.16) continue;
                Vec3 n=other.subtract(seed), prev=polygon.getLast();
                double a=prev.dot(n);
                List<Vec3> cut=new ArrayList<>();
                for(Vec3 next:polygon) {
                    double b=next.dot(n);
                    if((a<=0)!=(b<=0)) cut.add(prev.lerp(next,a/(a-b)));
                    if(b<=0) cut.add(next);
                    prev=next;
                    a=b;
                }
                polygon=cut;
            }
            var corners=polygon.stream().map(Vec3::normalize).toList();
            Vec3 center=corners.stream().reduce(Vec3.ZERO,Vec3::add).normalize();
            result.add(new Pane(center,corners,random.nextDouble()*Math.TAU));
        }
        return result;
    }

    private static void point(VertexConsumer out,Vec3 p,int color,double alpha) {
        out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor(((int)alpha<<24)|color);
    }
    private static void stripe(VertexConsumer out,Vec3 a,Vec3 b,Vec3 w,int color,double opacity) {
        point(out,a.subtract(w),color,opacity);
        point(out,b.subtract(w),color,opacity);
        point(out,b.add(w),color,opacity);
        point(out,a.add(w),color,opacity);
    }

    // Apply the same latitude-dependent drift to both sides of every seam.
    private static Vec3 drift(Vec3 p,double t) {
        double yaw=.0038*t+.033*Math.sin(6*p.y+t*.041);
        double s=Math.sin(yaw), c=Math.cos(yaw);
        return new Vec3(p.x*c+p.z*s,p.y,p.z*c-p.x*s);
    }

    // Each band is part of the opaque surface. Overlaid translucent lines would
    // fight the depth buffer, particularly on clients with long view distances.
    private static void band(VertexConsumer out,Vec3 a,Vec3 b,Vec3 mid,double start,double end,int outer,int inner) {
        inset(out,a,mid,start,outer);
        inset(out,b,mid,start,outer);
        inset(out,b,mid,end,inner);
        inset(out,a,mid,end,inner);
    }

    private static void inset(VertexConsumer out,Vec3 p,Vec3 mid,double f,int color) {
        out.addVertex((float)(p.x*(1-f)+mid.x*f),(float)(p.y*(1-f)+mid.y*f),
                (float)(p.z*(1-f)+mid.z*f)).setColor(color);
    }

    private static void sky(VertexConsumer out,double t) {
        var renderer=Minecraft.getInstance().gameRenderer;
        Vec3 look=new Vec3(renderer.getMainCamera().getLookVector());
        // Camera-relative like the vanilla sky. Keep depth testing so terrain
        // and players occlude the shell, even at minimum render distance.
        double radius=renderer.getDepthFar()*.85;
        double rim=Math.min(t*1.4,(DURATION-t)*1.25);
        for(var pane:PANES) {
            Vec3 direction=drift(pane.center,t);
            if(direction.dot(look)<-.2) continue;
            double depth=rim-Math.acos(direction.y)*20/Math.PI;
            if(depth<=0) continue;
            int alpha=(int)(255*Math.min(1,depth*.8))<<24;
            double wave=.5+.5*Math.sin(9*direction.x+5*direction.z+6*direction.y-t*.09);
            float shine=(float)Math.min(1,.72*wave+.14+.14*Math.sin(pane.phase+t*.06)+Math.max(0,2-depth));
            int white=alpha|0xffffff;
            int hot=alpha|FastColor.ARGB32.lerp(shine,0xfff9bf,0xffffff);
            int gold=alpha|FastColor.ARGB32.lerp(shine,0xffa008,0xffdf4e);
            int amber=alpha|FastColor.ARGB32.lerp(shine,0xa84403,0xff9a05);
            int dark=alpha|FastColor.ARGB32.lerp(shine,0x361006,0x7d3204);
            Vec3 mid=direction.scale(radius);
            Vec3 a=drift(pane.corners.getLast(),t).scale(radius);
            for(Vec3 corner:pane.corners) {
                Vec3 b=drift(corner,t).scale(radius);
                band(out,a,b,mid,0,.063,white,hot);
                band(out,a,b,mid,.063,.12,hot,gold);
                band(out,a,b,mid,.12,.34,gold,amber);
                band(out,a,b,mid,.34,.81,amber,dark);
                band(out,a,b,mid,.81,1,dark,dark);
                a=b;
            }
            Vec3 side=direction.cross(UP).normalize();
            Vec3 up=side.cross(direction);
            double phase=pane.phase;
            double pulse=Math.pow(.5+.5*Math.sin(t*.16+phase),4);
            Vec3 glint=mid.scale(.98).add(side.scale(radius*.031*Math.cos(phase)))
                    .add(up.scale(radius*.027*Math.sin(phase*3+t*.035)));
            sparkle(out,glint,side,up,radius*(.003+.016*pulse),(alpha>>>24)*(.53+.47*pulse));
        }
    }

    private static void sparkle(VertexConsumer out,Vec3 p,Vec3 side,Vec3 up,double size,double alpha) {
        Vec3 x=side.scale(size), y=up.scale(size*1.22);
        for(int i=0;i<4;i++) {
            point(out,p,0xffffff,alpha);
            point(out,p.add(x),0xffed97,0);
            point(out,p.add(x.add(y).scale(.18)),0xfff0c7,alpha*.8);
            point(out,p.add(y),0xffed97,0);
            Vec3 next=x.scale(-1);
            x=y;
            y=next;
        }
    }

    static void draw(VertexConsumer out,Vec3 eye,Vec3 focus,double t) {
        if(t>=DURATION) return;
        sky(out,t);
    }
}
