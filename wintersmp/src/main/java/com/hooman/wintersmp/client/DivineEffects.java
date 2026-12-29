package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.DivineFx;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import org.joml.Vector3f;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

import static com.hooman.wintersmp.network.DivineFx.*;

/** Casts stay in world space. Only the dotted trail faces the observer. */
@EventBusSubscriber(modid=WinterSmp.MODID, value=Dist.CLIENT)
public final class DivineEffects {
    private DivineEffects() {}
    private static final Vec3 UP=new Vec3(0,1,0), EAST=new Vec3(1,0,0), SOUTH=new Vec3(0,0,1);
    private static final int WHITE=0xfff8dc, PALE=0xffdf75, GOLD=0xe6a700, AMBER=0xab6b08;
    private record Cast(DivineFx fx, long born, int duration, Entity target) {}
    private static final List<Cast> active=new ArrayList<>();
    private static ClientLevel scene;
    private static final java.util.ArrayDeque<Integer> announcements=new java.util.ArrayDeque<>();
    private static int speaking;
    private static long clock;
    private static String message() {
        return net.minecraft.network.chat.Component.translatable("divine.wintersmp.oath_global").getString();
    }

    public static void receive(DivineFx fx) {
        var level=Minecraft.getInstance().level;
        if(level==null) return;
        if(scene!=level) active.clear();
        scene=level;
        Entity target=null;
        if(fx.kind()==CHAIN && fx.item()!=0) target=level.getEntity(fx.item());
        if(fx.kind()==BIND) {
            target=level.getEntity((int)fx.end().x);
            if(target==null) return;
        }
        if(fx.kind()==OATH_LINE) {
            announcements.addLast(303);
            return;
        }
        if(fx.kind()==COUNTER || fx.kind()==WARD)
            active.removeIf(c -> c.fx.caster()==fx.caster() && c.fx.kind()==WARD);
        int duration=switch(fx.kind()) {
            case OATH -> 492;
            case CHAIN -> 15;
            case WARD -> 30;
            case SLAM -> 27;
            case BIND -> 100;
            default -> 0;
        };
        String sample=switch(fx.kind()) {
            case OATH -> "oath";
            case WARD,COUNTER -> "ward";
            case CHAIN -> "chain";
            case SLAM -> "impact";
            default -> null;
        };
        if(sample!=null) {
            var at=fx.start();
            var sound=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(WinterSmp.id("divine."+sample));
            scene.playLocalSound(at.x,at.y,at.z,sound,net.minecraft.sounds.SoundSource.PLAYERS,1f,1f,false);
        }
        if(duration>0) active.add(new Cast(fx,clock,duration,target));
        switch(fx.kind()) {
            case COUNTER -> burst(fx.start(),1.6,false);
            case WARD -> burst(fx.end(),.9,false);
            case SLAM -> burst(fx.start(),4,true);
            case LINK -> {
                int count=Math.clamp((int)Math.ceil(fx.start().distanceTo(fx.end())*8),1,160);
                for(int i=0;i<=count;i++)
                    particle(ParticleTypes.FIREWORK,fx.start().lerp(fx.end(),i/(double)count),Vec3.ZERO,20);
            }
        }
    }

    private static void particle(ParticleOptions type,Vec3 pos,Vec3 velocity,int lifetime) {
        var p=Minecraft.getInstance().particleEngine.createParticle(type,pos.x,pos.y,pos.z,0,0,0);
        if(p!=null) {
            p.setParticleSpeed(velocity.x,velocity.y,velocity.z);
            p.setLifetime(lifetime);
        }
    }

    private static void burst(Vec3 center,double radius,boolean ground) {
        var rng=scene.random;
        var floor=scene.getBlockState(BlockPos.containing(center.add(0,-.1,0)));
        var debris=new BlockParticleOption(ParticleTypes.BLOCK,floor);
        for(int i=0;i<(ground?64:15);i++) {
            double angle=rng.nextDouble()*2*Math.PI;
            Vec3 outward=new Vec3(Math.cos(angle),0,Math.sin(angle));
            Vec3 pos=center.add(outward.scale(rng.nextDouble()*radius*.65))
                    .add(0,ground?.14:(rng.nextDouble()-.5)*radius,0);
            Vec3 v=outward.scale(.03+rng.nextDouble()*(ground?.32:.10))
                    .add(0,ground?.08+rng.nextDouble()*.22:rng.nextDouble()*.18-.075,0);
            particle(ParticleTypes.FIREWORK,pos,v,14+rng.nextInt(10));
            if(ground && !floor.isAir()) particle(debris,pos,v.add(0,.17,0),13+rng.nextInt(8));
        }
    }

