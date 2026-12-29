package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.network.DivineFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

final class Restoration {
    private Restoration() {}
    private record Rite(UUID owner,BlockPos altar,ItemStack gem,int finish) {}
    private static final Map<MinecraftServer,Map<UUID,Rite>> rites=new WeakHashMap<>();
    private static final Map<MinecraftServer,Set<UUID>> returning=new WeakHashMap<>();

    static boolean fracture(ServerPlayer p,ItemStack gem) {
        if(!(gem.getItem() instanceof CatastropheGemItem) || !GemBinding.ownedBy(gem,p)
                || !GemQuality.of(gem).dormant() || GemQuality.broken(gem)
                || !GemDuplicates.verified(p.server,gem)) return false;
        CustomData.update(DataComponents.CUSTOM_DATA,gem,tag->tag.putBoolean("divineFracture",true));
        return true;
    }

    static void fallen(ServerPlayer victim) {
        var inv=victim.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) fracture(victim,inv.getItem(i));
        var world=com.hooman.hypercrown.data.CrownWorldData.get(victim.server);
        for(var gem:world.returningGems(victim.getUUID()))
            if(fracture(victim,gem)) world.markReturningChanged();
        if(victim.server.isHardcore()) return;
        returning.computeIfAbsent(victim.server,key->new HashSet<>()).add(victim.getUUID());
        // Vanilla requests the respawn, resolves the bed or fallback and processes normal drops.
        victim.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.IMMEDIATE_RESPAWN,1));
    }

    static void respawned(ServerPlayer p) {
        var victims=returning.get(p.server);
        if(victims==null || !victims.remove(p.getUUID())) return;
        boolean instant=p.serverLevel().getGameRules().getBoolean(GameRules.RULE_DO_IMMEDIATE_RESPAWN);
        p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.IMMEDIATE_RESPAWN,instant?1:0));
        PacketDistributor.sendToPlayer(p,new DivineFx(0,DivineFx.RETURN,Vec3.ZERO,Vec3.ZERO,0));
    }

    static boolean begin(ServerPlayer p,BlockPos pos) {
        var gem=p.getMainHandItem();
        if(!pos.equals(WeaponQuestData.get(p.server).altar()) || !p.isShiftKeyDown()
                || !GemQuality.broken(gem)) return false;
        if(!valid(p,pos,gem)) {
            p.sendSystemMessage(Component.literal("Hold your broken stone and carry a beacon in your offhand."));
            return true;
        }
        var active=rites.computeIfAbsent(p.server,key->new HashMap<>());
        if(active.putIfAbsent(p.getUUID(),new Rite(p.getUUID(),pos.immutable(),gem.copy(),p.server.getTickCount()+100))==null)
            p.sendSystemMessage(Component.literal("Stand by the altar for five seconds. Keep both offerings in hand."));
        return true;
    }

    private static boolean valid(ServerPlayer p,BlockPos pos,ItemStack original) {
        var gem=p.getMainHandItem();
        return p.isAlive() && !p.isSpectator() && p.serverLevel()==p.server.overworld()
                && pos.closerThan(p.blockPosition(),5) && pos.equals(WeaponQuestData.get(p.server).altar())
                && p.level().getBlockEntity(pos) instanceof com.hooman.hypercrown.block.ForgingAltarBlockEntity altar
                && !altar.busy() && p.getOffhandItem().is(Items.BEACON) && gem.getCount()==1
                && GemQuality.broken(gem) && GemBinding.ownedBy(gem,p)
                && GemDuplicates.verified(p.server,gem) && GemDuplicates.sameGem(gem,original);
    }

    static void tick(MinecraftServer server) {
        var active=rites.get(server);
        if(active==null) return;
        active.values().removeIf(rite->{
            var p=server.getPlayerList().getPlayer(rite.owner);
            if(p==null) return true;
            var pos=rite.altar;
            if(!valid(p,pos,rite.gem)) {
                p.sendSystemMessage(Component.literal("The ritual was interrupted. Your beacon is safe."));
                return true;
            }
            int left=rite.finish-server.getTickCount();
            double r=Math.max(0,left*.014);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD,pos.getX()+.5+r*Math.cos(left*.3),
                    pos.getY()+1.2,pos.getZ()+.5+r*Math.sin(left*.3),2,.04,.04,.04,.02);
            if(left>0) return false;
            var gem=p.getMainHandItem();
            CustomData.update(DataComponents.CUSTOM_DATA,gem,tag->tag.remove("divineFracture"));
            GemQuality.set(gem,GemQuality.PRISTINE);
            p.getOffhandItem().shrink(1);
            p.serverLevel().playSound(null,pos,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1,1);
            p.sendSystemMessage(Component.literal("The altar has restored your stone."));
            return true;
        });
    }
}
