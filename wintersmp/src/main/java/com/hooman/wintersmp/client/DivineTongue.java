package com.hooman.wintersmp.client;

import com.hooman.hypercrown.client.Dialogue;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

/**
 * How the Divine Powers speak: their letters, the light that moves through them, where they pause, and which of the seven
 * is heard. They speak as one, in every colour; now and then one of them comes forward, and the line, or a single word of
 * it, is in that one's colour, pitch and pace.
 */
final class DivineTongue {
    private DivineTongue() {}

    /** The seven, in the order of their lights in {@link DivinePowers}. */
    enum Power {
        HATE(0xff504c,.8f,1), HAPPINESS(0xffc13b,1.19f,.9), SHOCK(0x7dffc9,1.33f,.8), SORROW(0x66dcff,.89f,1.45),
        HONOR(0x609eff,1.06f,1.15), DREAD(0xc39aff,.75f,1.4), LOVE(0xff8fd0,1.12f,1.15);

        final int color;
        /** The pitch of its voice, and ticks to a letter. */
        final float pitch;
        final double pace;

        Power(int color,float pitch,double pace) {
            this.color=color;
            this.pitch=pitch;
            this.pace=pace;
        }

        /** Whose colour it is, or null for all of them together. */
        static Power of(int color) {
            for(var power:values()) if(power.color==color) return power;
            return null;
        }
    }

    /** The lines one of them says alone, away from the ceremony, which colours its own. */
    private static final Map<String,Power> ALONE=Map.ofEntries(
            Map.entry("hail.1",Power.SHOCK), Map.entry("hail.3",Power.HONOR), Map.entry("hail.4",Power.SORROW),
            Map.entry("vow.0",Power.SHOCK), Map.entry("vow.1",Power.HAPPINESS), Map.entry("vow.2",Power.LOVE), Map.entry("vow.3",Power.HATE),
            Map.entry("vow.4",Power.DREAD), Map.entry("vow.5",Power.HONOR), Map.entry("vow.6",Power.SORROW),
            Map.entry("oath.1",Power.LOVE),
            Map.entry("set.1",Power.HAPPINESS), Map.entry("set.2",Power.HATE), Map.entry("set.3",Power.SORROW), Map.entry("set.4",Power.DREAD),
            Map.entry("done.2",Power.HAPPINESS), Map.entry("done.3",Power.SHOCK), Map.entry("done.4",Power.LOVE), Map.entry("done.5",Power.HONOR),
            Map.entry("last.1",Power.DREAD));
    private static final String PREFIX="divine.wintersmp.";
    /** A line with no colour of its own is everyone's. */
    private static final int ALL=0xffffff, WARM=0xffdf9a;

    static Power alone(Component text) {
        return text.getContents() instanceof TranslatableContents words && words.getKey().startsWith(PREFIX)
                ?ALONE.get(words.getKey().substring(PREFIX.length())):null;
    }

    /** A line of theirs in their letters, and in the colour of whoever says it. */
    static Component line(Component text) {
        var power=alone(text);
        return text.copy().withStyle(DivineTongue::letters).withColor(power==null?ALL:power.color);
    }

    static Style letters(Style style) { return font(style,"divine_"); }
    static Style bold(Style style) { return font(style,"divine_bold_").withBold(false); }

    private static Style font(Style style,String name) {
        return style.withFont(WinterSmp.id(name+Mth.clamp((int)Math.round(Minecraft.getInstance().getWindow().getGuiScale()),1,6)));
    }

    // ------------------------------------------------------------------ pace

    /** When each letter of a line is said, in ticks from its start, and whose voice says it. Spaces are left out. */
    record Speech(int[] at,Power[] by) {
        int length() { return at.length==0?1:at[at.length-1]+1; }

        /** The voice to be heard on this tick, if any. */
        Optional<Sound> heard(int tick) {
            int i=Arrays.binarySearch(at,tick);
            return i<0?Optional.empty():Optional.of(new Sound(by[i]));
        }
    }

    record Sound(Power by) {}

    /** Works out how a line is said. With a {@code limit} the pauses, and if it must be the letters, are hurried to fit in it. */
    static Speech speech(Component text,int limit) {
        var words=new StringBuilder();
        var ink=new java.util.ArrayList<Power>();
        text.visit((style,part) -> {
            var power=style.getColor()==null?null:Power.of(style.getColor().getValue());
            part.codePoints().forEach(point -> {
                words.appendCodePoint(point);
                ink.add(power);
            });
            return Optional.empty();
        },Style.EMPTY);
        int[] points=words.codePoints().toArray();
        int count=0;
        double letters=0, pauses=0;
        double[] wait=new double[points.length];
        for(int i=0;i<points.length;i++) {
            if(!Character.isWhitespace(points[i])) count++;
            letters+=ink.get(i)==null?1:ink.get(i).pace;
            wait[i]=pause(points,i);
            pauses+=wait[i];
        }
        double quick=limit>0 && letters>limit?limit/letters:1;
        double rest=limit>0 && pauses>0?Math.clamp((limit-letters*quick)/pauses,0,1):1;
        int[] at=new int[count];
        var by=new Power[count];
        double clock=0;
        for(int i=0,n=0;i<points.length;i++) {
            if(!Character.isWhitespace(points[i])) {
                at[n]=(int)clock;
                by[n++]=ink.get(i);
            }
            clock+=(ink.get(i)==null?1:ink.get(i).pace)*quick+wait[i]*rest;
        }
        return new Speech(at,by);
    }

    /** Ticks of silence after a mark. The dots of an ellipsis come one by one, and nothing waits after the last word. */
    private static double pause(int[] points,int i) {
        boolean last=i==points.length-1;
        if(points[i]=='.' && (i>0 && points[i-1]=='.' || !last && points[i+1]=='.'))
            return last?0:points[i+1]=='.'?5:16;
        if(last || !Character.isWhitespace(points[i+1])) return 0;
        return switch(points[i]) {
            case ',' -> 5;
            case ';',':','–','—' -> 8;
            case '.' -> 12;
            case '!' -> 10;
            case '?' -> 15;
            case '…' -> 18;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ light

    /** Speaks a line: letters, light and pace. {@code stay} is counted from its last letter. */
    static void speak(Component text,Speech speech,int stay,int age) {
        Dialogue.speak(text,speech.at,DivineTongue::ink,speech.length()+stay,age);
    }

    /**
     * The colour of a letter. All of them together pass through the seven colours, a slow tide in warm light; one alone
     * keeps its own, with a gleam running along it. Every letter arrives white and cools.
     */
    static int ink(int letter,double since,int color) {
        double t=net.minecraft.Util.getMillis()/50.;
        int ink;
        if(color==ALL) {
            var powers=Power.values();
            double where=letter*.11-t*.035;
            int i=Mth.floor(where);
            ink=DivineLight.mix(WARM,DivineLight.mix(powers[Math.floorMod(i,7)].color,powers[Math.floorMod(i+1,7)].color,DivineLight.smooth(where-i)),.62);
        } else ink=color;
        double gleam=Math.pow(Math.max(0,Math.sin(letter*.2-t*.11)),4);
        ink=DivineLight.mix(ink,0xffffff,(color==ALL?.35:.6)*gleam);
        return DivineLight.mix(0xffffff,ink,DivineLight.smooth(since/9));
    }
}
