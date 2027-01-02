package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.combat.Combat;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import static com.hooman.wintersmp.honored.DivineData.*;
import static com.hooman.wintersmp.honored.Honored.*;

final class Trials {
    private Trials() {}

    static final Map<Item,Integer> CALL = Map.of(Items.AMETHYST_SHARD,16,Items.GOLD_INGOT,8,Items.ENDER_PEARL,4);
    static final Map<Item,Integer> WORLD = Map.of(Items.HEART_OF_THE_SEA,1,Items.BLAZE_ROD,8,Items.GHAST_TEAR,1,Items.DRAGON_BREATH,1);
    static final Map<Item,Integer> SACRIFICE = Map.of(Items.DIAMOND,16,Items.GOLD_INGOT,32,Items.EMERALD,16,
            Items.NETHERITE_INGOT,1,Items.GHAST_TEAR,4,Items.ECHO_SHARD,4);

    static boolean near(ServerPlayer p, DivineData d) {
        return p.level().dimension() == Level.OVERWORLD && d.shrine != null && d.shrine.closerThan(p.blockPosition(),5);
    }

    static boolean hasMace(ServerPlayer p) {
        return p.getInventory().items.stream().anyMatch(s -> !s.isEmpty() && s.getItem() instanceof MaceItem)
                || p.getOffhandItem().getItem() instanceof MaceItem;
    }

    static boolean discover(ServerPlayer p, DivineData d) {
        if (d.phase!=Phase.OPEN || d.quests.containsKey(p.getUUID()) || d.returns.containsKey(p.getUUID())
                || !p.isAlive() || p.isSpectator() || hasCrown(p) || !hasMace(p)) return false;
        var data=p.getPersistentData();
        String key=net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG;
        var saved=data.getCompound(key);
        int season=CrownWorldData.get(p.server).season();
        if(saved.contains("wintersmp:call") && saved.getInt("wintersmp:call")==season) return false;
        if(!QuestBooks.invite(p)) return false;
        saved.putInt("wintersmp:call",season);
        data.put(key,saved);
        return true;
    }

    static String begin(ServerPlayer p, DivineData d) {
        var gem=p.getMainHandItem();
        String why=refusal(p,d,gem);
        if(why!=null) return why;
        p.getInventory().setItem(p.getInventory().selected,ItemStack.EMPTY);
        start(p,d,gem);
        return null;
    }

    static boolean open(DivineData d) { return d.vow==null && unclaimed(d); }
    static boolean unclaimed(DivineData d) { return d.phase==Phase.OPEN; }

    static String refusal(ServerPlayer p,DivineData d,ItemStack gem) {
        if(d.vow!=null) return "busy";
        if (d.shrine == null) return "no_shrine";
        if (d.quests.containsKey(p.getUUID())) return "entered";
        if (d.phase != Phase.OPEN || d.returns.containsKey(p.getUUID())) return "closed";
        if (!p.isAlive() || p.isSpectator() || Combat.inCombat(p) || hasCrown(p)) return "busy";
        if (!hasMace(p)) return "mace";

        if (com.hooman.hypercrown.gem.GemQuality.broken(gem)) return "gem";
        if (!(gem.getItem() instanceof CatastropheGemItem) || !GemBinding.ownedBy(gem,p)
                || !GemDuplicates.verified(p.server,gem) || gem.getCount()!=1) return "gem";
        return null;
    }

