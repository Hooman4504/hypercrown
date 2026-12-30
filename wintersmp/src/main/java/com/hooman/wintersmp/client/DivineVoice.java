package com.hooman.wintersmp.client;

import com.hooman.hypercrown.client.Dialogue;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.honored.Manifestation;
import com.hooman.wintersmp.network.DivineSay;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayDeque;
import java.util.List;

/** Words that only this player is given: the Divine Powers speaking, or a feeling that has no voice. One line at a time, shown by {@link Dialogue}. */
@EventBusSubscriber(modid=WinterSmp.MODID,value=Dist.CLIENT)
public final class DivineVoice {
    private DivineVoice() {}

    /** A line, how long to wait before it, and whether it is spoken. */
    private record Line(Component text,int delay,boolean spoken) {}
    private static final ArrayDeque<Line> lines=new ArrayDeque<>();
    /** Ticks a line is held after its last letter before the next one, and between two things felt: time to read the first. */
    private static final int HOLD=46, FADE=10, GAP=8, LINGER=50, FELT=55;
    private static Line now;
    private static DivineTongue.Speech speech;
    private static int age;

    public static void receive(DivineSay say) {
        if(!say.spoken()) { feel(say.lines()); return; }
        // Something new to say replaces whatever was still waiting to be said, but never cuts a line short.
        lines.clear();
        int wait=say.delay();
        for(var text:say.lines()) {
            lines.add(new Line(DivineTongue.line(text),wait,true));
            wait=GAP;
        }
    }

    /** Things without a voice, one after another. Asked for again before the last has come, they just go on. */
    static void feel(List<Component> texts) {
        if(speaking() || !lines.isEmpty()) return;
        int wait=0;
        for(var text:texts) {
            lines.add(new Line(text,wait,false));
            wait=FELT;
        }
    }

    static void clear() {
        lines.clear();
        now=null;
    }

    /** Whether the Divine Powers are speaking, or between two lines of it. */
    static boolean speaking() {
        return now!=null && now.spoken || !lines.isEmpty() && lines.peek().spoken && lines.peek().delay<=GAP+20;
    }

    /** Whichever of them is speaking alone, or null. */
    static DivineTongue.Power alone() { return now!=null && now.spoken?DivineTongue.alone(now.text):null; }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.isPaused()) return;
        if(DivineScene.tick()>=Manifestation.GATHER) { clear(); return; } // The ceremony has its own words.
        if(now==null) {
            var next=lines.poll();
            if(next==null) return;
            if(next.delay>0) { lines.addFirst(new Line(next.text,next.delay-1,next.spoken)); return; }
            now=next;
            age=0;
            // What they feel has no voice, so it comes like any other message.
            if(!now.spoken) { Dialogue.say(now.text); now=null; return; }
            speech=DivineTongue.speech(now.text,0);
            DivineTongue.speak(now.text,speech,HOLD+FADE+LINGER,0);
        }
        speech.heard(age).ifPresent(sound -> DivineDialogue.voice(sound.by()));
        if(age>=speech.length()+HOLD+FADE) {
            now=null;
            return;
        }
        age++;
    }
}
