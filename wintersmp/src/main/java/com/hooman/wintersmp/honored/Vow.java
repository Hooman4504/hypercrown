package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.VowPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Giving up a gem. Dropped at the shrine it is only held there. It is given up when its owner, once asked, sneaks for
 * three seconds, whether or not the seven have all had their say, and goes back to them if they walk away, fight, leave or never answer.
 * Until then nothing has been spent. A world saved meanwhile has the gem down as owed to its owner.
 */
final class Vow {
    /** How far from the shrine its owner may go before it counts as walking away. */
    private static final double AWAY=8;

    final UUID owner;
    final ItemStack gem;
    final BlockPos shrine;
    private final Vec3 from, center;
    private int age, held, broken=-1;
    /** Sneaking counts only once they have been seen not to, after being asked: no one lets go by accident. */
    private boolean ready;

    private Vow(ServerPlayer p,ItemStack gem,BlockPos shrine) {
        owner=p.getUUID();
        this.gem=gem;
        this.shrine=shrine;
        center=Vec3.atCenterOf(shrine).add(0,2.1,0);
        var hand=p.getEyePosition().add(0,-.3,0);
        from=center.subtract(hand).horizontalDistance()<.8?hand.subtract(Vec3.directionFromRotation(0,p.getYRot()).scale(1.2)):hand;
    }

    boolean broken() { return broken>=0; }
    static boolean by(ServerPlayer p,DivineData d) { return d.vow!=null && d.vow.owner.equals(p.getUUID()); }

    private void send(ServerPlayer p,int stage) {
        VowPayload.send(p,stage,from,center,Item.getId(gem.getItem())<<2|GemQuality.of(gem).tier());
    }

    /** Takes a gem to be held. Null if done (the dropped item is spent), else why not. */
    static String begin(ServerPlayer p,DivineData d,ItemStack gem) {
        if(!Trials.near(p,d)) return "shrine";
        String error=Trials.refusal(p,d,gem);
        if(error!=null) return error;
        GemActivationHandler.cancel(p);
        d.vow=new Vow(p,gem.copy(),d.shrine);
        d.setDirty();
        d.vow.send(p,VowPayload.HELD);
        Guide.show(p,d);
        return null;
    }

    static String hold(ServerPlayer p,DivineData d) {
        var gem=p.getMainHandItem();
        String why=begin(p,d,gem);
        if(why==null) {
            p.getInventory().setItem(p.getInventory().selected,ItemStack.EMPTY);
            p.getInventory().setChanged();
        }
        return why;
    }

    static void tick(MinecraftServer server,DivineData d) {
        if(d.vow==null) return;
        var p=server.getPlayerList().getPlayer(d.vow.owner);
        if(p==null) drop(d); else d.vow.tick(p,d);
    }

    void tick(ServerPlayer p,DivineData d) {
        if(broken()) {
            if(!d.quests.containsKey(owner)) { d.vow=null; return; } // Given up already.
            broken++;
            if(broken>=VowPayload.BOOK) finish(p,d);
            return;
        }
        age++;
        String why=stopped(p,d);
        if(why!=null) { giveBack(p,d,why); return; }
        if(age<VowPayload.ASKED) return;
        if(!p.isShiftKeyDown()) {
            ready=true;
            held=0;
        } else if(ready && ++held>=VowPayload.HOLD) {
            broken=0;
            Trials.start(p,d,gem);
            send(p,VowPayload.BROKEN);
            Guide.show(p,d);
        }
    }

    /** Why the gem can't be held any longer, or null. */
    private String stopped(ServerPlayer p,DivineData d) {
        if(!shrine.equals(d.shrine) || p.isSpectator() || p.level().dimension()!=Level.OVERWORLD
                || shrine.distToCenterSqr(p.position())>AWAY*AWAY || age>VowPayload.ASKED+VowPayload.PATIENCE) return "vow.kept";
        if(!p.isAlive() || Combat.inCombat(p) || Honored.hasCrown(p)) return "busy";
        if(!com.hooman.hypercrown.gem.GemDuplicates.verified(p.server,gem)) return "gem";
        if(!Trials.unclaimed(d)) return "closed";
        return Trials.hasMace(p)?null:"mace";
    }

    private void giveBack(ServerPlayer p,DivineData d,String why) {
        d.vow=null;
        d.setDirty();
        send(p,VowPayload.KEPT);
        if(!p.isAlive() || p.getInventory().getFreeSlot()<0 || !p.getInventory().add(gem.copy())) d.returns.put(owner,gem);
        Guide.warn(p); // They have heard it all: they aren't greeted again, and may drop it again at once.
        Guide.say(p,16,why);
        Guide.show(p,d);
    }

    /** They have spoken of the trials: the book falls to its owner, and they set the first. */
    private void finish(ServerPlayer p,DivineData d) {
        d.vow=null;
        var q=d.quests.get(owner);
        if(p.isAlive() && p.level().dimension()==Level.OVERWORLD && center.distanceToSqr(p.position())<12*12) TrialBook.drop(p,d,q,center);
        TrialBook.deliver(p,d,q); // Not there to catch it.
        Guide.say(p,24,"set.0","oath.3");
    }

    /** Its owner is leaving. */
    static void left(ServerPlayer p,DivineData d) {
        if(!by(p,d)) return;
        if(d.vow.broken()) d.vow=null; else d.vow.giveBack(p,d,"vow.kept");
    }

    /** Its owner is gone without a word: it waits for them. */
    private static void drop(DivineData d) {
        if(!d.vow.broken()) d.returns.put(d.vow.owner,d.vow.gem);
        d.vow=null;
        d.setDirty();
    }
}
