package com.hooman.wintersmp.client;

import com.hooman.wintersmp.network.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class JournalScreen extends BookViewScreen {
    static final KeyMapping KEY=new KeyMapping("key.wintersmp.journal",GLFW.GLFW_KEY_J,"key.categories.gameplay");
    private final JournalPage page;

    JournalScreen(JournalPage page) {
        super(pages(page));
        this.page=page;
    }

    public static void show(JournalPage p) {
        var mc=Minecraft.getInstance();
        if (mc.player!=null && (mc.screen==null || mc.screen instanceof JournalScreen)) mc.setScreen(new JournalScreen(p));
    }

    static void request(int action) { PacketDistributor.sendToServer(new JournalAction(action)); }
    @Override public boolean isPauseScreen(){ return false; }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (KEY.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }

    private static void section(List<Component> pages,String heading,String body) {
        var font=Minecraft.getInstance().font;
        var lines=font.getSplitter().splitLines(heading+"\n\n"+body,112,Style.EMPTY);
        for(int start=0;start<lines.size();start+=13) {
            var result=Component.empty();
            for(int i=start;i<Math.min(start+13,lines.size());i++) {
                var line=Component.literal(lines.get(i).getString());
                if(i==0) line.withColor(0x875100);
                else if(line.getString().startsWith("+")) line.withStyle(ChatFormatting.DARK_GREEN);
                result.append(line).append("\n");
            }
            pages.add(result);
        }
    }

    private static BookAccess pages(JournalPage p) {
        List<Component> pages=new ArrayList<>();
        section(pages,p.title(),p.note());
        if(!p.tasks().isBlank()) section(pages,"Progress",p.tasks());
        if(!p.route().isBlank()) section(pages,"Directions",p.route());
        if(p.action()!=0) {
            String label=switch(p.action()) {
                case 1 -> "Take the oath";
                case 4 -> "Enter arena";
                case 6 -> "Offer fragments";
                case 7 -> "Call assembly";
                case 8 -> "Forfeit attempt";
                default -> "Make offering";
            };
            String warning=switch(p.action()) {
                case 1 -> "Your powers will be sealed. Only losing entrants regain their gem. The winner leaves their team.";
                case 8 -> "This ends your current arena attempt.";
                default -> "When you are ready, select the words below.";
            };
            pages.add(Component.literal(warning+"\n\n").append(Component.literal("["+label+"]")
                    .withStyle(s->s.withColor(ChatFormatting.DARK_RED).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE,"0")))));
        }
        return new BookAccess(pages);
    }

    @Override public boolean handleComponentClicked(Style style) {
        var click=style==null?null:style.getClickEvent();
        if(click!=null && click.getAction()==ClickEvent.Action.CHANGE_PAGE && "0".equals(click.getValue()) && page.action()!=0) {
            onClose();
            request(page.action());
            return true;
        }
        return super.handleComponentClicked(style);
    }
}
