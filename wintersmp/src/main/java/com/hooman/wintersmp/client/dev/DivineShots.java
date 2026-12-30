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
                world.setDayTime(1000);
            });
        }, 95);
        UiShots.step("honored_court",mc -> {
            mc.gui.getChat().clearMessages(false);
            UiShots.server(mc,DivineIntegration::court);
        },40);
        UiShots.step("honored_forecourt",mc -> UiShots.server(mc,p->{
            var a=WeaponQuestData.get(p.server).altar();
            p.connection.teleport(a.getX()+.5,a.getY()+6,a.getZ()+19,180,29);
        }),24);
        UiShots.step("honored_altar",mc -> UiShots.server(mc,p->{
            var a=WeaponQuestData.get(p.server).altar();
            p.connection.teleport(a.getX()+.5,a.getY()+5,a.getZ()+6.3,180,49);
        }),24);
        UiShots.step("honored_upper",mc -> UiShots.server(mc,p->{
            var a=WeaponQuestData.get(p.server).altar();
            p.connection.teleport(a.getX()+.5,a.getY()+24,a.getZ()+5,180,30);
        }),20);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::visit),30);
        // Reproduce the separate creative slot packets and hold the gem for over two seconds.
        var held=new net.minecraft.world.item.ItemStack[1];
        UiShots.act(mc -> {
            held[0]=mc.player.getInventory().getItem(0).copy();
            mc.gameMode.handleCreativeModeItemAdd(net.minecraft.world.item.ItemStack.EMPTY,36);
        },75);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::checkMoving),6);
        UiShots.act(mc -> mc.gameMode.handleCreativeModeItemAdd(held[0],45),8);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::checkGem),6);
        UiShots.act(mc -> mc.gameMode.handleCreativeModeItemAdd(held[0],36),8);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::checkGem),6);
        UiShots.act(mc -> {
            mc.gameMode.handleCreativeModeItemAdd(net.minecraft.world.item.ItemStack.EMPTY,36);
            mc.player.closeContainer();
        },12);
        UiShots.act(mc -> UiShots.server(mc, DivineIntegration::checkGem),8);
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
        UiShots.step("honored_reliquary",mc -> UiShots.server(mc,DivineIntegration::openKit),15);
        UiShots.act(mc -> mc.player.closeContainer(),10);
        UiShots.act(mc -> UiShots.server(mc,p->p.setGameMode(GameType.SURVIVAL)),8);
        UiShots.step("honored_pvpkit",mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)),12);
        UiShots.act(mc -> mc.setScreen(null),5);
        UiShots.act(mc -> UiShots.server(mc,p->p.setGameMode(GameType.CREATIVE)),8);
        UiShots.step("honored_held",mc -> {
            mc.player.getInventory().selected=0;
            mc.gui.getChat().clearMessages(false);
        },18);
        UiShots.step("honored_f5",mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT),14);
        UiShots.act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.getInventory().selected=0;
            mc.gui.getChat().clearMessages(false);
            UiShots.server(mc,DivineIntegration::aim);
        },90);
        UiShots.act(mc -> mc.options.keyShift.setDown(true),5);
        UiShots.act(mc -> {
            if(!(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult))
                throw new IllegalStateException("Parry test needs a target");
            net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
        },5);
        UiShots.act(mc -> {
            mc.options.keyShift.setDown(false);
        },3);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkTargetParry),30);
        UiShots.step("honored_sunline",mc -> mc.options.keyUse.setDown(true),4);
        UiShots.act(mc -> {},9);
        UiShots.act(mc -> {
            mc.options.keyUse.setDown(false);
            UiShots.server(mc,DivineIntegration::checkMoves);
        },10);
        UiShots.step("honored_slam_start",mc -> UiShots.server(mc,DivineIntegration::previewSlam),7);
        UiShots.step("honored_slam",mc -> {},19);
        UiShots.step("honored_slam_wide",mc -> {},22);
        UiShots.step("honored_slam_clear",mc -> {},13);
        for(boolean pin:new boolean[]{true,false}) {
            UiShots.act(mc -> UiShots.server(mc,p->DivineIntegration.previewCombo(p,pin)),14);
            UiShots.act(mc -> mc.options.keyShift.setDown(true),4);
            UiShots.act(mc -> {
                if(pin) mc.options.keyUse.setDown(true);
                else net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            },3);
            UiShots.act(mc -> {
                mc.options.keyUse.setDown(!pin);
                if(pin) net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            },4);
            UiShots.step(pin?"honored_groundseal":"honored_skytether",mc -> {
                mc.options.keyUse.setDown(false);
                mc.options.keyShift.setDown(false);
                UiShots.server(mc,p->DivineIntegration.bindPreview(p,pin));
            },12);
            UiShots.act(mc -> UiShots.server(mc,DivineIntegration::clearPreview),5);
        }
        UiShots.step("honored_drops",mc -> UiShots.server(mc,DivineIntegration::dropPreview),26);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::collectPreview),15);
        UiShots.step("honored_shield",mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            UiShots.server(mc,DivineIntegration::showShield);
        },22);
        UiShots.act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON),5);
        UiShots.step("honored_gems",mc -> mc.setScreen(new net.minecraft.client.gui.screens.Screen(
                net.minecraft.network.chat.Component.translatable("divine.wintersmp.title")) {
            @Override public void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float partial) {
                g.fill(0,0,width,height,0xff0d1020);
                g.drawCenteredString(font,title,width/2,height/2-84,0xffffd27e);
                var stack=new net.minecraft.world.item.ItemStack(com.hooman.wintersmp.WinterRegistries.DIVINITAS.get());
                g.pose().pushPose();
                g.pose().translate(width/2-56,height/2-62,0);
                g.pose().scale(7,7,1);
                g.renderItem(stack,0,0);
                g.pose().popPose();
                g.drawCenteredString(font,stack.getHoverName(),width/2,height/2+60,0xffffd27e);
            }
            @Override public boolean isPauseScreen() { return false; }
        }),10);
        UiShots.act(mc -> mc.setScreen(null),6);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testReturn),65);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testRestore),126);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkRestore),6);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testBed),65);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkBed),6);
        UiShots.step("honored_fractures",mc -> mc.setScreen(new net.minecraft.client.gui.screens.Screen(
                net.minecraft.network.chat.Component.literal("Catastrophe gems")) {
            @Override public void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float partial) {
                g.fill(0,0,width,height,0xff171721);
                var gems=com.hooman.hypercrown.gem.CatastropheGem.values();
                var labels=new String[]{"Pristine","Worn","Cracked","Dormant","Broken"};
                int size=Math.min((width-74)/gems.length,(height-48)/5);
                int left=(width-size*gems.length+56)/2, top=(height-size*5+20)/2;
                g.drawCenteredString(font,title,width/2,top-19,0xffffd27e);
                for(int row=0;row<5;row++) {
                    g.drawString(font,labels[row],left-52,top+size*row+size/2-4,0xfff8eacc);
                    for(int col=0;col<gems.length;col++) {
                        var stack=gems[col].stack();
                        com.hooman.hypercrown.gem.GemQuality.set(stack,com.hooman.hypercrown.gem.GemQuality.byTier(3-row));
                        if(row==4) net.minecraft.world.item.component.CustomData.update(
                                net.minecraft.core.component.DataComponents.CUSTOM_DATA,stack,tag->tag.putBoolean("divineFracture",true));
                        g.pose().pushPose();
                        g.pose().translate(left+size*col+2,top+size*row+2,0);
                        g.pose().scale((size-4)/16f,(size-4)/16f,1);
                        g.renderItem(stack,0,0);
                        g.pose().popPose();
                    }
                }
            }
            @Override public boolean isPauseScreen() { return false; }
        }),10);
        UiShots.act(mc -> mc.setScreen(null),5);
    }
}
