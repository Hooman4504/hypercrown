package com.hooman.wintersmp.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

import static com.hooman.wintersmp.honored.Manifestation.*;

/** Plain action-bar dialogue, driven entirely by the ceremony clock. */
final class DivineDialogue {
    private DivineDialogue() {}
    private static final String PREFIX = "divine.wintersmp.";
    private static final int GOLD = 0xffd16b, VIOLET = 0xc39aff, OCHRE = 0xda982d;
    private static final int BLUE = 0x609eff, RED_INK = 0xff504c;
    // Translate the highlighted spans separately, so word order can vary by language.
    private static MutableComponent word(int cue, int ink) {
        return Component.translatable(PREFIX + "word." + cue).withColor(ink);
    }

    private static Component speech(int cue) {
        String key = PREFIX + "line." + cue;
        return switch (cue) {
            case 0, 1, 7 -> Component.translatable(key).withColor(GOLD).withStyle(ChatFormatting.BOLD);
            case 6, 8 -> Component.translatable(key, word(cue, VIOLET).withStyle(ChatFormatting.BOLD)).withColor(GOLD);
            case 12 -> Component.translatable(key).withColor(0x9ecbff).withStyle(ChatFormatting.BOLD);
            case 13 -> Component.translatable(key, word(cue, BLUE)).withColor(GOLD);
            case 14, 15, 16 -> Component.translatable(key, word(cue, OCHRE)).withColor(GOLD);
            case 19 -> Component.translatable(key, word(cue, 0xff9090).withStyle(ChatFormatting.BOLD)).withColor(GOLD);
            case 20 -> Component.translatable(key, word(cue, RED_INK)).withColor(0xe03636).withStyle(ChatFormatting.BOLD);
            case 21 -> Component.translatable(key, word(cue, 0xde6448),
                    Component.translatable(PREFIX + "word.feelings").withColor(0xde6448))
                    .withColor(RED_INK).withStyle(ChatFormatting.BOLD);
            default -> Component.translatable(key).withColor(GOLD);
        };
    }

    static void draw(GuiGraphics g, Minecraft mc, int tick) {
        Font font = mc.font;
        if (tick<GATHER) return;
        int cue=tick>=END ? -1 : line(tick);
        Component text=cue<0 ? awakening() : speech(cue);
        var rows=font.split(text,g.guiWidth()-18);
        int step=font.lineHeight+1;
        int y=g.guiHeight()-(mc.getCameraEntity()==mc.player ? 72 : 28)-(rows.size()-1)*step;
        // Measure fully wrapped rows before revealing them. Spaces discarded by wrapping
        // never cost a tick, and each glyph keeps its original colour and weight.
        int[] lengths = new int[rows.size()];
        int count = 0;
        for (int i=0; i<rows.size(); i++) {
            int row = i;
            rows.get(i).accept((index,style,cp) -> { lengths[row]++; return true; });
            count += lengths[i];
        }
        int visible = count;
        if (cue >= 0) {
            int reveal = revealTicks(cue,count);
            visible = Math.min(count, (elapsed(tick,cue)+1)*count/reveal);
        }
        for (int i=0; i<rows.size() && visible>0; i++) {
            FormattedCharSequence full = rows.get(i);
            int limit = visible;
            FormattedCharSequence partial = sink -> {
                int[] n = {0};
                return full.accept((index,style,cp) -> n[0]++ < limit && sink.accept(index,style,cp));
            };
            int x=(g.guiWidth()-font.width(full))/2;
            g.drawString(font,visible >= lengths[i] ? full : partial,x,y,0xffffffff,true);
            visible -= lengths[i];
            y += step;
        }
    }

    private static final net.minecraft.sounds.SoundEvent VOICE=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            com.hooman.wintersmp.WinterSmp.id("divine.voice"));
    static void oathVoice() {
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(VOICE,1f,.22f));
    }

    private static final net.minecraft.sounds.SoundEvent COMMAND=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            com.hooman.wintersmp.WinterSmp.id("divine.command"));
    // One native-speed sample per game tick, then a silent hold before the next line.
    private static int revealTicks(int cue,int glyphs) {
        return Math.max(1,Math.min(glyphs,duration(cue)-8));
    }
    private static int last=-1;
    static void speak(Minecraft mc,int tick) {
        if (tick<GATHER || tick>=END || last==tick) return;
        last=tick;
        int cue=line(tick);
        String words=speech(cue).getString();
        if (elapsed(tick,cue)>=revealTicks(cue,words.codePointCount(0,words.length()))) return;
        boolean command=tick>=TRIGGER;
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                command ? COMMAND : VOICE,1.0f,command ? .35f : .27f));
    }
}
