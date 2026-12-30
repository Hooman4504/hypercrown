package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.honored.Manifestation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The Divine Powers far off, away from the shrine: every so often during the trials they hang faintly in the distance for
 * a few seconds, so the player knows they still watch. They are gone once looked at for a while, or come close to.
 */
@EventBusSubscriber(modid=WinterSmp.MODID,value=Dist.CLIENT)
public final class DivineWatch {
    private DivineWatch() {}

    /** Ticks after leaving the shrine until the first, and from one to the next: at least this, and up to as much again. */
    private static final int FIRST=20*90, AGAIN=20*60*5;
    /** With nowhere in sight for them to be, it is tried again this soon. */
    private static final int RETRY=20*10;
    private static final int NEAREST=34, FARTHEST=62, TOO_CLOSE=22, SEEN=50;
    private static final double AIM=Math.cos(Math.toRadians(4)), FAINT=.5, SIZE=3.4;

    private static Vec3 at;
    private static double light, before;
    private static int next=FIRST, left, seen, age;

    static void clear() {
        at=null;
        light=before=0;
        next=FIRST;
    }

    /** For the screenshots. */
    public static Vec3 position() { return at; }
    public static void soon() { next=1; }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(p==null || mc.level==null || mc.isPaused()) return;
        var guide=DivinePowers.guide();
        boolean watching=guide.watching() && !p.isSpectator() && DivineScene.tick()<Manifestation.GATHER;
        if(guide.powers()) next=FIRST+p.getRandom().nextInt(FIRST);
        if(at==null) {
            if(!watching || --next>0) return;
            at=place(mc,p);
            next=at==null?RETRY:AGAIN+p.getRandom().nextInt(AGAIN);
            left=240+p.getRandom().nextInt(160);
            seen=0;
            return;
        }
        age++;
        Vec3 to=at.subtract(p.getEyePosition());
        double far=to.length();
        if(far>FARTHEST*2) { at=null; light=before=0; return; } // A teleport, or another dimension.
        if(p.getLookAngle().dot(to.scale(1/far))>AIM) seen++;
        if(!watching || far<TOO_CLOSE || seen>SEEN) left=0;
        before=light;
        light=Math.clamp(light+(left-->0?.02:-.025),0,1);
        if(light==0 && left<0) at=null;
    }

    /** Somewhere ahead of the player, above the ground there and in plain sight. Null if there is none. */
    private static Vec3 place(Minecraft mc,LocalPlayer p) {
        var random=p.getRandom();
        Vec3 eye=p.getEyePosition();
        double most=Math.min(FARTHEST,mc.options.getEffectiveRenderDistance()*16*.7);
        for(int i=0;i<24;i++) {
            double yaw=Math.toRadians(p.getYRot()+(random.nextDouble()-.5)*80), out=NEAREST+random.nextDouble()*Math.max(0,most-NEAREST);
            double x=eye.x-Math.sin(yaw)*out, z=eye.z+Math.cos(yaw)*out;
            var column=BlockPos.containing(x,eye.y,z);
            if(!mc.level.hasChunkAt(column)) continue;
            double ground=mc.level.dimensionType().hasCeiling()?eye.y-3:
                    Math.max(eye.y-8,mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING,column.getX(),column.getZ()));
            var spot=new Vec3(x,ground+4+random.nextDouble()*7,z);
            if(spot.y>eye.y+26 || !mc.level.isEmptyBlock(BlockPos.containing(spot))) continue;
            if(mc.level.clip(new ClipContext(eye,spot,ClipContext.Block.VISUAL,ClipContext.Fluid.ANY,(Entity)p)).getType()==HitResult.Type.MISS) return spot;
        }
        return null;
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || at==null) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double shine=DivineLight.smooth(Mth.lerp(partial,before,light))*FAINT, t=age+partial;
        if(shine<.01) return;
        var camera=event.getCamera();
        Vec3 pos=at.add(Math.sin(t*.021)*1.6,Math.sin(t*.047)*.7,Math.cos(t*.017)*1.6).subtract(camera.getPosition());
        DivineLight.paint(event,out->DivinePowers.body(out,pos,new Vec3(camera.getLeftVector()),new Vec3(camera.getUpVector()),t,shine,0,SIZE,0));
    }
}
