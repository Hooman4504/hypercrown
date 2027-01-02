package com.hooman.wintersmp.client;

import com.hooman.hypercrown.gem.GemQuality;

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

/** Casts stay in world space, with camera-facing highlights and pixel art. */
@EventBusSubscriber(modid=WinterSmp.MODID, value=Dist.CLIENT)
public final class DivineEffects {
    private DivineEffects() {}
    private static final Vec3 UP=new Vec3(0,1,0), EAST=new Vec3(1,0,0), SOUTH=new Vec3(0,0,1);
    private static final int WHITE=0xfff8dc, PALE=0xffdf75, GOLD=0xe6a700, AMBER=0xab6b08;
    private record Cast(DivineFx fx, long born, int duration, Entity target, Vec3 contact) {}
    private static final List<Cast> active=new ArrayList<>();
    private static ClientLevel scene;
    private static final java.util.ArrayDeque<Integer> announcements=new java.util.ArrayDeque<>();
    private static int speaking;
    private static long clock;
    private static String message() {
        return net.minecraft.network.chat.Component.translatable("divine.wintersmp.oath_global").getString();
    }

    private static net.minecraft.client.multiplayer.ClientPacketListener returnConnection;
    private static int returnDelay;

    public static void receive(DivineFx fx) {
        if(fx.kind()==AUCTION_WISP || fx.kind()==STARTER_FLIGHT) {
            AuctionWisp.receive(fx);
            return;
        }
        if(fx.kind()==MOCK) {
            CrimsonVision.begin();
            return;
        }
        if(fx.kind()==RETURN) {
            returnConnection=Minecraft.getInstance().getConnection();
            returnDelay=3;
            return;
        }
        var level=Minecraft.getInstance().level;
        if(level==null) return;
        if(scene!=level) active.clear();
        scene=level;
        Entity target=null;
        if((fx.kind()==CHAIN || fx.kind()==THREAD) && fx.item()>0) target=level.getEntity(fx.item());
        if(fx.kind()==SEAL || fx.kind()==SKY || fx.kind()==UNBIND) {
            target=level.getEntity(fx.item());
            if(target==null) return;
            active.removeIf(old->(old.fx.kind()==SEAL || old.fx.kind()==SKY) && old.fx.item()==fx.item());
            if(fx.kind()==UNBIND) {
                burst(target.position().add(0,target.getBbHeight()*.5,0),.75,false);
                return;
            }
        }
        if(fx.kind()==BIND) {
            target=level.getEntity((int)fx.end().x);
            if(target==null) return;
        }
        if(fx.kind()==OATH_LINE) {
            announcements.addLast(303);
            return;
        }
        if(fx.kind()==WARD)
            active.removeIf(c -> c.fx.caster()==fx.caster() && c.fx.kind()==WARD);
        int duration=switch(fx.kind()) {
            case SAW -> 5;
            case SPORE -> 160;
            case RUSH -> 9;
            case SPLASH -> 16;
            case VEIN -> 4;
            case OATH -> 492;
            case SEAL -> PIN_TICKS;
            case SKY -> HANG_TICKS;
            case CHAIN -> 15;
            case THREAD -> GATE_TRAVEL+10;
            case WARD -> WARD_TICKS;
            case COUNTER -> 4;
            case SLAM -> SLAM_RING_TICKS+12;
            case BIND -> 100;
            default -> 0;
        };
        String sample=switch(fx.kind()) {
            case OATH -> "oath";
            case WARD,COUNTER -> "ward";
            case CHAIN, THREAD -> "chain";
            case SLAM -> "impact";
            default -> null;
        };
        if(sample!=null) {
            var at=fx.start();
            var sound=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(WinterSmp.id("divine."+sample));
            scene.playLocalSound(at.x,at.y,at.z,sound,net.minecraft.sounds.SoundSource.PLAYERS,1f,1f,false);
        }
        if(duration>0) active.add(new Cast(fx,clock,duration,target,target==null?fx.end():target.position()));
        switch(fx.kind()) {
            case COUNTER -> burst(fx.start(),.55,false);
            case WARD -> {}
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
    private static final int FIRST_CRACK=122, SECOND_CRACK=140, SHATTER=156;
    private static final int FORM=171, ORBIT_START=0, ORBIT_END=SHATTER, IMPACT=215, DOME_START=245;
    private static final int[] HEARTBEATS={SHATTER,SHATTER+18,SHATTER+31,SHATTER+41,SHATTER+51};
    private static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(1f,.72f,.21f),.95f);

    private static void oathImpact(Cast cast,int tick) {
        Vec3 forward=cast.fx.end().subtract(cast.fx.start()).multiply(1,0,1).normalize();
        Vec3 side=forward.cross(UP);
        if(tick==FIRST_CRACK || tick==SECOND_CRACK || tick==SHATTER) {
            var original=new ItemParticleOption(ParticleTypes.ITEM,
                    net.minecraft.world.item.Item.byId(cast.fx.item() >>> 2).getDefaultInstance());
            int fragments=tick==SHATTER?32:5;
            for(int i=0;i<fragments;i++) {
                double angle=i*2.39996;
                Vec3 direction=side.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                particle(original,cast.fx.end(),direction.scale(tick==SHATTER?.22:.08),8+i%4);
            }
        }
        if(tick>=FORM && tick<IMPACT && tick%2==0) {
            double rise=(tick-FORM)/(double)(IMPACT-FORM);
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
        if(tick!=67 && tick!=SHATTER && tick!=IMPACT) return;
        Vec3 center=cast.fx.end();
        boolean reveal=tick==IMPACT;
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
        var client=Minecraft.getInstance();
        if(returnDelay>0) {
            if(returnConnection==null || client.getConnection()!=returnConnection) {
                returnDelay=0;
                returnConnection=null;
            } else if(client.level!=null && client.player!=null && client.player.isAlive() && --returnDelay==0) {
                returnConnection=null;
                var sound=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(WinterSmp.id("divine.return"));
                client.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,1f,1f));
            }
        }
        CrimsonVision.advance(client);
        AuctionWisp.advance(client);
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
        for(var c:active) if(c.fx.kind()==THREAD) {
            int t=(int)(clock-c.born);
            if(t>0 && t<GATE_TRAVEL && t%5==1) {
                Vec3 pos=c.fx.start().add(0,-.42,0).lerp(c.fx.end(),(double)t/GATE_TRAVEL);
                scene.playLocalSound(pos.x,pos.y,pos.z,net.minecraft.sounds.SoundEvents.CHAIN_PLACE,
                        net.minecraft.sounds.SoundSource.PLAYERS,.38f,1f+t*.015f,false);
            }
        }
        for(var c:active) if(c.fx.kind()==OATH) {
            int t=(int)(clock-c.born);
            Vec3 center=c.fx.end();
            oathImpact(c,t);
            int sky=t-DOME_START;
            if(sky>=0 && sky<GoldenSky.DURATION) {
                double fade=Math.clamp((GoldenSky.DURATION-sky)/24.,0,1);
                DivinePowers.body(center.add(0,.35,0),t,fade,.76);
            }
            // Impact peaks in the supplied 24.6-second recording, measured in 50ms frames.
            if(t==440) burst(center,1.2,false);
            if(t<150 && t%4==0) particle(ParticleTypes.END_ROD,center.add(Math.cos(t*2.4)*1.1,-1.2,Math.sin(t*2.4)*1.1),
                    UP.scale(.075),26);
        }
        active.removeIf(c -> clock-c.born>=c.duration || c.target!=null && !c.target.isAlive());
    }