    static void start(ServerPlayer p,DivineData d,ItemStack gem) {
        QuestBooks.retireInvitation(p);
        GemActivationHandler.cancel(p);
        Entry entry = new Entry(UUID.randomUUID(),gem.copy());
        d.season = CrownWorldData.get(p.server).season();
        entry.oathUntil=p.server.getTickCount()+495;
        // Retire this identity now. A saved creative copy must stay invalid even
        // while the only real gem is held outside Hypercrown's inventory audit.
        GemDuplicates.spend(p.server,gem);
        d.quests.put(p.getUUID(),entry);
        entry.offeringSlot=p.getInventory().selected;
        entry.revealAt=p.server.overworld().getGameTime()+com.hooman.wintersmp.network.DivineFx.OATH_REVEAL;

        p.getInventory().setChanged();
        d.setDirty();
        // The client only projects the gems. The server delivers the real token on impact.
        var eye=p.getEyePosition();
        var forward=net.minecraft.world.phys.Vec3.directionFromRotation(0,p.getYRot());
        var center=eye.add(forward.scale(2.6)).add(0,-.15,0);
        var hit=p.serverLevel().clip(new net.minecraft.world.level.ClipContext(eye,center,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
        if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)
            center=eye.lerp(hit.getLocation(),.76);
        if(Vow.by(p,d)) center=net.minecraft.world.phys.Vec3.atCenterOf(d.shrine).add(0,2.1,0);
        com.hooman.wintersmp.network.DivineFx.send(p,com.hooman.wintersmp.network.DivineFx.OATH,
                eye,center,(Item.getId(gem.getItem()) << 2) | com.hooman.hypercrown.gem.GemQuality.of(gem).tier());
    }

    static void reveal(ServerPlayer p,DivineData d,Entry q,long now) {
        if(q.revealAt==0 || now<q.revealAt) return;
        var inv=p.getInventory();
        int slot=inv.getItem(q.offeringSlot).isEmpty()?q.offeringSlot:inv.getFreeSlot();
        if(!inv.getItem(40).isEmpty()) {
            if(slot<0) return;
            inv.setItem(slot,inv.getItem(40));
        }
        inv.setItem(40,token(q));
        inv.setChanged();
        q.revealAt=0;
        q.pendingGem=false;
        d.setDirty();
    }

    static ItemStack mark(ItemStack stack, Entry q) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.putUUID("divineRun",q.run));
        return stack;
    }

    static ItemStack token(Entry q) {
        return mark(new ItemStack(WinterRegistries.DIVINITAS.get()),q);
    }

    static boolean belongs(ItemStack stack, Entry q) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return q != null && tag.hasUUID("divineRun") && q.run.equals(tag.getUUID("divineRun"));
    }

    static int gemSlot(Inventory inv, Entry q) {
        for (int i=0;i<inv.getContainerSize();i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof DivinityItem && belongs(s,q)) return i;
        }
        return -1;
    }

    static boolean explore(ServerPlayer p, DivineData d, Entry q) {
        if (q.trials != 1 || q.explored || d.shrine == null || p.level().dimension()!=Level.OVERWORLD) return false;
        double dx = p.getX()-d.shrine.getX()-.5, dz = p.getZ()-d.shrine.getZ()-.5;
        if (dx*dx+dz*dz < 4000000 || !p.serverLevel().structureManager().getStructureWithPieceAt(
                p.blockPosition(), holder -> true).isValid()) return false;
        q.explored = true;
        d.setDirty();
        return true;
    }

    /** Check the entire price before taking anything. Do not consume equipment or open container contents. */
    static boolean pay(Inventory inv, Map<Item,Integer> price) {
        for (var part : price.entrySet())
            if (inv.items.stream().filter(s -> s.is(part.getKey())).mapToInt(ItemStack::getCount).sum() < part.getValue()) return false;
        price.forEach((item,count) -> {
            int left = count;
            for (var s : inv.items) if (s.is(item)) {
                int n = Math.min(s.getCount(),left);
                s.shrink(n);
                left -= n;
                if (left == 0) break;
            }
        });
        inv.setChanged();
        return true;
    }

    static String offer(ServerPlayer p, DivineData d) {
        Entry q = d.quests.get(p.getUUID());
        if (q == null || d.phase != Phase.OPEN) return "closed";
        if (!near(p,d)) return "shrine";
        if (!p.isAlive() || p.isSpectator() || Combat.inCombat(p)) return "busy";
        Inventory inv = p.getInventory();
        if (q.revealAt!=0) return "oath_wait";
        if (gemSlot(inv,q) < 0) return "missing";
        if (q.trials == 2) return DivineArena.enter(p,d);
        if (q.trials == 1 && !q.explored) return "explore";
        if (q.trials == 4) {
            if (!(p.getMainHandItem().getItem() instanceof MaceItem)) return "mace";

            int count = 0;
            for (ItemStack s : inv.items) if (s.is(WinterRegistries.FRAGMENT.get()) && belongs(s,q)) count += s.getCount();
            if (count < 4) return "fragments";
            select(p,d,q);
            return null;
        } else {
            if (!pay(inv,switch (q.trials) { case 0 -> CALL; case 1 -> WORLD; default -> SACRIFICE; })) return "price";
        }
        complete(p,d,q);
        return null;
    }

    static void select(ServerPlayer p,DivineData d,Entry q) {
        for (ItemStack s : p.getInventory().items) if (s.is(WinterRegistries.FRAGMENT.get()) && belongs(s,q)) s.setCount(0);
        DivineArena.reset(p.server,d,true);
        d.previousHolder=null; d.returnOfferUntil=0;
        d.chosen = p.getUUID();
        d.phase = Phase.READY;
        d.packingUntil = System.currentTimeMillis() + 15*60_000L;
        broadcast(p.server,"blessed");
        d.quests.forEach((id,other) -> {
            if(id.equals(d.chosen)) return;
            var refund=other.original.copy();
            // Preserve every gameplay component. Stamp the refund once, before queuing it,
            // so a full inventory or reconnect can't produce a second valid identity.
            GemDuplicates.spend(p.server,refund);
            refund.remove(com.hooman.hypercrown.registry.ModRegistries.GEM_IDENTITY.get());
            GemDuplicates.stamp(p.server,refund);
            d.returns.put(id,refund);
        });
        d.quests.keySet().removeIf(id -> !id.equals(d.chosen));
        complete(p,d,q);
    }

    static void deliver(ServerPlayer p,Entry q,DivineData d) {
        if (q.owed<=0) return;
        ItemStack stack=mark(new ItemStack(WinterRegistries.FRAGMENT.get(),q.owed),q);
        if (p.getInventory().getFreeSlot()<0 && p.getInventory().getSlotWithRemainingSpace(stack)<0) return;
        if (p.getInventory().add(stack)) {
            q.owed=stack.getCount();
            d.setDirty();
        }
    }

    static void complete(ServerPlayer p, DivineData d, Entry q) {
        q.trials++;
        if (q.trials <= 4) q.owed++;
        deliver(p,q,d);
        d.setDirty();
        if(q.trials==5) Guide.say(p,10,"stage.5");
        else {
            String next=switch(q.trials) {
                case 1 -> "Enter a structure 2,000+ blocks from the shrine";
                case 2 -> "Return to the shrine ready for combat";
                case 3 -> "Check your trial book for the sacrifice";
                default -> "Bring your mace and four fragments to the shrine";
            };
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("Trial "+q.trials+"/5 complete · "+next).withColor(0xffd16b),true);
            p.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                    net.minecraft.sounds.SoundSource.PLAYERS,.65f,.85f+.15f*q.trials);
        }
    }
}