    // Low-frequency beats in divine_oath. The pulse tightens as the beam breaks.
    private static final int FIRST_CRACK=126, SECOND_CRACK=145, SHATTER=161;
    private static final int FORM=SHATTER+4, ORBIT_START=179, ORBIT_END=209, DOME_START=OATH_REVEAL+4;
    private static final int[] HEARTBEATS={SHATTER,SHATTER+18,SHATTER+31,SHATTER+41,SHATTER+51};
    private static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(1f,.72f,.21f),.95f);

    private static void oathImpact(Cast cast,int tick) {
        Vec3 forward=cast.fx.end().subtract(cast.fx.start()).multiply(1,0,1).normalize();
        Vec3 side=forward.cross(UP);
        if(tick==FIRST_CRACK || tick==SECOND_CRACK || tick==SHATTER) {
            var original=new ItemParticleOption(ParticleTypes.ITEM,
                    net.minecraft.world.item.Item.byId(cast.fx.item()).getDefaultInstance());
            int fragments=tick==SHATTER?32:5;
            for(int i=0;i<fragments;i++) {
                double angle=i*2.39996;
                Vec3 direction=side.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                particle(original,cast.fx.end(),direction.scale(tick==SHATTER?.22:.08),8+i%4);
            }
        }
        if(tick>=FORM && tick<ORBIT_START && tick%2==0) {
            double rise=(tick-FORM)/(double)(ORBIT_START-FORM);
            for(int i=0;i<12;i++) {
                double angle=i*Math.PI/6+rise*2.7;
                Vec3 outward=side.scale(Math.cos(angle)).add(forward.scale(Math.sin(angle)));
                double radius=.37+.23*Math.sin(Math.PI*rise);
                Vec3 pos=cast.fx.end().add(outward.scale(radius)).add(0,(rise-.5)*1.2,0);
                particle(GOLD_DUST,pos,outward.scale(.047).add(0,.044,0),10);
                if(i%3==0) particle(ParticleTypes.END_ROD,pos,outward.scale(.085).add(0,.07,0),9);
            }
        }
        if(tick>=ORBIT_START && tick<ORBIT_END && tick%2==0) {
            Vec3 gem=orbit(cast,tick,1f);
            particle(ParticleTypes.END_ROD,gem,UP.scale(.012),9);
            particle(GOLD_DUST,gem,UP.scale(.008),10);
        }
        if(tick!=67 && tick!=SHATTER && tick!=OATH_REVEAL) return;
        Vec3 center=tick==OATH_REVEAL?orbit(cast,tick,1f):cast.fx.end();
        boolean reveal=tick==OATH_REVEAL;
        int spokes=reveal?40:22;
        for(int i=0;i<spokes;i++) {
            double angle=2*Math.PI*i/spokes;
            Vec3 radial=side.scale(Math.cos(angle)).add(forward.scale(Math.sin(angle)));
            double speed=reveal?.23:.14;
            particle(ParticleTypes.END_ROD,center.add(radial.scale(.15)),radial.scale(speed),13);
            double lift=.48*Math.sin(angle*3+.35);
            Vec3 spray=radial.add(UP.scale(lift)).scale(speed*(.8+scene.random.nextDouble()*.85));
            particle(GOLD_DUST,center,spray,14+i%6);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Minecraft.getInstance().isPaused()) return;
        clock++;
        if(speaking>0) speaking--;
        for(int n=announcements.size();n>0;n--) {
            int remaining=announcements.removeFirst()-1;
            if(remaining<=0 && speaking==0) speaking=111;
            else announcements.addLast(Math.max(0,remaining));
        }
        if(speaking>0) {
            int i=111-speaking;
            String text=message();
            if(i<text.length() && !Character.isWhitespace(text.charAt(i))) DivineDialogue.oathVoice();
        }
        if(scene==null) return;
        if(scene!=Minecraft.getInstance().level) {
            clear();
            return;
        }
        for(var c:active) if(c.fx.kind()==OATH) {
            int t=(int)(clock-c.born);
            Vec3 center=c.fx.end();
            oathImpact(c,t);
            // Impact peaks in the supplied 24.6-second recording, measured in 50ms frames.
            if(t==440) burst(center,1.2,false);
            if(t<150 && t%4==0) particle(ParticleTypes.END_ROD,center.add(Math.cos(t*2.4)*1.1,-1.2,Math.sin(t*2.4)*1.1),
                    UP.scale(.075),26);
        }
        active.removeIf(c -> clock-c.born>=c.duration || c.target!=null && !c.target.isAlive());
    }

    private static void clear() { active.clear(); scene=null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { clear(); announcements.clear(); speaking=0; }

    private static double localOath() {
        var mc=Minecraft.getInstance();
        if(mc.player!=null && scene==mc.level && scene!=null)
            for(var c:active) if(c.fx.kind()==OATH && c.fx.caster()==mc.player.getId())
                return clock-c.born;
        return -1;
    }

    @SubscribeEvent public static void hand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        double t=localOath();
        if(t>=0 && t<OATH_REVEAL && e.getItemStack().getItem() instanceof com.hooman.wintersmp.honored.DivinityItem)
            e.setCanceled(true);
    }

    private static void heartbeat(net.minecraft.client.gui.GuiGraphics g,int w,int h,double t) {
        if(t<0 || t>OATH_REVEAL+8) return;
        double intensity=0;
        for(int beat:HEARTBEATS) {
            double dt=t-beat;
            if(dt>=0 && dt<9) intensity=Math.max(intensity,Math.pow(1-dt/9,2));
        }
        // Respect the player's damage effect setting. Keep the centre readable.
        double strength=Minecraft.getInstance().options.damageTiltStrength().get();
        if(strength<=0) return;
        if(intensity>0) {
            g.fill(0,0,w,h,((int)(18*intensity*strength)<<24)|0xc00918);
            for(int i=0;i<18;i++) {
                int x=w*i/72,y=h*i/72,x1=w*(i+1)/72,y1=h*(i+1)/72;
                int color=((int)(106*intensity*strength*Math.pow(1-i/18.,2))<<24)|0xaf0016;
                g.fill(x,y,x1,h-y,color);
                g.fill(w-x1,y,w-x,h-y,color);
                g.fill(x1,y,w-x1,y1,color);
                g.fill(x1,h-y1,w-x1,h-y,color);
            }
        }
        double age=t-OATH_REVEAL;
        if(age>=0 && age<2) {
            int alpha=(int)(84*strength*(1-age/2));
            g.fill(0,0,w,h,(alpha<<24)|0xffdd76);
        }
    }

    static void overlay(net.minecraft.client.gui.GuiGraphics g) {
        double t=localOath();
        if(t<0 && speaking==0) return;
        int width=g.guiWidth(),height=g.guiHeight();
        int border=Math.max(1,width/6);
        double glow=Math.clamp((t-73)/10,0,1)*Math.clamp((224-t)/25,0,1);
        if(glow>0) for(int y=0;y<height;y+=5) {
            double wave=.8+.12*Math.sin(y*.072+t*.09)+.08*Math.cos(y*.19-t*.05);
            for(int i=0;i<border;i+=5) {
                double density=1-i/(double)border;
                int color=((int)(165*glow*wave*density*density)<<24)|0xffa514;
                g.fill(i,y,i+5,y+5,color);
                g.fill(width-i-5,y,width-i,y+5,color);
            }
        }
        heartbeat(g,width,height,t);
        if(speaking>0) {
            String text=message();
            var font=Minecraft.getInstance().font;
            float scale=Math.min(1f,(width-12f)/font.width(text));
            g.pose().pushPose();
            g.pose().translate(width*.5f,height-72,0);
            g.pose().scale(scale,scale,1);
            g.drawString(font,text.substring(0,Math.min(text.length(),112-speaking)),-font.width(text)/2,0,0xffffcd61,true);
            g.pose().popPose();
        }
    }

    private static Vec3 orbit(Cast cast,double tick,float partial) {
        var player=scene.getEntity(cast.fx.caster());
        if(player==null || tick<=ORBIT_START || tick>=ORBIT_END) return cast.fx.end();
        Vec3 body=player.getPosition(partial).add(0,player.getBbHeight()*.72,0);
        Vec3 facing=cast.fx.end().subtract(cast.fx.start()).multiply(1,0,1).normalize();
        Vec3 side=facing.cross(UP);
        double progress=(tick-ORBIT_START)/(ORBIT_END-ORBIT_START);
        double angle=2*Math.PI*progress*(.64+.36*progress);
        double radius=2.15-.87*progress*progress;
        Vec3 point=body.add(facing.scale(Math.cos(angle)*radius))
                .add(side.scale(Math.sin(angle)*radius)).add(0,.28*Math.sin(angle),0);
        double join=Math.min(1,Math.min(progress,1-progress)*7);
        return cast.fx.end().lerp(point,join);
    }

    private static final double[][] CRACK_MAIN={{-.14,.28},{-.08,.16},{-.125,.075},{.035,.015},{0,-.075},{.13,-.23}};
    private static final double[][] CRACK_BRANCH={{.035,.015},{.095,.105},{.195,.13}};
    private static final double[][] CRACK_LOWER={{0,-.075},{-.11,-.115},{-.17,-.20}};

    private static void crack(VertexConsumer out, Vec3 pos, Vec3 right, Vec3 up, double[][] points,int tint) {
        for(int i=1;i<points.length;i++) {
            Vec3 start=pos.add(right.scale(points[i-1][0])).add(up.scale(points[i-1][1]));
            Vec3 end=pos.add(right.scale(points[i][0])).add(up.scale(points[i][1]));
            Vec3 width=right.scale(.010);
            for(var point:new Vec3[]{start.subtract(width),start.add(width),end.add(width),end.subtract(width)})
                out.addVertex((float)point.x,(float)point.y,(float)point.z).setColor(tint);
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if(active.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if(scene!=mc.level) return;
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye=e.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        for(var c:active) if(c.fx.kind()==OATH) {
            double age=clock-c.born+partial;
            boolean old=age<SHATTER;
            double scale=old ? Math.clamp((age-78)/19,0,1)
                    : Math.clamp((age-FORM+1)/6,0,1)*Math.clamp((OATH_REVEAL-age)/4,0,1);
            if(scale<=0) continue;
            Vec3 pos=(old?c.fx.end():orbit(c,age,partial)).subtract(eye).add(0,.06*Math.sin(age*.12),0);
            var pose=new com.mojang.blaze3d.vertex.PoseStack();
            pose.translate(pos.x,pos.y,pos.z);
            double yaw=Math.atan2(-pos.x,-pos.z);
            double turn=old ? (age-97)*.082*Math.clamp((FIRST_CRACK-age)/13,0,1) : (age-SHATTER)*.21;
            pose.mulPose(com.mojang.math.Axis.YP.rotation((float)(yaw+turn)));
            if(!old) pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
            float size=(float)(scale*(old?.78:1.18));
            pose.scale(size,size,size);
            var gem=old?net.minecraft.world.item.Item.byId(c.fx.item()):com.hooman.wintersmp.WinterRegistries.DIVINITAS.get();
            mc.getItemRenderer().renderStatic(gem.getDefaultInstance(),
                    net.minecraft.world.item.ItemDisplayContext.NONE,15728880,0xA0000,pose,buffers,scene,0);
            buffers.endBatch();
        }
        var out=buffers.getBuffer(RenderType.debugQuads());
        for(var c:active) {
            double age=clock-c.born+partial;
            var start=c.fx.start().subtract(eye);
            var end=c.fx.end().subtract(eye);
            int alpha=(int)(255*Math.clamp((c.duration-age)/Math.min(5,c.duration*.25),0,1));
            if(alpha<=0) continue;
            switch(c.fx.kind()) {
                case OATH -> {
                    Vec3 left=new Vec3(e.getCamera().getLeftVector());
                    Vec3 up=new Vec3(e.getCamera().getUpVector());
                    oath(out,start,end,age,alpha,left,up);
                    if(age>=FIRST_CRACK && age<SHATTER) {
                        Vec3 face=end.scale(1-.095/Math.max(.095,end.length())).add(0,.06*Math.sin(age*.12),0);
                        int tint=age-FIRST_CRACK<3 || age>=SECOND_CRACK && age-SECOND_CRACK<3 ? 0xffffebc1 : 0xff5a2414;
                        crack(out,face,left,up,CRACK_MAIN,tint);
                        if(age>=SECOND_CRACK) {
                            crack(out,face,left,up,CRACK_BRANCH,tint);
                            crack(out,face,left,up,CRACK_LOWER,tint);
                        }
                    }
                }
                case WARD -> ward(out,start,end,age,alpha);
                case CHAIN -> {
                    var caster=scene.getEntity(c.fx.caster());
                    var hand=caster==null?start:caster.getPosition(partial).subtract(eye).add(0,caster.getEyeHeight()-.37,0)
                            .add(Vec3.directionFromRotation(0,caster.getYRot()+90).scale(
                                    caster instanceof net.minecraft.world.entity.player.Player p &&
                                    p.getOffhandItem().getItem() instanceof com.hooman.wintersmp.honored.DivinityItem ? -.29:.29));
                    if(c.target!=null) end=c.target.getPosition(partial).subtract(eye).add(0,c.target.getBbHeight()*.57,0);
                    chain(out,hand,end,age,alpha,new Vec3(e.getCamera().getLeftVector()),new Vec3(e.getCamera().getUpVector()));
                }
                case SLAM -> ring(out,start,age,alpha);
                case BIND -> {
                    var center=c.target.getPosition(partial).subtract(eye).add(0,c.target.getBbHeight()*.51,0);
                    for(int k=0;k<3;k++) {
                        double a=age*.14+k*2*Math.PI/3;
                        spear(out,center.add(.41*Math.cos(a),0,.41*Math.sin(a)),new Vec3(-Math.sin(a),0,Math.cos(a)),.048,alpha);
                    }
                }
            }
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void oath(VertexConsumer out,Vec3 origin,Vec3 center,double t,int alpha,Vec3 left,Vec3 up) {
        // The light converges as cracks spread through the surrendered gem.
        if(t>=135 && t<163) {
            double f=Math.sin(Math.PI*(t-135)/28);
            for(int i=0;i<48;i++) {
                double angle=i*2.39996;
                Vec3 radial=left.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3 across=left.scale(-Math.sin(angle)).add(up.scale(Math.cos(angle)));
                double distance=.32+3.1*(1-((t-135+i*7)%13)/13.);
                var p=center.add(radial.scale(distance));
                double width=.006+.009*f;
                Vec3 tail=p.add(radial.scale(.75*f));
                for(var v:new Vec3[]{p.add(across.scale(width)),p.subtract(across.scale(width)),tail,tail})
                    out.addVertex((float)v.x,(float)v.y,(float)v.z).setColor(((int)(215*f)<<24)|WHITE);
            }
        }
        if(t>=OATH_REVEAL) {
            if(t>=DOME_START) GoldenSky.draw(out,origin,center,t-DOME_START);
            return;
        }
        double radius=Math.min(1,t/15)*Math.clamp((162-t)/30,0,1);
        if(t<78) {
            double w=.075*Math.sin(Math.PI*t/78);
            for(int sign=-1;sign<=1;sign+=2) for(int i=0;i<180;i++) {
                var pos=center.add(0,i*.065-1.55,0).add(left.scale(sign*w*2*Math.sin(i*.085-t*.16)));
                square(out,pos,left,up,w*1.6,GOLD,164);
                square(out,pos,left,up,w,WHITE,alpha);
            }
        }
        for(int k=0;k<7 && t<162;k++) for(int j=0;j<22;j++) {
            double u=t-j*.34, a=k*2*Math.PI/7+u*.055+Math.pow(Math.max(0,u-90),2)*.002;
            double r=radius*(.91+.14*Math.sin(k*4.3));
            Vec3 pos=center.add(Math.cos(a)*r,Math.sin(a*2+k)*.52*r-.95*Math.max(0,1-t/67),Math.sin(a)*r);
            square(out,pos,left,up,.045-j*.0018,k%2==0?PALE:GOLD,alpha*(22-j)/22);
            if(j==0) for(int i=-3;i<=3;i++) {
                square(out,pos.add(left.scale(i*.021)),left,up,.023,WHITE,alpha);
                square(out,pos.add(up.scale(i*.025)),left,up,.027,WHITE,alpha);
            }
        }
        if(t>154 && t<219) for(int i=0;i<120;i++) {
            double phase=i*2.39996;
            double r=.95*Math.sin(Math.PI*(t-154)/65)*(.45+.55*Math.abs(Math.cos(phase*7)));
            var p=center.add(left.scale(r*Math.sin(phase+t*.12))).add(up.scale(r*Math.cos(phase+t*.12)));
            square(out,p,left,up,.028,i%3==0?WHITE:GOLD,alpha);
        }
    }

    // One quarter of the open sun reticle, reflected around the two clear axes.
    private static final String[] QUADRANT={
            "......p", ".w..gpw", "..wag.w", "..aw.pg", ".ggww..", ".p.w.w.", "pwwgp.."
    };
    private static void ward(VertexConsumer out,Vec3 origin,Vec3 center,double age,int alpha) {
        Vec3 forward=center.subtract(origin).normalize();
        Vec3 across=right(forward),up=forward.cross(across).normalize();
        double progress=Math.clamp(age/5,0,1);
        Vec3 point=origin.lerp(center,1-.8*Math.pow(1-progress,2));
        double size=.109;
        for(int y=0;y<7;y++) for(int x=0;x<7;x++) {
            int colour=switch(QUADRANT[y].charAt(x)) {
                case 'w' -> WHITE;
                case 'p' -> PALE;
                case 'g' -> GOLD;
                case 'a' -> AMBER;
                default -> 0;
            };
            if(colour==0) continue;
            for(int sx=-1;sx<=1;sx+=2) for(int sy=-1;sy<=1;sy+=2) {
                Vec3 pixel=point.add(across.scale(sx*(7-x)*size)).add(up.scale(sy*(7-y)*size));
                square(out,pixel,across,up,size,colour,alpha);
            }
        }
        if(age<5) square(out,point,across,up,1.12,WHITE,(int)(86*(1-progress)));
    }

    private static void ring(VertexConsumer out,Vec3 start,double age,int alpha) {
        Vec3 at=start.add(0,.042,0);
        double step=(.58+.42*Math.min(1,age/3))*4/12.5;
        for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++) {
            double r=Math.hypot(x,z);
            if(r>12.45 || r<8) continue;
            int colour;
            if(r>11.4) colour=WHITE;
            else if(r>10.4) colour=PALE;
            else if(r>9.45 || Math.abs(Math.cos(4*Math.atan2(z,x)))<.35) colour=GOLD;
            else continue;
            square(out,at.add(x*step,0,z*step),EAST,SOUTH,step,colour,alpha);
        }
    }

    private static void chain(VertexConsumer out,Vec3 start,Vec3 end,double age,int alpha,Vec3 left,Vec3 up) {
        Vec3 direction=end.subtract(start).normalize();
        double length=Math.min(60,end.distanceTo(start));
        double extension=Math.min(1,(age+.65)/3);
        double reel=Math.clamp((age-9)/6,0,1);
        double reach=length*extension*(1-reel*reel);
        if(reach<.4) return;
        for(double d=.40;d<reach;d+=.048) {
            Vec3 point=start.add(direction.scale(d));
            double width=.019+.011*Math.min(1,d/4);
            boolean link=Math.floorMod((int)(d*21-age*2),11)<2;
            if(link) square(out,point,left,up,width*1.85,GOLD,alpha);
            square(out,point,left,up,width,link?PALE:WHITE,alpha);
        }
        spear(out,start.add(direction.scale(reach)),direction,.082,alpha);
    }

    private static Vec3 right(Vec3 forward) {
        return Math.abs(forward.y)>.999 ? EAST : UP.cross(forward).normalize();
    }

    /** Two crossing gold fletchings make the arrow legible along and across the shot. */
    private static void spear(VertexConsumer out,Vec3 at,Vec3 forward,double size,int alpha) {
        Vec3 side=right(forward);
        for(int plane=0;plane<2;plane++) {
            if(plane==1) side=forward.cross(side).normalize();
            for(int i=0;i<9;i++) for(int j=-5;j<=5;j++) {
                int distance=Math.abs(j);
                if(i<distance || (distance>0 && (i>distance+2 || i>6))) continue;
                int colour=i==distance?WHITE:i==distance+1?GOLD:i%2==0?PALE:AMBER;
                Vec3 pos=at.add(forward.scale((4-i)*size)).add(side.scale(j*size));
                square(out,pos,forward,side,size,colour,alpha);
            }
        }
    }

    private static void square(VertexConsumer out,Vec3 center,Vec3 a,Vec3 b,double size,int colour,int alpha) {
        double r=size*.5;
        int argb=alpha<<24 | colour;
        for(int i=0;i<4;i++) {
            double u=i<2?-r:r,v=i==0 || i==3?-r:r;
            out.addVertex((float)(center.x+a.x*u+b.x*v),(float)(center.y+a.y*u+b.y*v),
                    (float)(center.z+a.z*u+b.z*v)).setColor(argb);
        }
    }
}
