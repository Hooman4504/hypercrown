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

    static final Map<Item,Integer> CALL = price(Items.AMETHYST_SHARD,16,Items.GOLD_INGOT,8,Items.ENDER_PEARL,4);
    static final Map<Item,Integer> WORLD = price(Items.HEART_OF_THE_SEA,1,Items.BLAZE_ROD,8,Items.GHAST_TEAR,1,Items.DRAGON_BREATH,1);
    static final Map<Item,Integer> SACRIFICE = price(Items.DIAMOND,16,Items.GOLD_INGOT,32,Items.EMERALD,16,
            Items.NETHERITE_INGOT,1,Items.GHAST_TEAR,4,Items.ECHO_SHARD,4);

    /** Items and how many, in the order given (the book lists them in it). */
    private static Map<Item,Integer> price(Object... parts) {
        var price = new java.util.LinkedHashMap<Item,Integer>();
        for (int i=0;i<parts.length;i+=2) price.put((Item)parts[i],(Integer)parts[i+1]);
        return java.util.Collections.unmodifiableMap(price);
    }

    /** Whether someone could start the trials now: they're on, and no one is on them. */
    static boolean open(DivineData d) { return unclaimed(d) && d.vow==null; }

    /** Whether no one is on them yet, though someone may be about to be. */
    static boolean unclaimed(DivineData d) {
        return com.hooman.wintersmp.WinterConfig.HONORED.get() && d.phase==Phase.OPEN && d.quests.isEmpty();
    }

    /** The real day, by the server's clock. */
    static long today() { return java.time.LocalDate.now().toEpochDay(); }

    static boolean rested(Entry q) {
        return !com.hooman.wintersmp.WinterConfig.ONE_TRIAL_A_DAY.get() || q.lastDay<0 || q.lastDay!=today();
    }

    /** For operators testing: whoever is on the trials needn't wait for tomorrow. Null if done, else why not. */
    static String skipWait(DivineData d) {
        if (d.quests.isEmpty() || d.phase!=Phase.OPEN) return "inactive_trials";
        if (d.quests.values().stream().allMatch(Trials::rested)) return "no_wait";
        d.quests.values().forEach(q -> q.lastDay=-1);
        d.setDirty();
        return null;
    }

    /** Whether a mace is on them (any mace, in the inventory or offhand). */
    static boolean carriesMace(ServerPlayer p) {
        return p.getOffhandItem().getItem() instanceof MaceItem || p.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof MaceItem);
    }

    /**
     * Takes a player off the trials (before the hunt), so someone else can start. Whoever gives up, or lets their time run
     * out, doesn't get their gem back: it was given for good. An operator freeing the place gives it back.
     */
    static boolean release(net.minecraft.server.MinecraftServer server, DivineData d, boolean giveBack) {
        if (d.phase==Phase.CEREMONY) cancel(server,d);
        if (d.phase!=Phase.OPEN && d.phase!=Phase.READY || d.quests.isEmpty()) return false;
        DivineArena.reset(server,d,true);
        if (giveBack) d.quests.forEach((id,q) -> refund(server,d,id,q));
        var left=Map.copyOf(d.quests);
        d.quests.clear();
        d.phase=Phase.OPEN;
        d.chosen=null;
        d.packingUntil=0;
        d.setDirty();
        for (UUID id : left.keySet()) {
            var p=server.getPlayerList().getPlayer(id);
            if (p!=null) {
                TrialBook.strip(p,left.get(id));
                p.sendSystemMessage(msg("released"),true);
                reconcile(p,d);
            }
        }
        return true;
    }

    static void refund(net.minecraft.server.MinecraftServer server, DivineData d, UUID id, Entry q) {
        if (q.original.isEmpty()) return;
        var refund=q.original.copy();
        // Preserve every gameplay component. Stamp the refund once, before queuing it,
        // so a full inventory or reconnect can't produce a second valid identity.
        GemDuplicates.spend(server,refund);
        refund.remove(com.hooman.hypercrown.registry.ModRegistries.GEM_IDENTITY.get());
        GemDuplicates.stamp(server,refund);
        d.returns.put(id,refund);
    }

    static boolean near(ServerPlayer p, DivineData d) {
        return p.level().dimension() == Level.OVERWORLD && d.shrine != null && d.shrine.closerThan(p.blockPosition(),5);
    }

    /** Why this player can't give up this gem to begin the trials, or null if they can. */
    static String refusal(ServerPlayer p, DivineData d, ItemStack gem) {
        if (d.shrine == null) return "no_shrine";
        if (d.quests.containsKey(p.getUUID())) return "entered";
        // One player at a time. Whoever asks meanwhile learns only that the trials don't answer.
        if (!open(d) || d.returns.containsKey(p.getUUID())) return "closed";
        if (!p.isAlive() || p.isSpectator() || Combat.inCombat(p) || hasCrown(p)) return "busy";
        if (!carriesMace(p)) return "mace";
        if (!(gem.getItem() instanceof CatastropheGemItem) || com.hooman.hypercrown.gem.GemQuality.broken(gem) || !GemBinding.ownedBy(gem,p)
                || !GemDuplicates.verified(p.server,gem) || gem.getCount()!=1) return "gem";
        return Guide.warned(p)?null:"listen";
    }

    /** Gives up a gem at once and begins the trials. Null if done (the item is spent), else why not. */
    static String begin(ServerPlayer p, DivineData d, ItemStack gem) {
        String error=refusal(p,d,gem);
        if (error!=null) return error;
        TrialBook.deliver(p,d,start(p,d,gem));
        Guide.show(p,d);
        return null;
    }

    /** The gem is gone for good, and its owner is on the trials. */
    static Entry start(ServerPlayer p, DivineData d, ItemStack gem) {
        GemActivationHandler.cancel(p);
        Entry entry = new Entry(UUID.randomUUID(),gem.copy());
        d.season = CrownWorldData.get(p.server).season();
        // Retire this identity now, so any copy of the gem left somewhere is known for one.
        GemDuplicates.spend(p.server,gem);
        d.quests.put(p.getUUID(),entry);
        d.stars.remove(p.getUUID());
        d.setDirty();
        return entry;
    }

    static ItemStack mark(ItemStack stack, Entry q) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.putUUID("divineRun",q.run));
        return stack;
    }

    static boolean belongs(ItemStack stack, Entry q) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return q != null && tag.hasUUID("divineRun") && q.run.equals(tag.getUUID("divineRun"));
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
        if (!rested(q)) return "tomorrow";
        if (q.trials == 2) return DivineArena.enter(p,d);
        if (q.trials == 1 && !q.explored) return "explore";
        if (q.trials == 4) {
            if (!(p.getMainHandItem().getItem() instanceof MaceItem)) return "mace";

            int count = 0;
            for (ItemStack s : inv.items) if (s.is(WinterRegistries.FRAGMENT.get()) && belongs(s,q)) count += s.getCount();
            if (count < 4) return "fragments";
            for (ItemStack s : inv.items) if (s.is(WinterRegistries.FRAGMENT.get()) && belongs(s,q)) s.setCount(0);
            DivineArena.reset(p.server,d,true);
            d.chosen = p.getUUID();
            d.phase = Phase.READY;
            d.packingUntil = System.currentTimeMillis() + com.hooman.wintersmp.WinterConfig.WARNING_MINUTES.get()*60_000L;
            d.chosenName = p.getGameProfile().getName();
            d.quests.forEach((id,other) -> {
                if(id.equals(d.chosen)) return;
                refund(p.server,d,id,other); // Worlds from when several could enter at once.
            });
            d.quests.keySet().removeIf(id -> !id.equals(d.chosen));
        } else {
            if (!pay(inv,switch (q.trials) { case 0 -> CALL; case 1 -> WORLD; default -> SACRIFICE; })) return "price";
        }
        complete(p,d,q);
        return null;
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
        q.lastDay=today();
        q.touched=System.currentTimeMillis();
        if (q.trials <= 4) q.owed++;
        deliver(p,q,d);
        d.setDirty();
        TrialBook.sync(p,d,q);
        // Told to no one else.
        var lines=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        if (q.trials<5) {
            lines.add(msg("done."+q.trials));
            lines.add(msg("set."+q.trials));
            if (!rested(q)) lines.add(msg("tomorrow"));
        } else {
            lines.add(msg("done.5"));
            lines.add(msg("last.1",com.hooman.wintersmp.WinterConfig.WARNING_MINUTES.get()));
            lines.add(msg("last.2"));
        }
        Guide.say(p,30,lines);
    }
}
