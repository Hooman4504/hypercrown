package com.hooman.wintersmp.client;

import com.hooman.wintersmp.network.GiftView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;

public final class GiftScreen extends Screen {
    private final GiftView view;
    private final long expires;
    private Button accept;
    private GiftScreen(GiftView v) {
        super(Component.literal("Gift from "+v.sender()));
        view=v;
        expires=Util.getMillis()+50L*v.ticks();
    }
    public static void show(GiftView view) {
        Minecraft.getInstance().setScreen(new GiftScreen(view));
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        int x=width/2,y=height/2;
        accept=addRenderableWidget(Button.builder(Component.literal("Accept").withColor(0x91efad),b->answer(true))
                .bounds(x-97,y+35,94,20).build());
        addRenderableWidget(Button.builder(Component.literal("Decline").withColor(0xff9999),b->answer(false))
                .bounds(x+3,y+35,94,20).build());
    }
    private void answer(boolean yes){
        minecraft.player.connection.sendCommand("giftreply "+view.id()+" "+yes);
        onClose();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        int x=width/2,y=height/2;
        long remaining=Math.max(0,expires-Util.getMillis());
        accept.active=remaining>0;
        super.render(g,mx,my,partial);
        g.fill(x-108,y-66,x+108,y+31,0xf0141019);
        g.renderOutline(x-108,y-66,216,97,0xffb38b47);
        g.drawCenteredString(font,title,x,y-57,0xffffd887);
        g.fill(x-13,y-42,x+13,y-16,0xff503d29);
        g.renderOutline(x-13,y-42,26,26,0xffeabb67);
        g.renderItem(view.stack(),x-8,y-37);
        g.renderItemDecorations(font,view.stack(),x-8,y-37);
        String label=view.stack().getCount()+" × "+view.stack().getHoverName().getString();
        g.drawCenteredString(font,font.plainSubstrByWidth(label,198),x,y-10,0xffffffff);
        g.drawCenteredString(font,remaining==0?"Expired":"Free gift  •  "+((remaining+999)/1000)+"s left",x,y+8,0xffc9bfd7);
        if(Math.abs(mx-x)<13 && Math.abs(my-y+29)<13) g.renderTooltip(font,view.stack(),mx,my);
    }
}