    @SubscribeEvent public static void rushInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e) {
        for(var cast:active) if(cast.fx.kind()==RUSH && cast.fx.caster()==e.getEntity().getId() && clock-cast.born<=2) {
            var input=e.getInput();
            input.forwardImpulse=input.leftImpulse=0;
            input.up=input.down=input.left=input.right=input.jumping=false;
            return;
        }
    }

    private static void clear() { active.clear(); scene=null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { clear(); AuctionWisp.logout(); announcements.clear(); speaking=0; }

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
        double age=t-IMPACT;
        if(age>=0 && age<2) {
            int alpha=(int)(161*strength*(1-age/2));
            g.fill(0,0,w,h,(alpha<<24)|0xffbb38);
            for(int y=0;y<h;y+=3) g.fill(0,y,w,y+1,((alpha/2)<<24)|0x4c2105);
        }
    }

    static void overlay(net.minecraft.client.gui.GuiGraphics g) {
        double t=localOath();
        if(t<0 && speaking==0) return;
        int width=g.guiWidth(),height=g.guiHeight();
        int border=Math.max(1,width/6);
        double glow=Math.clamp((t-73)/10,0,1)*Math.clamp((224-t)/25,0,1);
        if(glow>0) {
            for(int y=0;y<height;y+=5) {
                for(int i=0;i<border;i+=5) {
                    double fog=.67+.16*Math.sin(y*.052+t*.089+i*.068)
                            +.12*Math.sin(i*.14-y*.097+t*.12)+.05*Math.cos(i*.24+y*.13-t*.15);
                    double depth=Math.max(0,1-i/(double)border+.09*Math.sin(y*.07+i*.03+t*.11));
                    int color=((int)(192*glow*fog*depth*depth)<<24)|0xffac27;
                    g.fill(i,y,i+5,y+5,color);
                    g.fill(width-i-5,y,width-i,y+5,color);
                }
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
        Vec3 focus=cast.fx.end();
        Vec3 facing=focus.subtract(cast.fx.start()).multiply(1,0,1).normalize();
        Vec3 side=facing.cross(UP);
        if(tick<67) {
            double rise=Math.clamp(tick/55,0,1);
            double radius=.34+.31*rise;
            return focus.add(0,-1.32+rise*1.85,0)
                    .add(side.scale(radius*Math.cos(tick*.16))).add(facing.scale(radius*Math.sin(tick*.16)));
        }
        Vec3 body=player==null?cast.fx.start():player.getPosition(partial).add(0,player.getBbHeight()*.82,0);
        double progress=Math.clamp((tick-67)/(SHATTER-67),0,1);
        double angle=2*Math.PI*(1.6*progress+1.4*progress*progress);
        double radius=1.65+.42*Math.cos(angle*.66);
        Vec3 point=body.add(facing.scale(Math.cos(angle)*radius))
                .add(side.scale(Math.sin(angle)*radius)).add(0,.33*Math.sin(angle*1.5),0);
        return focus.add(0,.53,0).lerp(point,Math.min(1,progress*7));
    }

    private static void gem(Cast cast, double age, Vec3 pos, boolean old, double size,
            net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers) {
        if(size<=0) return;
        var pose=new com.mojang.blaze3d.vertex.PoseStack();
        pose.translate(pos.x,pos.y,pos.z);
        double yaw=Math.atan2(-pos.x,-pos.z);
        double turn=old?.16*Math.sin(age*.12):age<SHATTER?age*.156:.29*Math.sin((age-FORM)*.15);
        pose.mulPose(com.mojang.math.Axis.YP.rotation((float)(yaw+turn)));
        if(!old) pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
        pose.scale((float)size,(float)size,(float)size);
        var stack=old?net.minecraft.world.item.Item.byId(cast.fx.item() >>> 2).getDefaultInstance():
                com.hooman.wintersmp.WinterRegistries.DIVINITAS.get().getDefaultInstance();
        if (old) {
            // Only mutate a disposable display stack. The low two bits carry the original tier.
            int hits = age >= SECOND_CRACK ? 2 : age >= FIRST_CRACK ? 1 : 0;
            int tier = (cast.fx.item() & 3) - hits;
            GemQuality.set(stack, GemQuality.byTier(tier));
            if (tier < 0) net.minecraft.world.item.component.CustomData.update(
                    net.minecraft.core.component.DataComponents.CUSTOM_DATA,stack,tag -> tag.putBoolean("divineFracture",true));
        }
        Minecraft.getInstance().getItemRenderer().renderStatic(stack,
                net.minecraft.world.item.ItemDisplayContext.NONE,15728880,0xA0000,pose,buffers,scene,0);
        buffers.endBatch();
    }

    public static boolean goldenSkyActive() {
        if(scene==null || scene!=Minecraft.getInstance().level) return false;
        for(var cast:active) {
            if(cast.fx.kind()!=OATH) continue;
            long elapsed=clock-cast.born-DOME_START;
            if(elapsed>=0 && elapsed<GoldenSky.DURATION) return true;
        }
        return false;
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        CrimsonVision.render(e);
        AuctionWisp.render(e);
        if(active.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if(scene!=mc.level) return;
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye=e.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        for(var c:active) if(c.fx.kind()==OATH) {
            double age=clock-c.born+partial;
            Vec3 focus=c.fx.end().subtract(eye);
            if(age<SHATTER) {
                double scale=.68+.22*Math.min(1,age/67);
                gem(c,age,orbit(c,age,partial).subtract(eye),false,scale*Math.min(1,(age+1)/8),buffers);
                double shake=Math.max(0,1-Math.min(Math.abs(age-FIRST_CRACK),Math.abs(age-SECOND_CRACK))/4);
                if(!VowScene.projecting(c.fx.caster())) gem(c,age,focus.add(.056*shake*Math.sin(age*4),.045*Math.sin(age*.12),0),true,
                        1.05*Math.clamp((age-72)/14,0,1),buffers);
            } else if(age>=FORM && age<OATH_REVEAL) {
                double scale=Math.min(1,(age-FORM+1)/6)*Math.min(1,(OATH_REVEAL-age)/12);
                gem(c,age,focus,false,scale*(1.26+.07*Math.sin(age*.37)),buffers);
            }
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
                }
                case SAW,SPORE,RUSH,SPLASH,VEIN -> CrimsonEffects.draw(out,c.fx,start,end,age,alpha,
                        new Vec3(e.getCamera().getLeftVector()),new Vec3(e.getCamera().getUpVector()));
                case WARD -> ward(out,start,end,age,alpha);
                case COUNTER -> {
                    Vec3 left=new Vec3(e.getCamera().getLeftVector()), up=new Vec3(e.getCamera().getUpVector());
                    glow(out,start,left,up,1.25,alpha/255.);
                }
                case CHAIN, THREAD, SEAL, SKY -> {
                    Vec3 left=new Vec3(e.getCamera().getLeftVector());
                    Vec3 up=new Vec3(e.getCamera().getUpVector());
                    Vec3 feet=c.target==null?null:c.target.getPosition(partial).subtract(eye);
                    if(c.fx.kind()==THREAD) {
                        Vec3 hit=feet==null?null:feet.add(0,c.target.getBbHeight()*.57,0);
                        Vec3 normal=end.subtract(start).normalize();
                        double elapsed=age;
                        for(var ward:active) if(ward.fx.kind()==WARD && ward.fx.caster()==c.fx.caster()) {
                            elapsed=clock-ward.born+partial;
                            break;
                        }
                        Vec3 rim=end.add(normal.scale(drift(elapsed)));
                        Vec3 chest=start.add(0,-.42,0);
                        thread(out,chest,rim,hit,age,alpha,left,up);
                        continue;
                    }
                    if(c.fx.kind()==SEAL || c.fx.kind()==SKY) {
                        binding(out,start,feet,c.contact.subtract(eye),end,c.target.getBbHeight(),
                                c.target.getBbWidth(),age,alpha,c.fx.kind()==SEAL,left,up);
                        continue;
                    }
                    var caster=scene.getEntity(c.fx.caster());
                    boolean off=caster instanceof net.minecraft.world.entity.player.Player p &&
                            p.getOffhandItem().getItem() instanceof com.hooman.wintersmp.honored.DivinityItem;
                    boolean leftArm=caster instanceof net.minecraft.world.entity.LivingEntity living &&
                            living.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
                    int side=off!=leftArm?1:-1;
                    Vec3 hand=start;
                    if(caster!=null && caster==e.getCamera().getEntity() && !e.getCamera().isDetached()) {
                        hand=new Vec3(e.getCamera().getLookVector()).scale(.52)
                                .add(left.scale(side*.505)).add(up.scale(-.245));
                    } else if(caster!=null) {
                        hand=caster.getPosition(partial).subtract(eye).add(0,caster.getEyeHeight()-.37,0)
                                .add(Vec3.directionFromRotation(0,caster.getYRot()-90).scale(side*.29));
                    }
                    if(feet!=null) end=feet.add(0,c.target.getBbHeight()*.57,0);
                    boolean paired=c.target!=null && active.stream().anyMatch(w->w.fx.caster()==c.fx.caster()
                            && w.target==c.target && (w.fx.kind()==SEAL || w.fx.kind()==SKY));
                    if(!paired) chain(out,hand,end,age,alpha,left,up);
                    if(c.fx.item()==-1 && age>1 && age<9) {
                        double spark=Math.sin((age-1)*Math.PI/8);
                        glint(out,end,left,up,.34*spark);
                        for(int i=0;i<8;i++) {
                            Vec3 ray=left.scale(Math.cos(i*Math.PI/4)).add(up.scale(Math.sin(i*Math.PI/4)));
                            square(out,end.add(ray.scale(age*.1)),left,up,.125*spark,GOLD,alpha);
                        }
                    }
                }
                case SLAM -> ring(out,start,eye,age,new Vec3(e.getCamera().getLeftVector()),new Vec3(e.getCamera().getUpVector()));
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
        if(t>=SHATTER && t<FORM+5) {
            double f=(t-SHATTER)/20;
            for(int i=0;i<8;i++) {
                double angle=i*Math.PI/4+.15*f;
                Vec3 radial=left.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                for(int j=1;j<22;j++) {
                    double r=j*(i%2==0?.062:.034)*Math.min(1,f*4);
                    square(out,center.add(radial.scale(r)),left,up,.032,j%3==0?WHITE:PALE,(int)(255*(1-f)));
                }
            }
            for(int i=0;i<26;i++) {
                double r=f*(1.2+.7*Math.sin(i*19));
                Vec3 point=center.add(left.scale(r*Math.cos(i*2.4))).add(up.scale(r*Math.sin(i*2.4)));
                glint(out,point,left,up,(.05+.06*Math.abs(Math.sin(i)))*(1-f));
            }
        }
        if(t>=FORM && t<IMPACT) {
            double spread=Math.min(1,(t-FORM)/7)*Math.min(1,(IMPACT-t)/5);
            for(int i=0;i<80;i++) {
                double angle=i*2.4+t*.041;
                double r=spread*(.5+.62*Math.abs(Math.sin(i*31+t*.065)));
                Vec3 point=center.add(left.scale(Math.cos(angle)*r)).add(up.scale(Math.sin(angle)*r))
                        .add(center.normalize().scale(.48*Math.sin(i*23)));
                if(i%8==0) glint(out,point,left,up,.067*spread);
                else square(out,point,left,up,spread*(.034+.064*Math.abs(Math.sin(i))),i%2==0?PALE:GOLD,120);
            }
            if(t>=189) outline(out,center,left,up,spread);
        }
        if((t>=154 && t<159) || (t>=IMPACT-2 && t<IMPACT+4)) {
            double f=t<IMPACT-2?(t-154)/5:(t-IMPACT+2)/6;
            for(int i=0;i<39;i++) {
                double angle=i*2.39996;
                Vec3 dir=left.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3 width=up.scale(Math.cos(angle)).subtract(left.scale(Math.sin(angle))).scale(.025);
                Vec3 tip=center.add(dir.scale(.34+(1-f)*(.8+Math.abs(Math.sin(i)))));
                Vec3 far=center.add(dir.scale(4.5));
                for(Vec3 v:new Vec3[]{tip,far.add(width),far.subtract(width),tip})
                    pointVertex(out,v,0xeafff3c3);
            }
        }
        if(t>=IMPACT+4) {
            if(t>=DOME_START) GoldenSky.draw(out,origin,center,t-DOME_START);
            return;
        }

        if(t<78) {
            double w=.039*Math.sin(Math.PI*t/78);
            for(int sign=-1;sign<=1;sign+=2) for(int i=0;i<180;i++) {
                var pos=center.add(0,i*.065-1.55,0).add(left.scale(sign*w*2*Math.sin(i*.085-t*.16)));
                square(out,pos,left,up,w*1.6,GOLD,164);
                square(out,pos,left,up,w,WHITE,alpha);
            }
        }
    }

    private static void pointVertex(VertexConsumer out,Vec3 pos,int color) {
        out.addVertex((float)pos.x,(float)pos.y,(float)pos.z).setColor(color);
    }

    private static void glint(VertexConsumer out,Vec3 pos,Vec3 left,Vec3 up,double size) {
        for(int i=-3;i<=3;i++) {
            double width=size*(.8-.17*Math.abs(i));
            square(out,pos.add(left.scale(size*i*.32)),left,up,width,WHITE,255);
            square(out,pos.add(up.scale(size*i*.39)),left,up,width,WHITE,255);
        }
    }

    private static void outline(VertexConsumer out,Vec3 center,Vec3 left,Vec3 up,double scale) {
        for(int side=-1;side<=1;side+=2) {
            Vec3 top=center.add(up.scale(.86*scale));
            Vec3 corner=center.add(left.scale(.48*side*scale)).add(up.scale(.46*scale));
            Vec3 foot=corner.add(up.scale(-.92*scale));
            Vec3 bottom=center.add(up.scale(-.86*scale));
            Vec3[] path={top,corner,foot,bottom};
            for(int k=0;k<3;k++) {
                int count=k==1?19:13;
                for(int i=0;i<count;i++) square(out,path[k].lerp(path[k+1],i/(double)count),
                        left,up,.034,PALE,244);
            }
        }
    }

    // Stacked stepped disks give the short flashes a soft, round edge.
    private static void glow(VertexConsumer out, Vec3 center, Vec3 across, Vec3 up, double size, double light) {
        if(light<=0) return;
        for(int layer=0;layer<5;layer++) {
            double cell=size*(.23+layer*.19)/13;
            for(int row=-6;row<=6;row++) {
                double halfWidth=(.5+Math.floor(Math.sqrt(42.25-row*row)))*cell;
                bar(out,center.add(up.scale(row*cell)),across,up,halfWidth,cell*.501,WHITE,(int)(light*49));
            }
        }
    }


    // One quarter of a broken gold rim, reflected around two clear axes.
    private static final String[] QUADRANT={
            "......p", ".p..ggp", "..pag.w", "..aw...", ".gg....", ".p.....", "pww...."
    };
    private static int metal(char pixel) {
        return switch(pixel) {
                case 'w' -> WHITE;
                case 'p' -> PALE;
                case 'g' -> GOLD;
                case 'a' -> AMBER;
                default -> 0;
        };
    }

    private static void rim(VertexConsumer out,Vec3 center,Vec3 across,Vec3 up,double radius,int alpha) {
        double size=radius/7.6;
        for(int y=0;y<7;y++) for(int x=0;x<7;x++) {
            int colour=metal(QUADRANT[y].charAt(x));
            if(colour==0) continue;
            for(int sx=-1;sx<=1;sx+=2) for(int sy=-1;sy<=1;sy+=2) {
                Vec3 pixel=center.add(across.scale(sx*(7-x)*size)).add(up.scale(sy*(7-y)*size));
                square(out,pixel,across,up,size,colour,alpha);
            }
        }
    }

    // Start on one outline, then split radially without moving the common center.
    private static final double OPENING_RADIUS=WARD_RADIUS;

    private static double drift(double age) {
        double t=Math.clamp((age-3)/21,0,1);
        return .36*t*(2-t);
    }

    private static double outerRadius(double age) {
        double t=Math.clamp((age-3)/17,0,1);
        return OPENING_RADIUS+(.18*WARD_RADIUS)*t*(2-t);
    }

    private static void ward(VertexConsumer out,Vec3 origin,Vec3 center,double age,int alpha) {
        Vec3 forward=center.subtract(origin).normalize();
        Vec3 across=right(forward),up=forward.cross(across).normalize();
        double closing=Math.clamp((age-WARD_TICKS+9)/9,0,1);
        center=center.add(forward.scale(drift(age)));
        // Limit apparent size near the camera while preserving the full world-space crest at range.
        double viewScale=Math.min(1,center.length()*.285);
        double radius=outerRadius(age)*viewScale;
        rim(out,center,across,up,radius,alpha);


        // A single full-size crest opens, then its second outline travels ahead.
        double progress=Math.clamp((age-3)/16,0,1);
        double spread=progress*progress*(3-2*progress);
        double inner=radius*(1-.18*spread);
        center=center.add(forward.scale(2.0*spread));
        if(spread>0) rim(out,center,across,up,inner,(int)(alpha*.87*Math.min(1,spread*3)));
        double flash=Math.max(0,1-age/3)+.7*Math.sin(Math.PI*closing);
        glow(out,center,across,up,2.45*viewScale,flash);
        for(int i=0;i<27;i++) {
            double u=(age+i*.57)%15/15;
            double angle=i*2.39996;
            double r=radius*(.33+.83*u);
            Vec3 star=center.add(across.scale(Math.cos(angle)*r)).add(up.scale(Math.sin(angle)*r));
            glint(out,star,across,up,viewScale*(.042+.046*(i%3))*Math.sin(Math.PI*u)*alpha/255.);
        }
    }

    private static void thread(VertexConsumer out,Vec3 chest,Vec3 gate,Vec3 hit,double age,int alpha,Vec3 left,Vec3 up) {
        double reach=Math.clamp(age/GATE_TRAVEL,0,1);
        Vec3 tip=chest.lerp(gate,reach);
        double fade=alpha/255.;
        Vec3 direction=gate.subtract(chest).normalize();
        for(double distance=.06;distance<chest.distanceTo(tip);distance+=.115) {
            Vec3 link=chest.add(direction.scale(distance));
            if(link.lengthSqr()<.16) continue;
            square(out,link,left,up,.036,PALE,alpha);
        }
        sparks(out,chest,tip,left,up,age,fade);
        if(tip.lengthSqr()>.20) {
            spear(out,tip,direction,Math.min(.042,tip.length()*.026),alpha);
            glint(out,tip,left,up,.057*fade);
        }
        if(age<GATE_TRAVEL) return;
        double t=age-GATE_TRAVEL;
        glow(out,gate,left,up,1.2,Math.max(0,1-t/5));
        if(hit==null) return;
        Vec3 front=gate.lerp(hit,Math.min(1,t/1.5));
        sparks(out,gate,front,left,up,t,fade);
        glint(out,front,left,up,.13*fade);
    }

    private static void sparks(VertexConsumer out,Vec3 hand,Vec3 end,Vec3 left,Vec3 up,double age,double fade) {
        // Space stars in projected distance so they stay distinct near the far end.
        double near=Math.max(.4,hand.length()), far=Math.max(.4,end.length());
        double span=hand.normalize().distanceTo(end.normalize());
        int n=Math.clamp((int)Math.round(span*14),2,24);
        for(int i=0;i<n;i++) {
            double u=(i+age*.36)%n/n;
            if(u>Math.min(1,(age+1)/3)) continue;
            double t=u*near/(far*(1-u)+u*near);
            double r=(i%3==0?.095:.016)*Math.sin(t*Math.PI);
            Vec3 at=hand.lerp(end,t).add(left.scale(r*Math.cos(i*2.4))).add(up.scale(r*Math.sin(i*2.4)));
            double size=Math.min(.15,at.length()*.029)*(i%5==0?1.45:.86)*fade;
            if(i%3==1) {
                for(int k=-2;k<=2;k++) for(int sign:new int[]{-1,1})
                    square(out,at.add(left.scale(size*k*.4)).add(up.scale(sign*size*k*.4)),left,up,size*.46,WHITE,240);
            } else glint(out,at,left,up,size);
        }
    }

    private static final String[] ANCHOR={
            ".......gwwwg.......","......ww...ww......","......p.....p......",
            "......g.....g......","......ag...ga......",".......agwga.......",
            "........gpg........",".pw.....gpg.....wp.","gwgpppppwwwpppppgwg",
            ".aggggggggggggggga.","........gpg........","........gpg........",
            "........gpg........","........gpg........","w.......gpg.......w",
            "pw......gpg......wp","gpw.....gpg.....wpg","appw....gpg....wppa",
            "agw.....gpg.....wga",".pgw....gwg....wgp.",".gppw..wwpww..wppg.",
            "..agppwppgppwppga..","....agppgagppga....",".......agwga.......",
            ".........g........."
    };
    private static final String[] HOOK={
            "....wppg....","...wp..g....","..wp........",
            "..pg....w...","..pg...wp...","..wg..wwpg..",
            "...pg..pg...","....pg.pg...",".....wgg....",
            ".....pg.....","....wwp.....","...wp.ga....",
            "...pg.ga....","....gga....."
    };

    // The last row is the link attachment, so both fittings stay connected as they grow.
    private static void fitting(VertexConsumer out,String[] art,Vec3 eyelet,Vec3 side,Vec3 up,double size,int alpha) {
        double middle=(art[0].length()-1)*.5;
        for(int y=0;y<art.length;y++) {
            Vec3 row=eyelet.add(up.scale((art.length-1-y)*size));
            for(int x=0;x<art[y].length();x++) {
                int colour=metal(art[y].charAt(x));
                if(colour!=0) square(out,row.add(side.scale((x-middle)*size)),side,up,size,colour,alpha);
            }
        }
    }

    // Hollow octagonal links, alternating between two perpendicular planes.
    private static final double[] LONG={-.69,-.69,-.44,.44,.69,.69,.44,-.44};
    private static final double[] SHORT={-.12,.12,.33,.33,.12,-.12,-.33,-.33};
    private static void links(VertexConsumer out,Vec3 from,Vec3 to,double spacing,int alpha) {
        double distance=from.distanceTo(to);
        if(distance<.04) return;
        int count=Math.clamp((int)Math.round(distance/spacing),1,96);
        Vec3 axis=to.subtract(from).scale(1/distance);
        Vec3 side=axis.cross(from).normalize();
        if(side.lengthSqr()<.001) side=right(axis);
        Vec3 depth=axis.cross(side);
        Vec3 wide=side.scale(.88).add(depth.scale(.475));
        Vec3 narrow=side.scale(.475).subtract(depth.scale(.88));
        double pitch=distance/count;
        for(int i=0;i<count;i++) {
            Vec3 center=from.lerp(to,(i+.5)/count);
            Vec3 across=(i&1)==0?wide:narrow;
            for(int k=0;k<8;k++) {
                int colour=(k<2?WHITE:k<4?PALE:k==6?AMBER:GOLD);
                int argb=alpha<<24|colour;
                for(int v=0;v<4;v++) {
                    int j=(v==0 || v==3)?k:(k+1)%8;
                    double a=LONG[j]*(v<2?1:.77)*pitch;
                    double b=SHORT[j]*(v<2?1:.56)*pitch;
                    out.addVertex((float)(center.x+axis.x*a+across.x*b),
                            (float)(center.y+axis.y*a+across.y*b),
                            (float)(center.z+axis.z*a+across.z*b)).setColor(argb);
                }
            }
        }
    }

    private static void binding(VertexConsumer out,Vec3 socket,Vec3 feet,Vec3 contact,Vec3 peak,
                                double height,double width,double age,int alpha,boolean pin,Vec3 left,Vec3 up) {
        double elapsed=age-(pin?20:0);
        Vec3 hit=contact.add(0,height*.49,0);
        if(elapsed<12 && age>=4) {
            double fade=Math.clamp((12-elapsed)/7,0,1);
            if(pin && elapsed>=0) hit=feet.add(0,height*.49,0);
            sparks(out,socket,hit,left,up,age,fade);
        }
        for(int i=0;i<18;i++) {
            double t=(age-i%4)/14;
            if(t<=0 || t>=1) continue;
            Vec3 at=hit.add(Math.cos(i*2.4)*(.22+1.15*t),t*(i%7-3)*.52,Math.sin(i*2.4)*(.22+1.15*t));
            glint(out,at,left,up,(.04+i%3*.029)*Math.sin(Math.PI*t));
        }
        if(!pin) {
            // The server's end is the peak of the target's feet, not their
            // current height. The anchor stays overhead as the target bounces.
            Vec3 crown=peak.add(0,height+1.5,0);
            Vec3 shoulder=feet.add(0,height*.9,0);
            links(out,crown,shoulder,.245,alpha);
            double roll=.13*Math.cos(age*.22)*Math.exp(-age*.033);
            Vec3 side=left.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
            Vec3 vertical=up.scale(Math.cos(roll)).subtract(left.scale(Math.sin(roll)));
            double size=.094*Math.min(1,(age+1)/5);
            fitting(out,ANCHOR,crown,side,vertical,size,alpha);
            glint(out,crown.add(vertical.scale(size*23)),left,up,.08+.04*Math.sin(age*.37));
            if(age<5) glow(out,hit,left,up,2.1,1-age/5);
            return;
        }

        // Seat the barb just outside the chest, with a short chain down to the
        // ground while jumping is locked. At tick 20 it snaps taut to the hand.
        Vec3 facing=socket.subtract(feet).multiply(1,0,1).normalize();
        if(facing.lengthSqr()<.001) facing=SOUTH;
        double size=Math.clamp(height*.032,.025,.075);
        Vec3 eyelet=feet.add(facing.scale(width*.54+.08)).add(0,height*.32,0);
        Vec3 side=right(facing);
        fitting(out,HOOK,eyelet,side,UP,size,alpha);
        Vec3 barb=eyelet.add(UP.scale(size*10)).add(side.scale(size*2.5));
        bar(out,barb.add(facing.scale(-.09)),facing,UP,.10,size*.8,GOLD,alpha);
        Vec3 stake=feet.add(facing.scale(width*.54+.31)).add(0,.035,0);
        if(elapsed<0) {
            links(out,eyelet,stake,.16,alpha);
            spear(out,stake,UP.scale(-1),.031,alpha);
        } else {
            if(elapsed<5) glow(out,stake,left,up,1.55,1-elapsed/5);

        }
    }

    private static final int SLAM_RING_TICKS=56;

    private static double ringRadius(double age) {
        double t=Math.clamp(age/SLAM_RING_TICKS,0,1);
        return 2.5+2.75*t*(1.35-.35*t);
    }

    private static void ring(VertexConsumer out,Vec3 start,Vec3 eye,double age,Vec3 left,Vec3 up) {
        // Each glint lifts from the rim at its birth, then drifts independently.
        for(int i=0;i<48;i++) {
            int born=i*17%49;
            double phase=(age-born)/(13+i%8);
            if(phase<=0 || phase>=1) continue;
            double angle=i*2.39996, radius=ringRadius(born)*.91+.22*phase;
            Vec3 spark=start.add(radius*Math.cos(angle),.12+phase*(1.1+i%4*.32),radius*Math.sin(angle));
            glint(out,spark,left,up,(.056+.013*(i%4))*Math.sin(Math.PI*phase));
        }
        if(age>=SLAM_RING_TICKS) return;
        int alpha=(int)(255*Math.min(1,(SLAM_RING_TICKS-age)/3));
        var level=net.minecraft.client.Minecraft.getInstance().level;
        if(level==null) return;
        Vec3 at=start.add(eye);
        double step=ringRadius(age)/12.5;
        for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++) {
            double r=Math.hypot(x,z);
            if(r>12.45 || r<7.8) continue;
            // Four stepped inlays on a continuous ivory rim.
            double diagonal=Math.abs(Math.abs(x)-Math.abs(z));
            int colour;
            if(r>=10.85) colour=WHITE;
            else if(r>=10.1) colour=PALE;
            else if(diagonal<=1 && r>=8.35) colour=WHITE;
            else if(diagonal<=3 && r>=8.35) colour=GOLD;
            else if(diagonal<=5 && r>=9.4) colour=AMBER;
            else continue;
            Vec3 pos=at.add(x*step,0,z*step);
            var floor=level.clip(new net.minecraft.world.level.ClipContext(pos.add(0,1.05,0),pos.add(0,-2.1,0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if(floor.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK && floor.getDirection()==net.minecraft.core.Direction.UP)
                square(out,floor.getLocation().subtract(eye).add(0,.006,0),EAST,SOUTH,step,colour,alpha);
        }
    }

    private static void chain(VertexConsumer out,Vec3 start,Vec3 end,double age,int alpha,Vec3 left,Vec3 up) {
        Vec3 direction=end.subtract(start).normalize();
        double length=Math.min(60,end.distanceTo(start));
        double extension=1-Math.pow(1-Math.clamp((age+.3)/2.4,0,1),2);
        double reel=Math.clamp((age-8)/7,0,1);
        double reach=length*extension*(1-reel*reel);
        if(reach<.12) return;
        Vec3 tip=start.add(direction.scale(reach));
        Vec3 across=direction.cross(tip).normalize();
        if(across.lengthSqr()<.001) across=right(direction);
        // Feed links through the hand at a fixed spacing, keeping the head locked to the target.
        // Bridge the partial link at the grip as each full link feeds out.
        double grip=.08+(reach-.08)%.22;
        bar(out,start.add(direction.scale(grip*.5)),direction,across,grip*.5,.009,PALE,alpha);
        for(int i=0;reach-i*.22>.08;i++) {
            double distance=reach-i*.22;
            Vec3 center=start.add(direction.scale(distance));
            double width=(i&1)==0?.021:.009;
            for(int sign:new int[]{-1,1}) {
                Vec3 edge=center.add(across.scale(width*sign));
                bar(out,edge,direction,across,.094,.008,sign>0?WHITE:GOLD,alpha);
                Vec3 cap=center.add(direction.scale(.111*sign));
                bar(out,cap,direction,across,.018,width,WHITE,alpha);
            }
        }
        // Bright pulses travel toward the hook on cast and back to the palm on retrieval.
        double phase=(age<8?age:16-age)*.38;
        for(double d=.35+phase%1.35;d<reach;d+=1.35)
            square(out,start.add(direction.scale(d)),left,up,.064,WHITE,alpha);
        spear(out,tip,direction,Math.min(.062,reach*.055),alpha);
        double hit=(age-2)/5;
        if(hit>=0 && hit<1) {
            for(int i=0;i<12;i++) {
                double angle=i*Math.PI/6;
                Vec3 ray=left.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3 point=tip.add(ray.scale((.16+.53*hit)*(i%2==0?1:.7)));
                square(out,point,left,up,.085*(1-hit),i%2==0?WHITE:GOLD,alpha);
            }
        }
    }

    private static void bar(VertexConsumer out,Vec3 center,Vec3 axis,Vec3 side,double length,double width,int color,int alpha) {
        for(int i=0;i<4;i++) {
            Vec3 p=center.add(axis.scale(i<2?-length:length)).add(side.scale(i==0 || i==3?-width:width));
            out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor(alpha<<24|color);
        }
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

    static void square(VertexConsumer out,Vec3 center,Vec3 a,Vec3 b,double size,int colour,int alpha) {
        double r=size*.5;
        int argb=alpha<<24 | colour;
        for(int i=0;i<4;i++) {
            double u=i<2?-r:r,v=i==0 || i==3?-r:r;
            out.addVertex((float)(center.x+a.x*u+b.x*v),(float)(center.y+a.y*u+b.y*v),
                    (float)(center.z+a.z*u+b.z*v)).setColor(argb);
        }
    }
}
