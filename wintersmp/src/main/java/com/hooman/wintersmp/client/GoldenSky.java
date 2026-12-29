package com.hooman.wintersmp.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;


/** Divide a full sphere into irregular panes once, then light it from the oath outward. */
final class GoldenSky {
    private GoldenSky() {}
    private record Edge(Vec3 a,Vec3 b,Vec3 seed) {}
    private static final List<Edge> EDGES=cracks();
    private static final int[] LIGHTS={0xff7750,0xffe082,0x74dfff,0xffc027,0x96ffce,0xff9ee0,0xc5abff};
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final double RADIUS=48;
    // Spherical Voronoi cells: clip a tangent polygon against neighboring bisectors.
    private static List<Edge> cracks() {
        var seeds=new ArrayList<Vec3>();
        var result=new ArrayList<Edge>();
        for(int i=0;i<512;i++) {
            double y=1-(i+.5)/256, r=Math.sqrt(1-y*y), theta=i*2.39996323;
            seeds.add(new Vec3(r*Math.cos(theta),y,r*Math.sin(theta)));
        }
        for(Vec3 seed:seeds) {
            Vec3 u=seed.cross(new Vec3(0,1,0)).normalize().scale(.3), v=seed.cross(u);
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
            Vec3 last=polygon.getLast().normalize().scale(RADIUS);
            for(Vec3 point:polygon) {
                Vec3 end=point.normalize().scale(RADIUS);
                result.add(new Edge(last,end,seed.scale(RADIUS)));
                last=end;
            }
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

    static void draw(VertexConsumer out,Vec3 eye,Vec3 focus,double t) {
        Vec3 axis=focus.subtract(eye).multiply(1,0,1).normalize();
        Vec3 left=axis.cross(UP).normalize();
        double fade=Math.clamp((222-t)/5,0,1);
        if(fade<=0) return;
        Vec3 origin=eye;
        for(var edge:EDGES) {
            double distance=Math.acos(edge.seed.y/RADIUS)*20/Math.PI;
            double rim=Math.min(t*1.4,(222-t)*1.25);
            double f=fade*Math.clamp((rim-distance)*.8,0,1);
            if(f<=0) continue;
            Vec3 offset=origin;
            Vec3 a=offset.add(edge.a),b=offset.add(edge.b),mid=offset.add(edge.seed);
            double shine=(distance>rim-2?1.22:.83)+.17*Math.sin(t*.11+edge.seed.x*.55+edge.seed.z*.32);
            point(out,a,0xffad1c,219*f);
            point(out,b,0xffad1c,219*f);
            point(out,mid,0x592008,120*f);
            point(out,mid,0x592008,120*f);
            Vec3 side=edge.seed.cross(b.subtract(a)).normalize().scale(2.5);
            a=a.subtract(edge.a.scale(.002));
            b=b.subtract(edge.b.scale(.002));
            stripe(out,a,b,side.scale(.17),0xffb112,65*f*shine);
            stripe(out,a,b,side.scale(.074),0xffda4c,170*f*shine);
            stripe(out,a,b,side.scale(.049),0xfffbdc,Math.min(255,247*f*shine));
        }

        double form=Math.clamp((t-15)/19,0,1)*Math.clamp((222-t)/24,0,1);
        if(form<=0) return;
        Vec3 core=eye.add(axis.scale(4.8)).add(0,.74+Math.sin(t*.06)*.09,0);
        // Seven individual paths expand before the light fades.
        double release=Math.clamp((t-175)/43,0,1);
        double spread=form*(1.16+release*release*8);
        for(int i=0;i<7;i++) {
            double tilt=i*Math.PI/7;
            Vec3 plane=left.scale(Math.cos(tilt)).add(UP.scale(Math.sin(tilt)));
            Vec3 normal=UP.scale(Math.cos(tilt)).subtract(left.scale(Math.sin(tilt)));
            for(int j=0;j<64;j++) {
                double a=i*2.4+(t-j*.42)*(.042+i*.004);
                Vec3 pos=core.add(plane.scale(Math.cos(a)*1.15*spread))
                        .add(normal.scale(Math.sin(a)*.65*spread)).add(axis.scale(Math.sin(a)*spread*.93));
                double q=1-j/64.;
                int color=LIGHTS[i];
                stripe(out,pos.subtract(left.scale(.041*q)),pos.add(left.scale(.041*q)),UP.scale(.041*q),color,230*q*form);
                if(j==0) {
                    star(out,pos,left,.26,color,form);
                    star(out,pos.add(axis.scale(-.02)),left,.1,0xffffff,form);
                }
            }
        }
        for(int i=0;i<112;i++) {
            double angle=i*2.4+t*.05;
            double r=(.32+.16*Math.sin(i*17.5+t*.057))*form;
            Vec3 p=core.add(left.scale(r*Math.sin(angle))).add(UP.scale(r*Math.cos(angle)));
            stripe(out,p.subtract(left.scale(.014)),p.add(left.scale(.014)),UP.scale(.017),
                    i%3==0?0xffbe37:0xffffff,208*form);
        }
        for(int i=0;i<180;i++) {
            double s=i/180.;
            double a=t*.115+s*18.85;
            double radius=(.1+.83*s)*form;
            var point=core.add(left.scale(radius*Math.cos(a))).add(UP.scale(radius*Math.sin(a)))
                    .add(axis.scale((s-.5)*1.5));
            double size=.012+.019*(1-s);
            stripe(out,point.subtract(left.scale(size)),point.add(left.scale(size)),UP.scale(size),
                    i%5==0?0xffc548:0xfff7d3,215*form);
        }
        star(out,core,left,.64,0xffffff,form);
    }

    private static void star(VertexConsumer out,Vec3 p,Vec3 left,double size,int color,double fade) {
        for(int i=12;i>=1;i--) {
            double l=size*i/12., w=size*.12/i;
            stripe(out,p.subtract(left.scale(l)),p.add(left.scale(l)),UP.scale(w),color,175*fade);
            stripe(out,p.subtract(UP.scale(l*1.35)),p.add(UP.scale(l*1.35)),left.scale(w),color,175*fade);
        }
    }
}
