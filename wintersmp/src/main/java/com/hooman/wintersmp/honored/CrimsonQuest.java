package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.DivineFx;
import com.hooman.wintersmp.team.Teams;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The developing stone lives in world data, so copying or trading an ingredient cannot skip a stage. */
@EventBusSubscriber(modid=WinterSmp.MODID)
final class CrimsonQuest {
    static final int REQUIRED=3;
    enum Stage { SHARD, BLOOD, BIND, STAR }
    static final class Work {
        Stage stage=Stage.SHARD;
        final Set<UUID> kills=new HashSet<>();
        boolean credit(UUID victim) {
            if(stage!=Stage.BLOOD || !kills.add(victim)) return false;
            if(kills.size()>=REQUIRED) stage=Stage.BIND;
            return true;
        }
    }
    private final Map<UUID,Work> work=new HashMap<>();
    Work progress(UUID id) { return work.get(id); }
    boolean join(UUID id) { return work.putIfAbsent(id,new Work())==null; }
    private boolean announced;
    private int visionEnd;
    private final Set<UUID> pending=new HashSet<>();

    void afterVision(net.minecraft.server.MinecraftServer server) {
        if(pending.isEmpty() || server.getTickCount()<visionEnd) return;
        for(var id:pending) {
            var p=server.getPlayerList().getPlayer(id);
            if(p!=null) introduction(p);
        }
        pending.clear();
    }

    void finish() { work.clear(); pending.clear(); visionEnd=0; }
    void reset() { finish(); announced=false; }

    void save(CompoundTag tag) {
        tag.putBoolean("mocked",announced);
        var list=new ListTag();
        work.forEach((id,w)->{
            var entry=new CompoundTag();
            entry.putUUID("id",id);
            entry.putString("stage",w.stage.name());
            var kills=new ListTag();
            for(var victim:w.kills) kills.add(NbtUtils.createUUID(victim));
            entry.put("kills",kills);
            list.add(entry);
        });
        tag.put("crimsonWork",list);
    }

    void load(CompoundTag tag) {
        announced=tag.getBoolean("mocked");
        for(var raw:tag.getList("crimsonWork",Tag.TAG_COMPOUND)) {
            var entry=(CompoundTag)raw;
            var w=new Work();
            w.stage=Stage.valueOf(entry.getString("stage"));
            for(var id:entry.getList("kills",Tag.TAG_INT_ARRAY)) w.kills.add(NbtUtils.loadUUID(id));
            work.put(entry.getUUID("id"),w);
        }
    }

