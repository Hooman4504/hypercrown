package com.hooman.wintersmp.honored;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// The save owns the pair. Clients see ordinary dropped items but there is no
// server item for hoppers, fire, explosions or the despawn clock to consume.
final class FallenRelics {
    final ResourceKey<Level> level;
    final Vec3 pos;
    private int pickupDelay;

    static void release(ServerPlayer p, DivineData d) {
        if(d.phase!=DivineData.Phase.HUNT || !d.host(p.getUUID()) || !p.isAlive()
                || p.getY()<p.level().getMinBuildHeight()) return;
        drop(p,d);
        d.fallen.pickupDelay=40;
    }
    private final List<ItemEntity> images=new ArrayList<>();
    private final Set<ServerPlayer> viewers=new HashSet<>();

    FallenRelics(ResourceKey<Level> level,Vec3 pos) {
        this.level=level;
        this.pos=pos;
    }

    static void drop(ServerPlayer p,DivineData d) {
        if(d.fallen!=null) return;
        p.closeContainer();
        DivineKit.reclaim(d);
        d.fallen=new FallenRelics(p.level().dimension(),p.position());
        d.returnOfferUntil=0;
        d.clearMoves();
        d.samplePlay(0);
        Honored.reconcileGem(p,null,false);
        ReliquaryItem.reconcile(p,d,false);
        d.setDirty();
    }

    static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !Honored.hasCrown(p)
                && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer);
    }

    void tick(MinecraftServer server,DivineData d) {
        var world=server.getLevel(level);
        if(world==null || d.phase!=DivineData.Phase.HUNT) {
            clear(d);
            return;
        }
        var q=d.quests.get(d.chosen);
        if(images.isEmpty()) {
            images.add(new ItemEntity(world,pos.x-.25,pos.y+.25,pos.z,Trials.token(q)));
            if(d.vault!=null) images.add(new ItemEntity(world,pos.x+.25,pos.y+.25,pos.z,ReliquaryItem.key(q)));
            for(var item:images) {
                item.setNoGravity(true);
                item.setGlowingTag(true);
                item.setDeltaMovement(Vec3.ZERO);
            }
        }
        viewers.removeIf(p->{
            if(p.hasDisconnected() || p.level()!=world || p.distanceToSqr(pos)>64*64) {
                if(!p.hasDisconnected()) hide(p);
                return true;
            }
            return false;
        });
        if(pickupDelay>0) pickupDelay--;
        for(var p:world.players()) {
            if(p.distanceToSqr(pos)>64*64) continue;
            if(viewers.add(p)) for(var item:images) {
                p.connection.send(new ClientboundAddEntityPacket(item.getId(),item.getUUID(),item.getX(),item.getY(),
                        item.getZ(),0,0,item.getType(),0,Vec3.ZERO,0));
                var values=item.getEntityData().getNonDefaultValues();
                if(values!=null) p.connection.send(new ClientboundSetEntityDataPacket(item.getId(),values));
            }
            if(pickupDelay>0 || p.distanceToSqr(pos)>2.25 || !eligible(p)) continue;
            claim(p,d);
            return;
        }
    }

    void claim(ServerPlayer p,DivineData d) {
        if(d.fallen!=this) return;
        clear(d);
        if(p.getUUID().equals(d.chosen)) {
            d.quests.get(d.chosen).pendingGem=true;
            d.pendingKey=d.vault!=null;
            Honored.reconcile(p,d);
        } else Honored.transfer(p.server.getPlayerList().getPlayer(d.chosen),p,d);
    }

    private void hide(ServerPlayer p) {
        for(var item:images) p.connection.send(new ClientboundRemoveEntitiesPacket(item.getId()));
    }

    private void clear(DivineData d) {
        viewers.forEach(this::hide);
        d.fallen=null;
        d.setDirty();
    }

    void save(CompoundTag tag) {
        tag.putInt("pickupDelay",pickupDelay);
        tag.putString("fallenLevel",level.location().toString());
        tag.putDouble("fallenX",pos.x);
        tag.putDouble("fallenY",pos.y);
        tag.putDouble("fallenZ",pos.z);
    }

    static FallenRelics load(CompoundTag tag) {
        if(!tag.contains("fallenLevel")) return null;
        var pair=new FallenRelics(ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.parse(tag.getString("fallenLevel"))),
                new Vec3(tag.getDouble("fallenX"),tag.getDouble("fallenY"),tag.getDouble("fallenZ")));
        pair.pickupDelay=tag.getInt("pickupDelay");
        return pair;
    }
}
