package com.hooman.wintersmp.client;

import com.hooman.wintersmp.network.DivineFx;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import static com.hooman.wintersmp.network.DivineFx.*;
import static com.hooman.wintersmp.client.DivineEffects.square;

/** Pixel billboards are generated locally from one cast or segment, never sent individually. */
final class CrimsonEffects {
    private static final double TAU=Math.PI*2;
    private static final int DARK=0x57081c, RED=0xaf082d, PINK=0xf41c53;
    private static final String[] DROP={"..oo..",".orpo.","orppro","orpwro",".orro.","..oo.."};
    private static final Vec3 UP=new Vec3(0,1,0);

    private static void drop(VertexConsumer out,Vec3 pos,Vec3 left,Vec3 up,double size,int alpha) {
        if(pos.lengthSqr()<.36) return;
        for(int y=0;y<DROP.length;y++) for(int x=0;x<DROP[y].length();x++) {
            int color=switch(DROP[y].charAt(x)) {
                case 'o' -> DARK; case 'r' -> RED; case 'p' -> PINK; case 'w' -> 0xff7590; default -> 0;
            };
            if(color!=0) square(out,pos.add(left.scale((x-2.5)*size)).add(up.scale((y-2.5)*size)),
                    left,up,size*1.01,color,alpha);
        }
    }

    static void draw(VertexConsumer out,DivineFx fx,Vec3 start,Vec3 end,double age,int alpha,Vec3 left,Vec3 up) {
        switch(fx.kind()) {
            case SAW -> {
                Vec3 travel=end.subtract(start).normalize();
                Vec3 side=Math.abs(travel.y)>.99?new Vec3(1,0,0):travel.cross(UP).normalize();
                Vec3 pos=start.lerp(end,Math.min(1,age));
                if(age<1.1) {
                    for(int i=0;i<96;i++) {
                        double a=TAU*i/96+(age+fx.item())*.68;
                        double r=.8+.27*(i%8)/7;
                        Vec3 at=pos.add(side.scale(r*Math.sin(a))).add(travel.scale(r*Math.cos(a)));
                        square(out,at,left,up,.115,i%8<5?RED:PINK,alpha);
                        square(out,pos.lerp(at,.64),left,up,.10,DARK,alpha);
                    }
                }
                for(int i=0;i<10;i++) {
                    Vec3 at=start.lerp(end,i*.1).add(side.scale(.7*Math.sin(i*9+fx.item()))).add(0,age*.022,0);
                    square(out,at,left,up,.075,i%3==0?PINK:DARK,alpha);
                }
            }
            case SPORE -> {
                double grow=Math.clamp(age/18,0,1), retreat=Math.clamp((age-141)/19,0,1);
                // The stalk unwinds from the ground up before the canopy closes.
                for(int arm=0;arm<5;arm++) for(int j=0;j<68;j++) {
                    double t=j/68.;
                    if(t>grow || t<retreat) continue;
                    double r=.22+1.10*Math.sin(t*Math.PI),a=TAU*(arm/5.+t*1.12)+age*.10;
                    Vec3 at=start.add(r*Math.sin(a),t*10,r*Math.cos(a));
                    square(out,at,left,up,.115,(arm+j)%4==0?DARK:arm%2==0?PINK:RED,alpha);
                }
                double open=Math.clamp((age-12)/17,0,1)*(1-retreat*retreat);
                if(open>0) for(int ray=0;ray<40;ray++) for(int j=1;j<=52;j++) {
                    double t=j/52.;
                    if(t>open) continue;
                    double a=TAU*ray/40+.47*t+age*.011;
                    double r=12*Math.pow(t,1.42);
                    Vec3 at=start.add(r*Math.cos(a),10+3*Math.sin(t*1.8)+2*t*t*t*t+.32*Math.sin(age*.09+ray*.6+t*6),r*Math.sin(a));
                    square(out,at,left,up,.09,(j+ray+(int)(age*.6))%13==0?PINK:ray%3==0?RED:DARK,alpha);
                }
                for(int i=0;i<96;i++) {
                    double a=TAU*i/96;
                    square(out,start.add(12*Math.cos(a),.11,12*Math.sin(a)),left,up,.085,RED,alpha);
                }
            }
            case RUSH -> {
                for(int i=0;i<9;i++) {
                    double a=i*2.4+fx.start().y;
                    Vec3 p=start.lerp(end,i/9.).add(.47*Math.sin(a),.7-age*.045,.47*Math.cos(a));
                    if(i==2 || i==7) drop(out,p,left,up,.042,alpha);
                    else square(out,p,left,up,.09,i%2==0?RED:DARK,alpha);
                }
            }
            case SPLASH -> {
                for(int i=0;i<88;i++) {
                    double a=i*2.4,r=(.08+.023*(i%8))*age;
                    Vec3 p=start.add(r*Math.sin(a),.2+age*(.1+.05*(i%7))-.015*age*age,r*Math.cos(a));
                    if(i%11==0) drop(out,p,left,up,.047,alpha);
                    else square(out,p,left,up,.055+i%4*.025,i%4==0?PINK:DARK,alpha);
                }
                for(int i=0;i<56;i++) {
                    double a=TAU*i/56;
                    square(out,start.add(age*.22*Math.sin(a),.14,age*.22*Math.cos(a)),left,up,.075,RED,alpha);
                }
            }
            case VEIN -> {
                int n=Math.clamp((int)(start.distanceTo(end)*6),6,128);
                for(int i=0;i<n;i++) {
                    double t=i/(double)n;
                    Vec3 p=start.lerp(end,t).add(0,-.55*Math.sin(t*Math.PI),0);
                    square(out,p,left,up,.065,i%5==0?PINK:RED,alpha);
                }
                drop(out,start.lerp(end,.5).add(0,-.55,0),left,up,.035,alpha);
            }
        }
    }
}
