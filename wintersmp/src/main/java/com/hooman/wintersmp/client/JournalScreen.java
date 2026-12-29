package com.hooman.wintersmp.client;

import com.hooman.wintersmp.network.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class JournalScreen extends Screen {
    static final KeyMapping KEY=new KeyMapping("key.wintersmp.journal",GLFW.GLFW_KEY_J,"key.categories.gameplay");
    private final JournalPage page;
    private boolean confirm;

    JournalScreen(JournalPage page) {
        super(Component.literal(page.title()));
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

    @Override protected void init() {
        int x=width/2, y=height/2+65;
        String label=switch(page.action()) {
            case 1 -> "Take the oath...";
            case 4 -> "Enter arena";
            case 6 -> "Present fragments";
            case 7 -> "Call the assembly";
            case 8 -> "Forfeit attempt...";
            case 0 -> "Refresh";
            default -> "Make offering";
        };
        addRenderableWidget(Button.builder(Component.literal(label),b->{
            if (!confirm && (page.action()==1 || page.action()==8)) {
                confirm=true;
                b.setMessage(Component.literal(page.action()==1?"Surrender my gem":"Confirm forfeit"));
                return;
            }
            onClose();
            request(page.action());
        }).bounds(x-133,y,160,20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"),b->onClose()).bounds(x+32,y,101,20).build());
    }

    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        renderBackground(g,mx,my,delta);
        int x=width/2, y=height/2-96;
        g.fill(x-146,y,x+146,y+192,0xffad9059);
        g.fillGradient(x-145,y+1,x+145,y+191,0xff202334,0xff10121c);
        int gold=0xffffda89;
        g.drawCenteredString(font,"DIVINE TRIALS",x,y+10,0xffb6bacd);
        for(int i=0;i<5;i++){
            int u=x-132+i*54;
            g.fill(u,y+25,u+48,y+27,i<page.stage()?0xff86dfc4:i==page.stage()?gold:0xff484c60);
        }
        g.drawCenteredString(font,title,x,y+36,gold);
        int row=y+54;
        String note=confirm && page.action()==1?"Your powers are sealed immediately. Only losing entrants get their original gem back. The winner leaves their team.":page.note();
        for(var line:font.split(Component.literal(note),266)) {
            g.drawString(font,line,x-132,row,0xffe5e6f3);
            row+=10;
        }
        int i=0;
        for(String task:page.tasks().split("\n")) {
            if(task.isEmpty()) continue;
            g.drawString(font,task.substring(1),x-132+i%2*135,y+89+i/2*13,task.startsWith("+")?0xff82e5bb:0xfff5bd99);
            i++;
        }
        g.fill(x-132,y+131,x+132,y+132,0xff494556);
        row=y+138;
        for(var line:font.split(Component.literal(page.route()),266)) {
            g.drawString(font,line,x-132,row,gold);
            row+=10;
        }
        for(var child:children()) if(child instanceof Button b) b.render(g,mx,my,delta);
    }
}
