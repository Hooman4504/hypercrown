package com.hooman.wintersmp.client;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.wintersmp.WinterRegistries;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** One broadcast, locally staged so spectators across dimensions see the same apparition. */
final class CrimsonVision {
    private static long start=-1;
    private static int beat;
    private static final String[] LINES={
            "You mock what sleeps beneath my gold.",
            "Then cut your own stone.",
            "Three rivals. One star. One bearer.",
            "ARATIX"
    };
    static void begin() { start=Util.getMillis(); beat=-1; }
    static void stop() { start=-1; }

    static void draw(GuiGraphics g,Minecraft mc) {
        if(start<0 || mc.player==null) return;
        double t=(Util.getMillis()-start)/50.;
        if(t>=176) { stop(); return; }
        if(mc.options.hideGui) return;
        int line=(int)t/44;
        if(beat!=line) {
            beat=line;
            var sound=switch(line) {
                case 0 -> SoundEvents.WARDEN_HEARTBEAT;
                case 1 -> SoundEvents.ANVIL_USE;
                case 2 -> SoundEvents.WARDEN_ATTACK_IMPACT;
                default -> SoundEvents.WARDEN_SONIC_BOOM;
            };
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound,line==3?1.3f:.78f,.65f));
        }
        int w=g.guiWidth(),h=g.guiHeight(),x=w/2,y=h/3;
        double visible=Math.clamp(Math.min(t/16,(176-t)/15),0,1);
        double spread=Math.min(1,h/290.)*visible;
        double collapse=Math.clamp((t-104)/28,0,1);
        double burst=Math.clamp((t-132)/22,0,1);
        int tint=(int)(85*visible)<<24 | 0x21010e;
        g.fillGradient(0,0,w,h/2,tint,0x0021010e);
        g.fillGradient(0,h/2,w,h,0x0021010e,tint);
        // Three coiling strands wind in and break outwards on the final beat.
        for(int i=0;i<3;i++) for(int j=0;j<42;j++) {
            double a=2*Math.PI*i/3+t*.067+collapse*2-j*.063;
            double radius=(46+6*Math.cos(t*.075+j*.07))*(1-collapse)+burst*(44+j*1.3);
            double r=radius*spread;
            int dx=(int)(x+r*Math.cos(a)),dy=(int)(y+r*.76*Math.sin(a));
            int rgb=j<3?0xffeadb:t<44+i*14?0xe9a62c:j%5==0?0xff4761:0xb30933;
            int alpha=(int)(visible*(255-j*5)*(1-burst*.9));
            int s=j<4?2:1;
            g.fill(dx-s,dy-s,dx+s,dy+s,alpha<<24|rgb);
        }
        if(t>132 && t<135) g.fill(0,0,w,h,0x34ff3261);
        float scale=(float)(spread*(t<132?3.25*(1-collapse*.93):2.7+Math.sin(burst*Math.PI)));
        if(scale>.01) {
            var pose=g.pose();
            pose.pushPose();
            pose.translate(x,y+Math.sin(t*.1)*3,0);
            pose.mulPose(Axis.ZP.rotationDegrees((float)(t<132?Math.sin(t*.08)*6+collapse*90:0)));
            pose.scale(scale,scale,1);
            g.renderItem(t<132?ModRegistries.HYPERCROWN.get().getDefaultInstance()
                    :WinterRegistries.ARATIX.get().getDefaultInstance(),-8,-8);
            pose.popPose();
        }
        String full=LINES[line];
        int count=line==3?full.length():Math.min(full.length(),(int)((t-line*44)*1.25));
        g.drawString(mc.font,full.substring(0,count),x-mc.font.width(full)/2,y+(int)(45*Math.min(1,h/290.)),
                line==3?0xffff3559:0xffffdfbd,true);
    }
}
