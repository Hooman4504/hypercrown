package com.hooman.wintersmp.auction;

import com.hooman.wintersmp.*;
import com.hooman.wintersmp.honored.DivineRules;
import com.hooman.wintersmp.team.*;
import com.hooman.wintersmp.network.CrownRemark;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import java.util.*;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class CourtSession {
    private static CourtSession current;
    private static final String RETURN="winterCourtReturn", PROP="winterCourtActor";
    private static final int GOLD=0xffd36b;
    private final MinecraftServer server;
    private final BlockPos floor;
    private final CourtDraft draft;
    private final UUID host;
    private final boolean demo;
    private final Set<UUID> guests=new HashSet<>();
    private final Map<UUID,ArmorStand> actors=new HashMap<>();
    private final ServerBossEvent bar=new ServerBossEvent(Component.empty(),BossEvent.BossBarColor.YELLOW,BossEvent.BossBarOverlay.PROGRESS);
    private final WorldBorder fence=new WorldBorder();
    private enum Stage { VOTE, BREAK, WALK, BIDS }
    private Stage stage;
    private int timer,duration,delay,turn;
    private UUID rival;
    private String result="";
    private static final String[] TEST={"Frostbyte","Kestrel","Tallow","Spruce","Quartz","Corvid","Moonwick","Ashgrove"};

    private CourtSession(MinecraftServer server,BlockPos floor,Map<UUID,String> names,UUID host) {
        this.server=server;
        this.floor=floor;
        this.host=host;
        demo=host!=null;
        if(demo) {
            rival=UUID.randomUUID();
            names.put(rival,"Glacier");
            for(String name:TEST) names.put(UUID.randomUUID(),name);
        }
        draft=new CourtDraft(names);
        fence.setCenter(floor.getX()+.5,floor.getZ()+.5);
        fence.setSize(42);
        fence.setWarningBlocks(0);
    }

    public static boolean active() { return current!=null; }
    static boolean rehearsing() { return current!=null && current.demo; }
    static boolean attending(ServerPlayer p) { return current==null || current.guests.contains(p.getUUID()); }
    static Vec3 wisp(Vec3 fallback) {
        return current==null?fallback:Vec3.atCenterOf(current.floor).add(0,4,-6);
    }
    private static Component text(String line) { return Component.literal(line).withColor(GOLD); }
    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !DivineRules.independent(p.server,p.getUUID());
    }
    public static Component start(MinecraftServer server,ServerPlayer practiceHost) {
        WinterData data=WinterData.get(server);
        if(Auction.isOpen() || data.crownHandoff>0) return text("An auction or handout is already running.");
        if(practiceHost==null && (data.courtCompleted || data.teams.values().stream().anyMatch(t->!t.members.isEmpty() || t.leader!=null)
                || !data.picks.isEmpty() || data.crownHandoff==0))
            return text("This world already has a roster or issued starters. Use /winter auction practice for a separate rehearsal.");
        var names=new LinkedHashMap<UUID,String>();
        for(var p:server.getPlayerList().getPlayers()) if(eligible(p) && (practiceHost==null || practiceHost==p))
            names.put(p.getUUID(),p.getGameProfile().getName());
        if(names.size()<(practiceHost==null?3:1)) return text("Bring at least three players, or use /winter auction practice as a non-spectator.");
        var world=server.overworld();
        BlockPos floor=world.getSharedSpawnPos().above(56);
        SkyCourt court=new SkyCourt(floor);
        if(!court.clear(world)) return text("The sky above spawn isn't clear for the court. No blocks were changed.");
        var s=new CourtSession(server,floor,names,practiceHost==null?null:practiceHost.getUUID());
        current=s;
        data.courtFloor=floor;
        data.setDirty();
        court.place(world);
        for(var p:server.getPlayerList().getPlayers()) if(names.containsKey(p.getUUID())) s.enter(p);
        s.phase(Stage.VOTE,900);
        if(s.demo) {
            s.spawnActors();
            s.draft.names.keySet().stream().filter(id->!id.equals(s.host)).forEach(id->s.draft.vote(id,s.host));
            s.say("Practice only. The stand-ins voted for you. Vote for your rival.");
        } else s.say("Vote for a captain. The two highest totals win. Ties are drawn at random.");
        for(var p:s.bar.getPlayers()) s.ballot(p);
        return null;
    }

    private void phase(Stage value,int ticks) { stage=value; timer=duration=ticks; }
    private void say(String line) { for(var p:bar.getPlayers()) p.sendSystemMessage(text(line)); }
    private void chime(float pitch) {
        for(var p:bar.getPlayers()) p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.PLAYERS,.8f,pitch);
    }
    private void move(ServerPlayer p,double x,double z) {
        p.stopRiding();
        p.teleportTo(server.overworld(),floor.getX()+.5+x,floor.getY()+1,floor.getZ()+.5+z,
                (float)Math.toDegrees(Math.atan2(x,-z)),5);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
    }

    private void seat(ServerPlayer p) {
        var team=draft.roster.ledBy(p.getUUID());
        if(team!=null) move(p,team.id==TeamId.RED?-8:8,0);
        else move(p,Math.floorMod(p.getUUID().hashCode(),7)-3,8);
    }
    private void enter(ServerPlayer p) {
        guests.add(p.getUUID());
        p.getPersistentData().putBoolean(RETURN,true);
        seat(p);
        bar.addPlayer(p);
        p.connection.send(new ClientboundInitializeBorderPacket(fence));
    }
    private static void leave(ServerPlayer p) {
        var world=p.server.overworld();
        BlockPos at=world.getSharedSpawnPos();
        for(var pos:BlockPos.spiralAround(at,9,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)) {
            if(world.isEmptyBlock(pos) && world.isEmptyBlock(pos.above()) && world.getBlockState(pos.below()).isFaceSturdy(world,pos.below(),net.minecraft.core.Direction.UP)) {
                at=pos.immutable(); break;
            }
        }
        p.teleportTo(world,at.getX()+.5,at.getY(),at.getZ()+.5,180,0);
        p.fallDistance=0;
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.send(new ClientboundInitializeBorderPacket(world.getWorldBorder()));
        p.getPersistentData().remove(RETURN);
    }

    private void ballot(ServerPlayer p) {
        if(!draft.names.containsKey(p.getUUID())) { p.sendSystemMessage(text("You’ll join a team when the auction ends.")); return; }
        var list=Component.literal("Vote   ");
        draft.names.forEach((id,name)->{
            if(!id.equals(p.getUUID())) list.append(Component.literal("["+name+"] ").withStyle(style->style.withColor(0x80ddff)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/auction vote "+name))));
        });
        p.sendSystemMessage(list);
    }

    public static Component vote(ServerPlayer p,String name) {
        var s=current;
        if(s==null || s.stage!=Stage.VOTE) return text("Voting is closed.");
        UUID candidate=s.draft.names.entrySet().stream().filter(e->e.getValue().equalsIgnoreCase(name))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if(p.getUUID().equals(candidate)) return text("You cannot vote for yourself.");
        var online=candidate==null?null:s.server.getPlayerList().getPlayer(candidate);
        if(candidate==null || !eligible(p) || !s.demo && (online==null || !eligible(online))
                || !s.draft.vote(p.getUUID(),candidate)) return text("Only online starting players can vote or stand.");
        p.sendSystemMessage(text("Vote recorded for "+s.draft.names.get(candidate)+"."));
        return null;
    }

    public static void status(ServerPlayer p) {
        var s=current;
        if(s==null || !s.guests.contains(p.getUUID())) { p.sendSystemMessage(text("No court session for you right now.")); return; }
        if(s.stage==Stage.VOTE) s.ballot(p);
        else {
            p.sendSystemMessage(s.bar.getName());
            for(var t:s.draft.roster.teams.values()) {
                var line=Component.literal(t.name+"   $"+t.budget+"   "+t.leaderName).withStyle(t.color);
                for(var pick:s.draft.roster.picks.values()) if(pick.team==t.id) line.append(", "+pick.name);
                p.sendSystemMessage(line);
            }
        }
    }

    private void elect(UUID red,UUID blue) {
        draft.elect(red,blue);
        if(demo) {
            var bot=actors.get(blue);
            if(!rival.equals(blue)) {
                var old=actors.get(rival);
                old.moveTo(bot.getX(),bot.getY(),bot.getZ(),180,0);
                old.setCustomNameVisible(false);
                old.setItemSlot(EquipmentSlot.CHEST,Items.IRON_CHESTPLATE.getDefaultInstance());
            }
            rival=blue;
            bot.moveTo(floor.getX()+8.5,floor.getY()+1,floor.getZ()+.5,90,0);
            bot.setCustomNameVisible(true);
            bot.setItemSlot(EquipmentSlot.CHEST,Items.DIAMOND_CHESTPLATE.getDefaultInstance());
        }
        for(var p:bar.getPlayers()) seat(p);
        result="Red: "+draft.names.get(red)+"    Blue: "+draft.names.get(blue);
        say(result+"    $1,000 each");
        say("Walk to the gold star when called. Captains can use /bid <amount> or right-click gold for the minimum, emerald for $50 more.");
        phase(Stage.BREAK,demo?65:140);
        chime(1.2f);
        var line=new CrownRemark("Two captains. Let’s see who picks better.");
        for(var p:bar.getPlayers()) line.send(p);
    }

    public static Component bid(ServerPlayer p,int amount) {
        var s=current;
        if(s==null || s.stage!=Stage.BIDS || !s.guests.contains(p.getUUID())) return text("Bidding hasn't opened for this player.");
        return s.place(p.getUUID(),amount);
    }
    private Component place(UUID id,int amount) {
        Component error=draft.bid(id,amount,demo);
        if(error==null) {
            delay=26;
            chime(1.5f);
            say(draft.names.get(id)+" bids $"+amount+" for "+draft.lot.name+".");
        }
        return error;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void pad(PlayerInteractEvent.RightClickBlock e) {
        var s=current;
        if(s==null || !(e.getEntity() instanceof ServerPlayer p) || !s.guests.contains(p.getUUID())) return;
        var delta=e.getPos().subtract(s.floor);
        if(Math.abs(delta.getX())!=6 || delta.getY()!=1 || (delta.getZ()!=0 && delta.getZ()!=2)) return;
        e.setCanceled(true);
        if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || s.stage!=Stage.BIDS) return;
        var t=s.draft.roster.ledBy(p.getUUID());
        if(t==null || (delta.getX()<0)!=(t.id==TeamId.RED)) return;
        int min=Auction.minimumBid(s.draft.lot);
        var error=bid(p,min+(delta.getZ()==2?50:0));
        if(error!=null) p.displayClientMessage(error,true);
    }

    private void spawnActors() {
        int index=0;
        for(var e:draft.names.entrySet()) if(!e.getKey().equals(host)) {
            var actor=new ArmorStand(server.overworld(),floor.getX()+.5,floor.getY()+1,floor.getZ()+.5);
            actor.setCustomName(text(e.getValue()));
            actor.setCustomNameVisible(rival.equals(e.getKey()));
            actor.setInvulnerable(true);
            actor.setSilent(true);
            actor.setNoGravity(true);
            actor.addTag(PROP);
            actor.setItemSlot(EquipmentSlot.HEAD,Items.PLAYER_HEAD.getDefaultInstance());
            actor.setItemSlot(EquipmentSlot.CHEST,(rival.equals(e.getKey())?Items.DIAMOND_CHESTPLATE:Items.IRON_CHESTPLATE).getDefaultInstance());
            actor.setItemSlot(EquipmentSlot.LEGS,Items.CHAINMAIL_LEGGINGS.getDefaultInstance());
            actor.setItemSlot(EquipmentSlot.FEET,Items.IRON_BOOTS.getDefaultInstance());
            if(rival.equals(e.getKey())) actor.moveTo(floor.getX()+8.5,floor.getY()+1,floor.getZ()+.5,90,0);
            else actor.moveTo(floor.getX()-3+index++,floor.getY()+1,floor.getZ()+5.5,180,0);
            actors.put(e.getKey(),actor);
            server.overworld().addFreshEntity(actor);
        }
    }

    private void show(String label,int left) {
        bar.setName(text(label));
        bar.setProgress(Math.clamp(left/(float)duration,0f,1f));
    }

    private void walk() {
        var next=draft.next();
        if(next==null) { finish(true); return; }
        phase(Stage.WALK,demo?54:300);
        if(demo) actors.get(next).setCustomNameVisible(true);
        say(draft.names.get(next)+", step onto the gold star.");
        chime(.8f);
    }

    private void openBids() {
        draft.call(demo);
        phase(Stage.BIDS,draft.ticksLeft());
        delay=32;
        say(draft.lot.name+"   Opening bid $50");
        chime(1.1f);
    }

    private void sell() {
        var id=draft.lot.player;
        var sold=draft.settle();
        result=sold.name+" joins "+draft.roster.team(sold.team).name+(sold.price==0?"   No bids":"   $"+sold.price);
        say(result);
        chime(1.9f);
        var line=CrownRemark.sale(sold.name,sold.price,turn++);
        for(var viewer:bar.getPlayers()) {
            viewer.displayClientMessage(Component.empty(),true);
            line.send(viewer);
        }
        var p=server.getPlayerList().getPlayer(id);
        int side=sold.team==TeamId.RED?-1:1;
        if(p!=null) move(p,side*5,4);
        var actor=actors.get(id);
        if(actor!=null) actor.setCustomNameVisible(false);
        if(actor!=null) actor.moveTo(floor.getX()+.5+side*(3+Auction.drafted(draft.roster,sold.team)),floor.getY()+1,floor.getZ()-4.5,0,0);
        phase(Stage.BREAK,65);
    }

    private void tick() {
        if(demo && server.getPlayerList().getPlayer(host)==null) { finish(false); return; }
        for(var p:bar.getPlayers()) {
            double dx=p.getX()-floor.getX()-.5,dz=p.getZ()-floor.getZ()-.5;
            if(p.isAlive() && (p.serverLevel()!=server.overworld() || dx*dx+dz*dz>15*15 || p.getY()<floor.getY() || p.getY()>floor.getY()+17)) {
                seat(p);
                p.connection.send(new ClientboundInitializeBorderPacket(fence));
            }
        }
        if(stage!=Stage.VOTE && !demo) {
            for(var t:draft.roster.teams.values()) if(server.getPlayerList().getPlayer(t.leader)==null) {
                show("Paused   Waiting for "+t.leaderName,timer);
                return;
            }
        }
        timer--;
        switch(stage) {
            case VOTE -> {
                show("Vote for captains   /auction vote <name>   "+draft.ballots.size()+"/"+draft.names.size()+"   "+(timer+19)/20+"s",timer);
                if(timer<=0 || draft.ballots.size()==draft.names.size() && timer<840) {
                    var online=new HashSet<UUID>();
                    for(var p:bar.getPlayers()) if(eligible(p)) online.add(p.getUUID());
                    if(demo) online.addAll(actors.keySet());
                    var elected=draft.leaders(online);
                    if(elected.size()==2) elect(elected.get(0),elected.get(1));
                    else if(timer<=0) {
                        say("Two online candidates need votes. Use /auction to change your vote.");
                        phase(Stage.VOTE,400);
                    }
                }
            }
            case BREAK -> {
                show(result,timer);
                if(timer<=0) walk();
            }
            case WALK -> {
                var id=draft.next();
                show(draft.names.get(id)+"   Walk to the gold star   "+(timer+19)/20+"s",timer);
                var center=Vec3.atBottomCenterOf(floor.above());
                var p=server.getPlayerList().getPlayer(id);
                var actor=actors.get(id);
                if(actor!=null) {
                    var v=actor.position().lerp(center,1./Math.max(1,timer+1));
                    actor.moveTo(v.x,v.y,v.z,180,0);
                }
                if(timer%5==0) server.overworld().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        center.x,center.y+.1,center.z,5,.6,.12,.6,.03);
                if(p!=null && p.position().distanceToSqr(center)<3) openBids();
                else if(timer<=0 || p==null && actor==null) {
                    if(p!=null) move(p,0,0);
                    openBids();
                }
            }
            case BIDS -> {
                var lot=draft.lot;
                if(demo && --delay==0 && lot.bidder!=TeamId.BLUE && Auction.minimumBid(lot)<=110+Math.floorMod(lot.player.hashCode(),100))
                    place(rival,Auction.minimumBid(lot));
                String price=lot.bidder==null?"Open $50":draft.roster.team(lot.bidder).name+" $"+lot.bid;
                int seconds=(lot.ticksLeft+19)/20;
                String clock=seconds/60+":"+(seconds%60<10?"0":"")+seconds%60;
                show(lot.name+"   "+price+"   "+clock,lot.ticksLeft);
                if(lot.ticksLeft<=100 && lot.ticksLeft%20==0) chime(1f);
                if(lot.ticksLeft%20==0) for(var p:bar.getPlayers()) {
                    var t=draft.roster.ledBy(p.getUUID());
                    String hint=t==null?"":lot.bidder==t.id?"   Leading":"   Min $"+Auction.minimumBid(lot)+" / Max $"+Auction.maxBid(draft.roster,t.id,lot.player);
                    p.displayClientMessage(Component.literal("Red $"+draft.budget(TeamId.RED)+"     Blue $"+draft.budget(TeamId.BLUE)+hint),true);
                }
                if(--lot.ticksLeft<=0) sell();
            }
        }
    }

    public static Component advance() {
        var s=current;
        if(s==null) return text("No active court.");
        if(s.stage==Stage.BIDS) s.sell();
        else if(s.stage==Stage.VOTE) return text("Wait for the vote.");
        else s.timer=1;
        return null;
    }

    public static Component cancel() {
        if(current==null) return text("No active court.");
        current.finish(false);
        return null;
    }

    private void commit() {
        var live=WinterData.get(server);
        for(var team:draft.roster.teams.values()) {
            Teams.lead(server,team.leader,team.leaderName,team.id);
            live.team(team.id).budget=team.budget;
        }
        draft.roster.picks.forEach((id,pick)->{
            live.picks.put(id,pick);
            Teams.assign(server,id,pick.name,pick.team);
            if(server.getPlayerList().getPlayer(id)==null) live.notices.put(id,pick);
        });
        live.courtCompleted=true;
        live.setDirty();
    }

    private void finish(boolean complete) {
        if(complete && !demo) commit();
        current=null;
        say(!complete?"Auction cancelled.":demo?"Practice complete. No changes saved.":"Draft complete. Returning to spawn.");
        for(var p:bar.getPlayers()) leave(p);
        bar.removeAllPlayers();
        actors.values().forEach(ArmorStand::discard);
        cleanup(server);
        if(complete && !demo) {
            for(var p:server.getPlayerList().getPlayers()) late(p);
            CrownHandoff.begin(server);
        }
    }

    private static void cleanup(MinecraftServer server) {
        var data=WinterData.get(server);
        if(data.courtFloor==null) return;
        new SkyCourt(data.courtFloor).remove(server.overworld());
        data.courtFloor=null;
        data.setDirty();
    }

    private static void late(ServerPlayer p) {
        var data=WinterData.get(p.server);
        if(!data.courtCompleted || !eligible(p) || data.teamOf(p.getUUID())!=null || data.picks.containsKey(p.getUUID())) return;
        var id=CourtDraft.lateTeam(data.team(TeamId.RED).members.size(),data.team(TeamId.BLUE).members.size(),p.getRandom().nextBoolean());
        Teams.assign(p.server,p.getUUID(),p.getGameProfile().getName(),id);
        p.sendSystemMessage(text("You joined "+data.team(id).name+"."));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if(!(e.getEntity() instanceof ServerPlayer p)) return;
        if(current!=null && (!current.demo || p.getUUID().equals(current.host)) && eligible(p)) {
            current.enter(p);
            status(p);
        } else {
            if(p.getPersistentData().getBoolean(RETURN)) leave(p);
            late(p);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if(current!=null && e.getEntity() instanceof ServerPlayer p) current.bar.removePlayer(p);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void hurt(LivingIncomingDamageEvent e) {
        if(e.getEntity().getTags().contains(PROP)) { e.setCanceled(true); return; }
        if(current!=null && e.getEntity() instanceof ServerPlayer p && current.guests.contains(p.getUUID())
                && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void actorUse(PlayerInteractEvent.EntityInteract e) {
        if(e.getTarget().getTags().contains(PROP)) e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void actorUseAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if(e.getTarget().getTags().contains(PROP)) e.setCanceled(true);
    }
    @SubscribeEvent public static void loaded(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if(!e.getLevel().isClientSide() && e.getEntity() instanceof ArmorStand stand && stand.getTags().contains(PROP)
                && (current==null || !current.actors.containsValue(stand))) e.setCanceled(true);
    }
    @SubscribeEvent public static void started(ServerStartedEvent e) { cleanup(e.getServer()); }
    @SubscribeEvent public static void stopping(ServerStoppingEvent e) { if(current!=null) current.finish(false); }
    static void tickCourt() { if(current!=null) current.tick(); }
}