    private static void tell(ServerPlayer p,String text) {
        p.sendSystemMessage(Component.literal("Aratix  ◆  ").withColor(0xff3559)
                .append(Component.literal(text).withColor(0xffdce1)));
    }
    private static boolean canForge(ServerPlayer p) {
        return p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && Aratix.eligible(p)
                && !DivineRules.locked(p) && !(p instanceof FakePlayer);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void chat(ServerChatEvent event) {
        if(!event.getRawText().strip().equalsIgnoreCase("mock aratix")) return;
        event.setCanceled(true);
        var p=event.getPlayer();
        var a=Aratix.get(p.server);
        if(a.seal!=null) { a.quest.show(p); return; }
        if(!canForge(p)) {
            tell(p,"Enter Survival without the Crown or Divinitas.");
            return;
        }
        if(!a.quest.announced) {
            a.quest.announced=true;
            a.quest.visionEnd=p.server.getTickCount()+DivineFx.VISION_TICKS;
            PacketDistributor.sendToAllPlayers(new DivineFx(0,DivineFx.MOCK,Vec3.ZERO,Vec3.ZERO,0));
        }
        boolean joined=a.quest.join(p.getUUID());
        if(joined) a.setDirty();
        if(p.server.getTickCount()<a.quest.visionEnd) a.quest.pending.add(p.getUUID());
        else if(joined) a.quest.introduction(p);
        else a.quest.show(p);
    }

    private void introduction(ServerPlayer p) {
        tell(p,"Only the first completed stone will awaken. Offerings are consumed. Use /aratix quest for progress.");
        show(p);
    }

    void show(ServerPlayer p) {
        if(Aratix.get(p.server).seal!=null) { tell(p,"The only stone has already been forged."); return; }
        var w=work.get(p.getUUID());
        if(w==null) { tell(p,"Type mock aratix in chat to answer the Crown."); return; }
        var altar=WeaponQuestData.get(p.server).altar();
        String location=altar==null?"":" ("+altar.toShortString()+")";
        String forge="Sneak and right-click the Forging Altar"+location+" with ";
        tell(p,switch(w.stage) {
            case SHARD -> "I · Cut the stone. "+forge+"an Amethyst Shard in your main hand and 8 Redstone Dust in your offhand.";
            case BLOOD -> "II · Blood price. Defeat distinct enemy players in Survival. "+w.kills.size()+" / "+REQUIRED;
            case BIND -> "III · Bind the core. "+forge+"2 Netherite Scrap in your main hand and a Ghast Tear in your offhand.";
            case STAR -> "IV · Ignite the stone. "+forge+"a Nether Star in your main hand. Keep two inventory slots empty.";
        });
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fallen(LivingDeathEvent e) {
        if(e.isCanceled() || !(e.getEntity() instanceof ServerPlayer victim) || victim instanceof FakePlayer
                || !(e.getSource().getEntity() instanceof ServerPlayer p) || p==victim
                || victim.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL
                || !canForge(p) || !p.server.isPvpAllowed() || !p.canHarmPlayer(victim)
                || p.isAlliedTo(victim) || Teams.sameTeam(p,victim)) return;
        var a=Aratix.get(p.server);
        var w=a.quest.progress(p.getUUID());
        if(w!=null && w.credit(victim.getUUID())) {
            a.setDirty();
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT,SoundSource.PLAYERS,.7f,1.2f);
            a.quest.show(p);
        }
    }

    static boolean interact(ServerPlayer p,BlockPos pos) {
        if(!p.isShiftKeyDown() || !pos.equals(WeaponQuestData.get(p.server).altar())) return false;
        var a=Aratix.get(p.server);
        var w=a.quest.progress(p.getUUID());
        var main=p.getMainHandItem();
        if(w==null || !(main.is(Items.AMETHYST_SHARD) || main.is(Items.NETHERITE_SCRAP)
                || main.is(Items.NETHER_STAR))) return false;
        if(!canForge(p) || !pos.closerThan(p.blockPosition(),5)
                || !(p.serverLevel().getBlockEntity(pos) instanceof ForgingAltarBlockEntity be) || be.busy()) {
            tell(p,"The altar cannot answer you now.");
            return true;
        }
        if(!forge(p,a,w)) { a.quest.show(p); return true; }
        boolean done=a.seal!=null;
        var world=p.serverLevel();
        world.playSound(null,pos,done?SoundEvents.WARDEN_SONIC_BOOM:SoundEvents.ANVIL_USE,
                SoundSource.PLAYERS,.8f,done?1.2f:.8f);
        world.sendParticles(ParticleTypes.CRIMSON_SPORE,pos.getX()+.5,pos.getY()+1.3,pos.getZ()+.5,55,.5,.45,.5,.05);
        if(done) {
            var at=Vec3.atCenterOf(pos).add(0,.75,0);
            DivineFx.send(p,DivineFx.SPLASH,at,at);
            tell(p,"Aratix answers. Carry the gem and right-click your Crimson Reliquary.");
        } else a.quest.show(p);
        return true;
    }

    static boolean forge(ServerPlayer p,Aratix a,Work w) {
        if(a.seal!=null) return false;
        var main=p.getMainHandItem();
        var off=p.getOffhandItem();
        switch(w.stage) {
            case SHARD -> {
                if(!main.is(Items.AMETHYST_SHARD) || !off.is(Items.REDSTONE) || off.getCount()<8) return false;
                main.shrink(1);
                off.shrink(8);
                w.stage=Stage.BLOOD;
            }
            case BLOOD -> { return false; }
            case BIND -> {
                if(!main.is(Items.NETHERITE_SCRAP) || main.getCount()<2 || !off.is(Items.GHAST_TEAR)) return false;
                main.shrink(2);
                off.shrink(1);
                w.stage=Stage.STAR;
            }
            case STAR -> {
                if(!main.is(Items.NETHER_STAR) || !a.issue(p)) return false;
                main.shrink(1);
            }
        }
        a.setDirty();
        p.getInventory().setChanged();
        return true;
    }
}
