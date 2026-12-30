package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.DivineGuide;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

/**
 * The star over the Divine Shrine, day and night, for the one player the server shows it to. It hangs at a fixed height
 * above the shrine, so it is a compass: low towards it from far off, and climbing until it is overhead. Near the shrine it
 * goes out, for by then the Divine Powers have come down from it.
 */
@EventBusSubscriber(modid=WinterSmp.MODID,value=Dist.CLIENT)
public final class GuideStar {
    private GuideStar() {}

    /** How high above the shrine it hangs, and the least it rises above the horizon. */
    static final double HEIGHT=900, LEAST=Math.toRadians(13);
    /** How long it has to be looked at before it is felt, and how closely. */
    private static final int GAZE=60;
    private static final double AIM=Math.cos(Math.toRadians(5.5));
    private static final int WHITE=0xffffff, WARM=0xffdf9a, GOLD=0xffc257;

    private static double light, before;
    private static int gaze;
    private static boolean felt, seen;

    static void clear() {
        light=before=0;
        gaze=0;
        felt=seen=false;
    }

    /** Which way it is from here. */
    static Vec3 direction(Vec3 eye,Vec3 shrine) {
        double dx=shrine.x-eye.x, dz=shrine.z-eye.z, flat=Math.sqrt(dx*dx+dz*dz);
        double up=Math.max(LEAST,Math.atan2(HEIGHT,flat));
        if(flat<.01) return new Vec3(0,1,0);
        return new Vec3(dx/flat*Math.cos(up),Math.sin(up),dz/flat*Math.cos(up));
    }

    private static Vec3 shrine(DivineGuide guide) { return Vec3.atCenterOf(guide.shrine()); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || mc.isPaused()) return;
        var guide=DivinePowers.guide();
        before=light;
        double want=0;
        if(guide.light()>0 && mc.level.dimension()==Level.OVERWORLD) {
            var to=shrine(guide).subtract(mc.player.position());
            want=guide.light()*Math.clamp((to.horizontalDistance()-24)/60,0,1);
        }
        light=Math.abs(want-light)<.004?want:light+(want-light)*.06;
        if(light>.02 && !seen) {
            seen=true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE,.7f,.35f));
        }
        gaze(mc,guide);
    }

    /** Whoever looks at it for a while feels something, once each time they play. */
    private static void gaze(Minecraft mc,DivineGuide guide) {
        if(felt || light<.1 || mc.screen!=null) { gaze=0; return; }
        Vec3 eye=mc.player.getEyePosition(), to=direction(eye,shrine(guide));
        if(mc.player.getLookAngle().dot(to)<AIM || mc.getCameraEntity()!=mc.player) { gaze=0; return; }
        if(gaze%10==0 && mc.level.clip(new ClipContext(eye,eye.add(to.scale(160)),ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,(Entity)mc.player)).getType()!=HitResult.Type.MISS) {
            gaze=0;
            return;
        }
        if(++gaze<GAZE) return;
        felt=true;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE,.5f,.8f));
        DivineVoice.feel(java.util.stream.Stream.of("star.1","star.2").map(key->(Component)Component.translatable("divine.wintersmp."+key)
                .withColor(0xf3f1ff).withStyle(net.minecraft.ChatFormatting.ITALIC)).toList());
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || light<=.004 && before<=.004 || mc.level.dimension()!=Level.OVERWORLD) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double shine=Mth.lerp(partial,before,light);
        Vec3 eye=event.getCamera().getPosition(), to=direction(eye,shrine(DivinePowers.guide()));
        // Behind the land, but in front of the clouds.
        double far=mc.options.getEffectiveRenderDistance()*16*1.4;
        float clouds=mc.level.effects().getCloudHeight();
        if(!Float.isNaN(clouds) && eye.y<clouds) far=Math.min(far,Math.max(24,(clouds-eye.y)/to.y*.88));
        Vec3 at=to.scale(far), side=to.cross(new Vec3(0,1,0));
        side=side.lengthSqr()<1e-4?new Vec3(1,0,0):side.normalize();
        Vec3 up=side.cross(to).normalize(), left=side;
        double size=far, time=(mc.level.getGameTime()%240000)+partial;
        DivineLight.paint(event,out->star(out,at,left,up,size,time,shine));
    }

    private static void star(VertexConsumer out,Vec3 at,Vec3 a,Vec3 b,double far,double t,double shine) {
        double breath=1+.07*Math.sin(t*.045), glint=1+.16*Math.sin(t*.11)*Math.sin(t*.037);
        double one=far*Math.tan(Math.toRadians(1)); // A degree of sky.
        DivineLight.disc(out,at,a,b,one*9*breath,GOLD,.16*shine);
        DivineLight.disc(out,at,a,b,one*4.2*breath,WARM,.34*shine);
        for(int i=0;i<8;i++) {
            double turn=i*Math.PI/4+.035*Math.sin(t*.021);
            Vec3 along=a.scale(Math.cos(turn)).add(b.scale(Math.sin(turn))), across=a.scale(-Math.sin(turn)).add(b.scale(Math.cos(turn)));
            boolean longer=i%2==0;
            double length=one*(longer?(i%4==0?6.2:8.4)*glint:2.9/glint);
            DivineLight.ray(out,at,along,across,length,one*(longer?.42:.3),WARM,.75*shine);
            DivineLight.ray(out,at,along,across,length*.72,one*.2,WHITE,shine);
        }
        DivineLight.disc(out,at,a,b,one*1.7,WHITE,.95*shine);
        DivineLight.disc(out,at,a,b,one*.85,WHITE,shine);
    }
}
