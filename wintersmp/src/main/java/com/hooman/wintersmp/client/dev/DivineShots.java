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

    /** The star from this far off, at this hour; the camera points a little under it. */
    private static void star(String name,double blocks,float under,int hour,int wait) {
        UiShots.act(mc -> UiShots.server(mc,p -> {
            p.serverLevel().setDayTime(hour);
            DivineIntegration.gaze(p,blocks,under);
        }),wait);
        UiShots.step(name,mc -> {},2);
    }

    /** Turns to the Divine Powers, wherever they have flown to. */
    private static void look(String name,int wait) { look(name,wait,7,com.hooman.wintersmp.client.DivinePowers::position); }

    private static void look(String name,int wait,int aside,java.util.function.Supplier<net.minecraft.world.phys.Vec3> where) {
        UiShots.act(mc -> {},wait);
        UiShots.step(name,mc -> {
            var at=where.get();
            if(at==null) throw new IllegalStateException("The Divine Powers are not here");
            var to=at.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-to.x,to.z))+aside);
            mc.player.setXRot((float)-Math.toDegrees(Math.atan2(to.y,Math.hypot(to.x,to.z)))+aside*.4f);
        },3);
    }

    private static void read(net.minecraft.client.Minecraft mc,int trial,int page) {
        UiShots.server(mc,p -> {
            var book=DivineIntegration.page(p,trial);
            mc.execute(() -> {
                var screen=new net.minecraft.client.gui.screens.inventory.BookViewScreen(
                        net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(book));
                mc.setScreen(screen);
                screen.setPage(page);
            });
        });
    }

    private static void setup() {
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
    }

    /** From the star to the promise, and every page of the book. Needs nothing of the rest, so both can run at once. */
    static void trials() {
        setup();
        // The star, from a mace alone. The search for the shrine's place, 4,000 blocks out, is the real one.
        UiShots.act(mc -> {
            mc.options.hideGui=true;
            UiShots.server(mc,DivineIntegration::mace);
        },400);
        star("star_day",0,6,1000,30);
        star("star_night",0,6,18000,30);
        UiShots.act(mc -> mc.options.hideGui=false,1);
        star("star_felt",0,0,18000,50);
        UiShots.step("star_felt_after",mc -> {},58);
        UiShots.act(mc -> mc.options.hideGui=true,1);
        star("star_middle",900,12,1000,40);
        star("star_near",150,30,1000,40);
        UiShots.act(mc -> {
            UiShots.server(mc,p -> {
                p.serverLevel().setDayTime(1000);
                DivineIntegration.visit(p);
            });
        },60);
        UiShots.act(mc -> {
            mc.options.hideGui=false;
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
        },1);
        UiShots.step("powers_hail",mc -> {},20);
        look("powers_hail_1",100);
        look("powers_hail_2",85);
        look("powers_hail_3",85);
        UiShots.act(mc -> {},140);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::swear),10);
        look("powers_quiet_1",260);
        UiShots.act(mc -> UiShots.server(mc,p -> p.serverLevel().setDayTime(18000)),30);
        look("powers_quiet_2",40);
        look("powers_quiet_3",50);
        UiShots.act(mc -> UiShots.server(mc,p -> p.serverLevel().setDayTime(1000)),10);
        for(int i=0;i<5;i++) for(int j=0;j<3;j++) {
            int trial=i, page=j;
            if(j!=1 && i!=0) continue;
            UiShots.step("trials_book_"+(i+1)+"_"+(j+1),mc -> read(mc,trial,page),10);
        }
        UiShots.act(mc -> mc.setScreen(null),4);
    }

    /** The gem dropped at the shrine: taken back, and then given up. */
    static void vow() {
        setup();
        UiShots.act(mc -> {
            UiShots.server(mc,p -> {
                DivineIntegration.shrine(p);
                DivineIntegration.visit(p);
            });
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
        },60);
        // Dropped with the player's own key: first taken back by walking away, then given up.
        UiShots.act(mc -> {
            mc.player.setYRot(180);
            mc.player.setXRot(-6);
            mc.player.drop(false);
        },56);
        UiShots.step("vow_part",mc -> {},10);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::away),14);
        UiShots.step("vow_kept",mc -> {},50);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::kept),10);
        UiShots.act(mc -> {
            mc.player.setYRot(180);
            mc.player.setXRot(-6);
            mc.player.drop(false);
        },92);
        UiShots.step("vow_choice",mc -> {},2);
        UiShots.step("vow_first",mc -> {},76);
        UiShots.step("vow_second",mc -> {},com.hooman.wintersmp.network.VowPayload.EACH);
        UiShots.step("vow_letting",mc -> mc.options.keyShift.setDown(true),48);
        UiShots.step("vow_drain",mc -> {},46);
        UiShots.step("vow_strain",mc -> mc.options.keyShift.setDown(false),50);
        UiShots.step("vow_edge",mc -> {},32);
        UiShots.step("vow_hush",mc -> {},20);
        UiShots.step("vow_blast",mc -> {},14);
        UiShots.step("vow_held",mc -> {},14);
        UiShots.step("vow_release",mc -> {},17);
        UiShots.step("vow_wave",mc -> {},9);
        UiShots.step("vow_one",mc -> {},46);
        UiShots.step("vow_words",mc -> {},150);
        UiShots.step("vow_book",mc -> {},96);
        UiShots.step("vow_drop",mc -> {},14);
        UiShots.act(mc -> {},60);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::sworn),10);
    }

    private static void tell(net.minecraft.client.Minecraft mc,String key,Object... args) {
        UiShots.server(mc,p -> p.displayClientMessage(net.minecraft.network.chat.Component.translatable(key,args).withColor(0xffda81),true));
    }

    private static void showing(int lines,String newest) {
        var now=com.hooman.hypercrown.client.Dialogue.showing();
        if(now.size()!=lines || !now.getFirst().contains(newest)) throw new IllegalStateException("Dialogue shows "+now);
    }

    /** Messages above the hotbar: one after another, counting in place, beside a voice, too many at once, and the game's own. */
    static void dialogue() {
        setup();
        UiShots.act(mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
            UiShots.server(mc,p -> p.setGameMode(GameType.SURVIVAL));
        },60);
        UiShots.act(mc -> mc.setScreen(null),5);
        UiShots.act(mc -> {
            var words=java.util.stream.Stream.of("stone.hum","stone.pull").map(key->(net.minecraft.network.chat.Component)
                    net.minecraft.network.chat.Component.translatable("divine.wintersmp."+key).withColor(0xffda81)).toList();
            com.hooman.wintersmp.client.DivineVoice.receive(new com.hooman.wintersmp.network.DivineSay(0,false,words));
            com.hooman.wintersmp.client.DivineVoice.receive(new com.hooman.wintersmp.network.DivineSay(0,false,words)); // Used twice.
        },45);
        UiShots.act(mc -> showing(1,"hums"),13);
        UiShots.step("dialogue_moving",mc -> {},1);
        UiShots.step("dialogue_stone",mc -> showing(2,"pulling"),12);
        for(int i=5;i>2;i--) {
            int left=i;
            UiShots.act(mc -> tell(mc,"message.hypercrown.gem.cooldown",left),10);
        }
        UiShots.step("dialogue_count",mc -> showing(3,"3"),2);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::speak),24);
        UiShots.step("dialogue_power",mc -> {},45);
        UiShots.step("dialogue_powers",mc -> {},170);
        UiShots.step("dialogue_powers_all",mc -> {},150);
        UiShots.step("dialogue_powers_last",mc -> {},300);
        UiShots.act(mc -> {
            if(!com.hooman.hypercrown.client.Dialogue.showing().isEmpty()) throw new IllegalStateException("Never faded");
            for(String key:new String[]{"stone.hum","stone.pull","found","tomorrow","fragments","restore.hold"}) tell(mc,"divine.wintersmp."+key);
            // The game's own action bar stays where it is, under the stack.
            UiShots.server(mc,p -> p.displayClientMessage(net.minecraft.network.chat.Component.translatable("block.minecraft.bed.no_sleep"),true));
        },48);
        UiShots.step("dialogue_many",mc -> {
            if(com.hooman.hypercrown.client.Dialogue.showing().size()>5) throw new IllegalStateException("Too many lines");
        },2);
        UiShots.act(mc -> {
            if(!mc.gui.getChat().getRecentChat().isEmpty()) throw new IllegalStateException("Said in chat too");
        },160);
        UiShots.act(mc -> {
            mc.options.guiScale().set(4);
            mc.resizeDisplay();
            tell(mc,"divine.wintersmp.stone.hum");
            tell(mc,"message.hypercrown.quest.complete","Reaper","Void Emerald","Netherite Hoe","Echo Shard");
        },40);
        UiShots.step("dialogue_small",mc -> {},2);
    }

    /** Away from the shrine: the Divine Powers leave, and are only glimpsed. Then the operators' shortcuts. */
    static void watch() {
        setup();
        UiShots.act(mc -> {
            mc.options.hideGui=true;
            UiShots.server(mc,DivineIntegration::begun);
        },60);
        look("watch_near",10);
        UiShots.act(mc -> {
            if(com.hooman.wintersmp.client.DivineWatch.position()!=null) throw new IllegalStateException("In two places at once");
            UiShots.server(mc,DivineIntegration::depart);
        },90);
        for(int hour:new int[]{1000,18000}) {
            UiShots.act(mc -> {
                if(com.hooman.wintersmp.client.DivinePowers.position()!=null) throw new IllegalStateException("The Divine Powers followed them");
                UiShots.server(mc,p -> p.serverLevel().setDayTime(hour));
                com.hooman.wintersmp.client.DivineWatch.soon();
            },80);
            look(hour==1000?"watch_day":"watch_night",1,0,com.hooman.wintersmp.client.DivineWatch::position);
            UiShots.act(mc -> {},130); // Looked at that long, they are gone.
            UiShots.act(mc -> {
                if(com.hooman.wintersmp.client.DivineWatch.position()!=null) throw new IllegalStateException("Still there after being looked at");
            },1);
        }
        UiShots.act(mc -> {
            mc.options.hideGui=false;
            mc.gui.getChat().clearMessages(false);
            UiShots.server(mc,DivineIntegration::hurry);
        },30);
        UiShots.step("command_awaken",mc -> {},200);
        UiShots.step("command_ceremony",mc -> UiShots.server(mc,p -> DivineIntegration.cue(p,END-60)),90);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::end),10);
        UiShots.step("command_end",mc -> {},4);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::hurryFresh),20);
    }

    static void plan() {
        int[] camera = new int[1];

        setup();
        UiShots.act(mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.getToasts().clear();
            mc.options.hideGui=true;
            UiShots.server(mc,DivineIntegration::court);
        },40);
        UiShots.step("ruin_front",mc -> {},4);
        view("ruin_side",-27,14,18,0,7,0);
        view("ruin_inside",0,2.7,11.5,0,8,-6);
        view("ruin_back",15,24,-24,0,6,0);
        view("ruin_book",1.6,-5.4,.6,0,-6.4,3);
        view("ruin_way_down",2.5,2.7,-12.5,0,.5,-8);
        view("ruin_below",0,-5.4,-4,0,-6.6,1);
        UiShots.act(mc -> {
            mc.options.hideGui=false;
            UiShots.server(mc,DivineIntegration::touch);
        },10);
        UiShots.step("ruin_stone",mc -> {},4);
        for(int i=0;i<5;i++) {
            int page=i;
            UiShots.step("ruin_page_"+(i+1),mc -> {
                var screen=new net.minecraft.client.gui.screens.inventory.BookViewScreen(
                        net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(DivineIntegration.book()));
                mc.setScreen(screen);
                screen.setPage(page);
            },6);
        }
        UiShots.act(mc -> {
            mc.setScreen(null);
            mc.options.hideGui=true;
        },4);
        UiShots.act(mc -> UiShots.server(mc,p->{
            p.serverLevel().setDayTime(18000);
            DivineIntegration.wake(p,true);
        }),15);
        view("ruin_awake",3,5,24,0,8,0);
        UiShots.act(mc -> UiShots.server(mc,p->{
            DivineIntegration.wake(p,false);
            p.serverLevel().setDayTime(1000);
        }),15);
        view("ruin_asleep_again",3,5,24,0,8,0);
        UiShots.act(mc -> {
            UiShots.server(mc,p -> p.setNoGravity(false));
            mc.options.hideGui=false;
            mc.gui.getChat().clearMessages(false);
        },4);
        UiShots.act(mc -> {
            mc.setScreen(null);
            UiShots.server(mc,DivineIntegration::enter);
        },110);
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
        UiShots.step("honored_held",mc -> {
            mc.player.getInventory().selected=0;
            mc.gui.getChat().clearMessages(false);
        },18);
        UiShots.step("honored_f5",mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT),14);
        UiShots.act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.getInventory().selected=4;
            mc.gui.getChat().clearMessages(false);
            UiShots.server(mc,DivineIntegration::aim);
        },90);
        UiShots.step("honored_sunline",mc -> net.minecraft.client.KeyMapping.click(
                com.hooman.hypercrown.client.ClientSetup.MOVE_1.getKey()),4);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkMoves),10);
        UiShots.step("honored_shield",mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            UiShots.server(mc,DivineIntegration::showShield);
        },22);
        UiShots.act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON),5);
        UiShots.step("honored_book",mc -> read(mc,5,1),12);
        UiShots.step("honored_book_2",mc -> read(mc,5,2),12);
        UiShots.act(mc -> mc.setScreen(null),6);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testReturn),65);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testRestore),126);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkRestore),6);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::testBed),65);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkBed),6);
        UiShots.step("honored_survived",mc -> {
            mc.gui.getChat().clearMessages(false);
            UiShots.server(mc,DivineIntegration::survive);
        },20);
        UiShots.step("honored_keepsake",mc -> UiShots.server(mc,DivineIntegration::keepsake),14);
        UiShots.act(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,1,0,
                net.minecraft.world.inventory.ClickType.PICKUP,mc.player),12);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::checkKept),6);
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

    /** The ruin as a new world makes it, on real land: run with -PuiShotsOnly=ruin -PuiShotsSeed=n. */
    static void land() {
        String seed="ruin_"+System.getProperty("hypercrown.uiShotsSeed","flat")+"_";
        UiShots.act(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.options.hideGui=true;
            UiShots.server(mc,p -> {
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying=true;
                p.onUpdateAbilities();
                p.serverLevel().setDayTime(3000);
                var s=p.serverLevel().getSharedSpawnPos();
                com.hooman.wintersmp.WinterSmp.LOGGER.info("Altar {}, spawn {}, player {}",
                        WeaponQuestData.get(p.server).altar(),s,p.blockPosition());
                p.connection.teleport(s.getX()+.5,s.getY(),s.getZ()+.5,180,-8);
            });
        },100);
        UiShots.step(seed+"spawn",mc -> {},10);
        far(seed+"front",12,16,40);
        far(seed+"side",-44,22,14);
        far(seed+"back",20,34,-38);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::mace),500);
        UiShots.act(mc -> UiShots.server(mc,DivineIntegration::overlook),160);
        UiShots.step("land_shrine",mc -> mc.options.hideGui=true,4);
    }

    private static void far(String name,double x,double y,double z) {
        UiShots.step(name,mc -> UiShots.server(mc,p->DivineIntegration.look(p,x,y,z,0,5,0)),50);
    }

    private static void view(String name,double x,double y,double z,double tx,double ty,double tz) {
        UiShots.step(name,mc -> UiShots.server(mc,p->DivineIntegration.look(p,x,y,z,tx,ty,tz)),20);
    }
}
