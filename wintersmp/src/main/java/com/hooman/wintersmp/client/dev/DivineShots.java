package com.hooman.wintersmp.client.dev;

import com.hooman.hypercrown.client.dev.UiShots;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.honored.DivineIntegration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;

import net.minecraft.world.level.GameType;
import static com.hooman.wintersmp.honored.Manifestation.*;

/** Dedicated, throwaway flat world. Sample the real client layers at fixed offsets without a 48 hour timer. */
final class DivineShots {
    private DivineShots() {}

    static void plan() {
        int[] camera = new int[1];

        UiShots.act(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            UiShots.server(mc, player -> {
                var world = player.serverLevel();
                world.setDayTime(13900);
                world.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,player.server);
                BlockPos a = WeaponQuestData.get(player.getServer()).altar();
                if (a == null) a = com.hooman.hypercrown.block.ForgingAltarBlock.relocate(
                        player.getServer(), player.blockPosition().below().offset(0, 0, -10));

                player.setGameMode(GameType.CREATIVE);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.getInventory().clearContent();
                player.connection.teleport(a.getX()+.5, a.getY()+1, a.getZ()+.5, 0, 0);
                DivineIntegration.visit(player);
            });
        }, 95);
        UiShots.step("honored_shrine",mc -> {
            mc.setScreen(null);
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
        },20);
        UiShots.act(mc -> UiShots.server(mc,p -> {
            p.connection.teleport(p.getX(),p.getY(),p.getZ()-5,180,26);
        }),12);
        UiShots.step("honored_journal",mc -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.hooman.wintersmp.network.JournalAction(0)),16);
        UiShots.act(mc -> {
            mc.setScreen(null);
            UiShots.server(mc,DivineIntegration::enter);
        },65);
        UiShots.step("honored_arena",mc -> {
            mc.setScreen(null);
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
        },18);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::wave),22);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::wave),22);
        UiShots.step("honored_champion", mc -> {}, 8);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::wave),22);
        UiShots.act(mc -> UiShots.server(mc, player -> {
                var world=player.serverLevel();
                var a=WeaponQuestData.get(player.server).altar();
                player.connection.teleport(a.getX()+.5, a.getY()+1, a.getZ()+.5, 0, 0);
                player.getInventory().selected=4;
                DivineIntegration.ready(player);
                ArmorStand eye = new ArmorStand(world, a.getX()+.5, a.getY()+3.65, a.getZ()+8.7);
                eye.setInvisible(true);
                eye.setNoGravity(true);
                eye.moveTo(eye.getX(),eye.getY(),eye.getZ(),180,12);
                eye.setYHeadRot(180);
                world.addFreshEntity(eye);
                camera[0] = eye.getId();
        }), 50);
        UiShots.act(mc -> {
            mc.setScreen(null);
            var eye = mc.level.getEntity(camera[0]);
            if (eye != null) mc.setCameraEntity(eye);
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
        }, 10);
        UiShots.step("honored_hotbar",mc -> {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            UiShots.server(mc,p -> DivineIntegration.cue(p,GATHER+298));
        },22);
        UiShots.act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.setCameraEntity(mc.level.getEntity(camera[0]));
        },4);
        for (int i = 0; i < 4; i++) {
            int t = new int[]{GATHER+4, WHITE+75, TRIGGER+26, END-3}[i];
            String name = new String[]{"sealed","white","crimson","gold"}[i];
            UiShots.step("honored_" + name, mc -> UiShots.server(mc,p -> DivineIntegration.cue(p,t)), i==0 ? 14 : 20);
        }
        UiShots.act(mc -> {
            mc.setCameraEntity(mc.player);
            UiShots.server(mc,DivineIntegration::check);
        }, 12);
        UiShots.step("honored_gems",mc -> mc.setScreen(new net.minecraft.client.gui.screens.Screen(
                net.minecraft.network.chat.Component.translatable("divine.wintersmp.title")) {
            @Override public void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float partial) {
                g.fill(0,0,width,height,0xff0d1020);
                g.drawCenteredString(font,title,width/2,height/2-84,0xffffd27e);
                int stride = Math.min(172,(width-20)/4);
                for (int i=0;i<4;i++) {
                    int center=width/2 + (2*i-3)*stride/2;
                    var stack=new net.minecraft.world.item.ItemStack(com.hooman.wintersmp.WinterRegistries.DIVINITY.get(i).get());
                    g.fill(center-stride/2+4,height/2-62,center+stride/2-4,height/2+72,0xff181d33);
                    g.pose().pushPose();
                    g.pose().translate(center-48,height/2-54,0);
                    g.pose().scale(6,6,1);
                    g.renderItem(stack,0,0);
                    g.pose().popPose();
                    g.drawCenteredString(font,stack.getHoverName(),center,height/2+50,0xffebecff);
                }
            }
            @Override public boolean isPauseScreen() { return false; }
        }),10);
        UiShots.act(mc -> mc.setScreen(null),6);
    }
}
