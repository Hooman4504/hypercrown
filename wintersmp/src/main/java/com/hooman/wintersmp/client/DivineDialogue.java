package com.hooman.wintersmp.client;

import com.hooman.hypercrown.client.Dialogue;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import static com.hooman.wintersmp.honored.Manifestation.*;

/** What the Divine Powers say in the ceremony, driven entirely by its clock and shown by {@link Dialogue}. */
final class DivineDialogue {
    private DivineDialogue() {}
    /** After the last line: the announcement itself. */
    private static final int AWAKE=99;
    private static final String PREFIX = "divine.wintersmp.";
    private static final int GOLD = 0xffffff, VIOLET = DivineTongue.Power.DREAD.color, OCHRE = 0xda982d;
    private static final int BLUE = DivineTongue.Power.HONOR.color, RED_INK = DivineTongue.Power.HATE.color;
    // Translate the highlighted spans separately, so word order can vary by language.
    private static MutableComponent word(int cue, int ink) {
        return Component.translatable(PREFIX + "word." + cue).withColor(ink);
    }

    private static Component speech(int cue) { return words(cue).withStyle(style -> style.getFont().equals(net.minecraft.network.chat.Style.DEFAULT_FONT) ? DivineTongue.letters(style) : style); }

    private static MutableComponent words(int cue) {
        String key = PREFIX + "line." + cue;
        return switch (cue) {
            case 0, 1, 7 -> Component.translatable(key).withColor(GOLD).withStyle(DivineTongue::bold);
            case 6, 8 -> Component.translatable(key, word(cue, VIOLET).withStyle(DivineTongue::bold)).withColor(GOLD);
            case 12 -> Component.translatable(key).withColor(BLUE).withStyle(DivineTongue::bold);
            case 13 -> Component.translatable(key, word(cue, BLUE)).withColor(GOLD);
            case 14, 15, 16 -> Component.translatable(key, word(cue, OCHRE)).withColor(GOLD);
            case 19 -> Component.translatable(key, word(cue, 0xff9090).withStyle(DivineTongue::bold)).withColor(GOLD);
            case 20 -> Component.translatable(key, word(cue, RED_INK)).withColor(0xe03636).withStyle(DivineTongue::bold);
            case 21 -> Component.translatable(key, word(cue, 0xde6448),
                    Component.translatable(PREFIX + "word.feelings").withColor(0xde6448))
                    .withColor(RED_INK).withStyle(DivineTongue::bold);
            default -> Component.translatable(key).withColor(GOLD);
        };
    }

    private static final net.minecraft.sounds.SoundEvent VOICE=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            com.hooman.wintersmp.WinterSmp.id("divine.voice"));
    /** One letter, said by one of them, or by all. */
    static void voice(DivineTongue.Power by) { sound(VOICE,by,.1f); }
    private static void sound(net.minecraft.sounds.SoundEvent sound,DivineTongue.Power by,float volume) {
        float pitch=(by==null?1:by.pitch)*(.985f+.03f*(float)Math.random());
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,pitch,volume));
    }

    private static final net.minecraft.sounds.SoundEvent COMMAND=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            com.hooman.wintersmp.WinterSmp.id("divine.command"));
    /** How long a line stays after the next has begun, moved up by it. */
    private static final int LINGER=60;
    private static int last=-1, said=-1;
    private static DivineTongue.Speech now;
    static void silence() {
        if (said>=0) Dialogue.hush();
        last=said=-1;
    }
    static void speak(Minecraft mc,int tick) {
        if (tick<GATHER || last==tick) return;
        last=tick;
        int cue=tick>=END ? AWAKE : line(tick);
        if (cue!=said) {
            said=cue;
            if (cue==AWAKE) {
                var text=awakening().copy().withStyle(DivineTongue::bold);
                if (tick<END+80) Dialogue.speak(text,new int[text.getString().length()],(letter,since,color) -> color,80+END-tick,0);
            } else {
                // The ceremony has its own clock, so the pauses take only what a line leaves of its time.
                now=DivineTongue.speech(speech(cue),duration(cue)-8);
                Dialogue.speak(speech(cue),now.at(),DivineTongue::ink,duration(cue)+LINGER,elapsed(tick,cue));
            }
        }
        if (cue==AWAKE) return;
        boolean command=tick>=TRIGGER;
        now.heard(elapsed(tick,cue)).ifPresent(sound -> sound(command ? COMMAND : VOICE,command ? null : sound.by(),command ? .15f : .12f));
    }
}
