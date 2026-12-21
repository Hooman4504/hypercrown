package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;
import static com.hooman.wintersmp.honored.Manifestation.*;

@GameTestHolder(WinterSmp.MODID)
@PrefixGameTestTemplate(false)
public final class DivineTests {
    private DivineTests() {}

    private static ServerPlayer candidate(GameTestHelper h,String name) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        p.moveTo(h.absolutePos(new BlockPos(1,2,1)),0,0);
        var gem=CatastropheGem.FROST_TOPAZ.stack();
        gem.set(ModRegistries.OWNER.get(),new CrownOwner(p.getUUID(),name));
        GemDuplicates.stamp(p.server,gem);
        p.getInventory().setItem(0,gem);
        p.getInventory().setItem(1,new ItemStack(Items.MACE));
        return p;
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void divineRace(GameTestHelper h) {
        var p=candidate(h,"divine_first");
        var b=candidate(h,"divine_second");
        var server=p.server;
        DivineData d=DivineData.get(server);
        d.quests.clear();
        d.returns.clear();
        d.chosen=null;
        d.phase=DivineData.Phase.OPEN;
        d.shrine=p.blockPosition().below();
        WinterData.get(server).reset();
        try {
            // GameTestServer bakes an empty dimension registry. The integrated client test enters the real arena.
            var original=b.getMainHandItem().copy();
            h.assertTrue(Trials.begin(p,d)==null && Trials.begin(b,d)==null,"both can enter");
            h.assertTrue(CrownContest.excluded(p) && CrownContest.excluded(b),"the crown is forbidden");
            h.assertTrue(Trials.begin(p,d)!=null,"no double entry");
            var inv=p.getInventory();
            h.assertTrue(Journal.page(p,d).action()==2,"first offering at shrine");
            var token=p.getMainHandItem().copy();
            p.containerMenu.setCarried(token);
            Honored.reconcile(p,d);
            h.assertTrue(Trials.gemSlot(inv,d.quests.get(p.getUUID()))<0,"no second gem while carried");
            p.containerMenu.setCarried(ItemStack.EMPTY);
            inv.setItem(inv.selected,token);
            inv.add(new ItemStack(Items.GOLD_INGOT,8));
            inv.add(new ItemStack(Items.ENDER_PEARL,4));
            h.assertTrue("price".equals(Trials.offer(p,d)) && inv.countItem(Items.GOLD_INGOT)==8,"atomic offering");
            inv.add(new ItemStack(Items.AMETHYST_SHARD,16));
            h.assertTrue(Trials.offer(p,d)==null && inv.countItem(WinterRegistries.FRAGMENT.get())==1,"first fragment");
            h.assertTrue("explore".equals(Trials.offer(p,d)),"structure required");
            var q=d.quests.get(p.getUUID());
            q.explored=true;
            inv.add(new ItemStack(Items.HEART_OF_THE_SEA));
            inv.add(new ItemStack(Items.BLAZE_ROD,8));
            inv.add(new ItemStack(Items.GHAST_TEAR));
            inv.add(new ItemStack(Items.DRAGON_BREATH));
            h.assertTrue(Trials.offer(p,d)==null && q.trials==2,"world trial");
            // Fake players have no client connection. Simulate the arena's completion callback.
            Trials.complete(p,d,q);
            inv.add(new ItemStack(Items.DIAMOND,16));
            inv.add(new ItemStack(Items.GOLD_INGOT,32));
            inv.add(new ItemStack(Items.EMERALD,16));
            inv.add(new ItemStack(Items.NETHERITE_INGOT));
            inv.add(new ItemStack(Items.GHAST_TEAR,4));
            inv.add(new ItemStack(Items.ECHO_SHARD,4));
            h.assertTrue(Trials.offer(p,d)==null && q.trials==4,"sacrifice");
            h.assertTrue("mace".equals(Trials.offer(p,d)),"mace in hand required");
            inv.selected=1;
            h.assertTrue(Trials.offer(p,d)==null && d.chosen.equals(p.getUUID()),"first finisher");
            h.assertTrue(Trials.offer(b,d)!=null && !CrownContest.excluded(b),"rival cannot replace winner");
            var loaded=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(loaded.quests.get(p.getUUID()).trials==5 && loaded.phase==DivineData.Phase.READY,"restart");
            h.assertTrue(loaded.packingUntil==d.packingUntil && d.packingUntil>0,"packing deadline saved");
            h.assertTrue("not_ready".equals(Honored.start(b,loaded)),"only the chosen player can call the stars");
            Honored.reconcile(b,loaded);
            Honored.reconcile(b,loaded);
            h.assertTrue(ItemStack.isSameItemSameComponents(original,b.getMainHandItem())
                    && b.getInventory().countItem(original.getItem())==1,"exact gem returned once");
            Teams.assign(server,p.getUUID(),"divine_first",TeamId.BLUE);
            d.phase=DivineData.Phase.CEREMONY;
            d.altar=d.shrine;
            d.tick=END-1;
            h.assertTrue(!Honored.awaken(p,d,101) && Teams.of(p)!=null,"no early activation");
            d.tick=END;
            h.assertTrue(Honored.awaken(p,d,101) && !Honored.awaken(p,d,102),"one awakening");
            h.assertTrue(Teams.of(p)==null && p.getMainHandItem().is(WinterRegistries.MANDATE.get()),"team exit and sword");
            h.assertTrue(inv.countItem(Items.MACE)==1 && d.until==101+48L*3600000,"gear and hunt time");
            h.assertTrue(CrownContest.excluded(p),"no crown inheritance");
            var cards=new java.util.ArrayList<com.hooman.hypercrown.network.TrackerPayload.Card>();
            Honored.tracker(server,cards);
            h.assertTrue(cards.size()==1,"public hunt card");
            h.assertTrue(DivineRules.radius(d)==5 && DivineRules.cooldown(d)==30,"full power before death");
            Teams.assign(server,p.getUUID(),"divine_first",TeamId.RED);
            h.assertTrue(Teams.of(p)==null,"cannot join during hunt");
            DivineRules.weaken(d);
            inv.setItem(1,ItemStack.EMPTY);
            Honored.reconcile(p,d);
            DivineRules.weaken(d);
            Honored.reconcile(p,d);
            h.assertTrue(inv.countItem(WinterRegistries.MANDATE.get())==1 && DivineRules.radius(d)==3
                    && DivineRules.cooldown(d)==60 && d.until==101+Honored.HUNT_MS,"weaker, no stacking or extra swords");
            var saved=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(saved.weakened && saved.until==d.until && saved.chosen.equals(p.getUUID()),"penalty persists on restart");
            Honored.end(server,d);
            Honored.reconcile(p,d);
            h.assertTrue(!CrownContest.excluded(p) && inv.countItem(WinterRegistries.MANDATE.get())==1
                    && inv.countItem(WinterRegistries.DIVINITY.get(3).get())==0,"permanent reward only");
        } finally {
            d.quests.clear(); d.returns.clear(); d.rewards.clear(); d.shrine=null; d.chosen=null; d.altar=null;
            d.phase=DivineData.Phase.OPEN; d.weakened=false; d.tick=0; d.season=0; d.until=0;
            d.setDirty();
            WinterData.get(server).reset();
            Teams.sync(server);
        }
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void boundItemsAndRefunds(GameTestHelper h) {
        var p=candidate(h,"divine_refund");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        q.trials=4;
        q.owed=4;
        var inv=p.getInventory();
        var original=p.getMainHandItem().copy();
        d.returns.put(p.getUUID(),original.copy());
        for (int i=0;i<36;i++) inv.setItem(i,new ItemStack(Items.STONE,64));
        Trials.deliver(p,q,d);
        Honored.reconcile(p,d);
        h.assertTrue(q.owed==4 && d.returns.size()==1,"no loss if inventory is full");
        inv.setItem(5,ItemStack.EMPTY);
        Trials.deliver(p,q,d);
        h.assertTrue(q.owed==0 && inv.getItem(5).getCount()==4 && Trials.belongs(inv.getItem(5),q),"owed fragments");
        h.assertTrue(!Trials.belongs(inv.getItem(5),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY)),"cannot borrow fragments");
        inv.setItem(6,ItemStack.EMPTY);
        Honored.reconcile(p,d);
        h.assertTrue(d.returns.isEmpty() && ItemStack.isSameItemSameComponents(inv.getItem(6),original),"return on space");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void controlledLift(GameTestHelper h) {
        var p=candidate(h,"lift_test");
        var before=p.getGravity();
        var d=new DivineData();
        d.altar=p.blockPosition().below();
        d.liftFrom=p.position();
        Honored.suspend(p);
        Honored.suspend(p);
        h.assertTrue(p.getGravity()==0,"suspended without gravity");
        double y=p.getY();
        for(d.tick=LIFT;d.tick<=END;d.tick++) {
            double next=Honored.liftTarget(d).y;
            h.assertTrue(Math.abs(next-y)<.08,"no snap on lift or landing");
            if (d.tick>=LIFT+78 && d.tick<=END-38) h.assertTrue(next==d.altar.getY()+3,"stable hover");
            y=next;
        }
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY).removeModifier(Honored.LIFT_ID);
        h.assertTrue(p.getGravity()==before,"original gravity");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void sharedTimeline(GameTestHelper h) {
        h.assertTrue(surface(GATHER)==0 && surface(GATHER+20)==1 && surface(GATHER+40)==3
                && surface(GATHER+60)==2,"black white gold red");
        h.assertTrue(form(WHITE-1)==0 && form(WHITE)==1 && form(RED)==2 && form(TRIGGER)==2
                && form(END)==3,"only gold after phrase");
        h.assertTrue(line(TRIGGER)==20 && line(GATHER-1)==-1,"speech cues");
        h.assertTrue(GATHER==6000 && line(LIFT)==12 && END-GATHER==1000,"five minutes and timed lift");
        int tick = GATHER;
        for (int i = 0; i < 22; i++) {
            h.assertTrue(line(tick)==i && elapsed(tick,i)==0 && duration(i)>=20, "start of line "+i);
            tick += duration(i);
            h.assertTrue(line(tick-1)==i, "end of line "+i);
        }
        h.assertTrue(tick==END, "awakening follows the last word");
        h.succeed();
    }
}
