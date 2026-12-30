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

    @GameTest(template="test_floor",batch="winter_divine")
    public static void divinePlayTime(GameTestHelper h) {
        var d=new DivineData();
        d.until=100;
        d.samplePlay(1000);
        d.samplePlay(1050);
        d.samplePlay(0);
        d.samplePlay(5000000);
        d.samplePlay(5000100);
        h.assertTrue(d.playedMs==150 && !d.complete(5000100),"offline gap is excluded");
        d.playedMs=DivineData.minPlayMs()-50;
        d.samplePlay(5000200);
        h.assertTrue(d.playedMs==DivineData.minPlayMs() && d.complete(100) && !d.complete(99),"cap and deadline");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void fractureAndDailyHint(GameTestHelper h) {
        var p=candidate(h,"divine_fracture");
        var gem=p.getMainHandItem();
        var quality=com.hooman.hypercrown.gem.GemQuality.DORMANT;
        h.assertTrue(!Restoration.fracture(p,gem),"pristine gem was broken");
        com.hooman.hypercrown.gem.GemQuality.set(gem,quality);
        h.assertTrue(Restoration.fracture(p,gem) && !Restoration.fracture(p,gem),"break dormant gem once");
        com.hooman.hypercrown.gem.GemQuality.set(gem,com.hooman.hypercrown.gem.GemQuality.PRISTINE);
        h.assertTrue(com.hooman.hypercrown.gem.GemQuality.of(gem)==quality,"bypassed altar");
        var restored=ItemStack.parseOptional(p.registryAccess(),(CompoundTag)gem.save(p.registryAccess()));
        h.assertTrue(com.hooman.hypercrown.gem.GemQuality.broken(restored),"broken state lost on save");
        h.assertTrue(AltarRuin.speech(p).size()==2,"the stone calls to a gem");
        p.getInventory().clearContent();
        h.assertTrue(AltarRuin.speech(p).equals(java.util.List.of("divine.wintersmp.stone.hum")),"the stone without a gem");
        h.succeed();
    }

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

    /** Drops the gem in their first slot at the shrine, having heard the Divine Powers out. */
    private static String begin(ServerPlayer p,DivineData d) {
        Guide.warn(p);
        var gem=p.getInventory().getItem(0);
        String error=Trials.begin(p,d,gem);
        if(error==null) p.getInventory().setItem(0,ItemStack.EMPTY);
        return error;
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
            h.assertTrue(begin(p,d)==null && "closed".equals(begin(b,d)),"one at a time");
            h.assertTrue(CrownContest.excluded(p) && !CrownContest.excluded(b),"the crown is forbidden to the one on the trials");
            h.assertTrue(!Guide.welcome(b,d) && !Guide.present(b,d) && !Trials.open(d),"others are told nothing");
            h.assertTrue(begin(p,d)!=null,"no double entry");
            var inv=p.getInventory();
            h.assertTrue(TrialBook.carries(p,d.quests.get(p.getUUID())) && inv.countItem(WinterRegistries.DIVINITAS.get())==0,"a book, and no gem");
            h.assertTrue(Guide.present(p,d) && Guide.light(p,d)==1,"the Divine Powers are at the shrine, and the star shows the way back");
            var place=d.shrine;
            d.shrine=place.offset(0,0,60);
            h.assertTrue(!Guide.present(p,d) && Guide.watched(p,d) && !Guide.watched(b,d),"away from it they only watch");
            d.shrine=place;
            h.assertTrue(!Guide.watched(p,d) && "no_wait".equals(Trials.skipWait(d)),"near it they are there");
            inv.add(new ItemStack(Items.GOLD_INGOT,8));
            inv.add(new ItemStack(Items.ENDER_PEARL,4));
            h.assertTrue("price".equals(Trials.offer(p,d)) && inv.countItem(Items.GOLD_INGOT)==8,"atomic offering");
            inv.add(new ItemStack(Items.AMETHYST_SHARD,16));
            h.assertTrue(Trials.offer(p,d)==null && inv.countItem(WinterRegistries.FRAGMENT.get())==1,"first fragment");
            var q=d.quests.get(p.getUUID());
            h.assertTrue("tomorrow".equals(Trials.offer(p,d)) ,"one trial a day");
            h.assertTrue(Trials.skipWait(d)==null && Trials.rested(q),"an operator skips the wait");
            h.assertTrue("explore".equals(Trials.offer(p,d)),"structure required");
            q.explored=true;
            inv.add(new ItemStack(Items.HEART_OF_THE_SEA));
            inv.add(new ItemStack(Items.BLAZE_ROD,8));
            inv.add(new ItemStack(Items.GHAST_TEAR));
            inv.add(new ItemStack(Items.DRAGON_BREATH));
            h.assertTrue(Trials.offer(p,d)==null && q.trials==2,"world trial");
            // Fake players have no client connection. Simulate the arena's completion callback.
            Trials.complete(p,d,q);
            q.lastDay--;
            inv.add(new ItemStack(Items.DIAMOND,16));
            inv.add(new ItemStack(Items.GOLD_INGOT,32));
            inv.add(new ItemStack(Items.EMERALD,16));
            inv.add(new ItemStack(Items.NETHERITE_INGOT));
            inv.add(new ItemStack(Items.GHAST_TEAR,4));
            inv.add(new ItemStack(Items.ECHO_SHARD,4));
            h.assertTrue(Trials.offer(p,d)==null && q.trials==4,"sacrifice");
            q.lastDay--;
            h.assertTrue("mace".equals(Trials.offer(p,d)),"mace in hand required");
            inv.selected=1;
            h.assertTrue(Trials.offer(p,d)==null && d.chosen.equals(p.getUUID()),"first finisher");
            h.assertTrue(d.packingUntil>System.currentTimeMillis()+25*60000L && "closed".equals(begin(b,d)),"half an hour alone with it");
            var loaded=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(loaded.quests.get(p.getUUID()).trials==5 && loaded.phase==DivineData.Phase.READY,"restart");
            h.assertTrue(loaded.packingUntil==d.packingUntil && d.packingUntil>0,"packing deadline saved");
            h.assertTrue("not_ready".equals(Honored.start(b,loaded)),"only the chosen player can call the stars");
            Teams.assign(server,p.getUUID(),"divine_first",TeamId.BLUE);
            d.phase=DivineData.Phase.CEREMONY;
            d.altar=d.shrine;
            d.tick=END-1;
            h.assertTrue(!Honored.awaken(p,d,101) && Teams.of(p)!=null,"no early activation");
            var previous=new ItemStack(Items.DIAMOND_HELMET);
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,previous);
            d.tick=END;
            var packed=new java.util.ArrayList<Integer>();
            for(int i=0;i<36;i++) if(inv.getItem(i).isEmpty()) {
                packed.add(i);
                inv.setItem(i,new ItemStack(Items.STONE));
            }
            h.assertTrue(!Honored.awaken(p,d,101) && d.phase==DivineData.Phase.CEREMONY
                    && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)==previous,
                    "full inventory");
            inv.setItem(packed.getFirst(),ItemStack.EMPTY);
            h.assertTrue(Honored.awaken(p,d,101) && !Honored.awaken(p,d,102),"one awakening");
            for(int i:packed) if(inv.getItem(i).is(Items.STONE)) inv.setItem(i,ItemStack.EMPTY);
            h.assertTrue(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)==previous,"original helmet preserved");
            for(var slot:DivineArmor.SLOTS) {
                var piece=d.vault.getItem(DivineArmor.SLOTS.indexOf(slot));
                var r=p.registryAccess();
                var ench=piece.getEnchantments();
                h.assertTrue(ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION))==4
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING))==1
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING))==3
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.THORNS))==0
                        && piece.get(net.minecraft.core.component.DataComponents.TRIM).material().is(net.minecraft.world.item.armortrim.TrimMaterials.GOLD),
                        "gold armor and enchants "+slot);
            }
            h.assertTrue(inv.countItem(WinterRegistries.DIVINITAS.get())==0 && DivineMoves.able(p,d) && !Guide.present(p,d),
                    "the power is in them, not in a gem");
            h.assertTrue(Teams.of(p)==null && p.getMainHandItem().is(WinterRegistries.RELIQUARY.get()),"team exit and kit");
            h.assertTrue(inv.countItem(Items.MACE)==1 && d.until==101+48L*3600000,"gear and hunt time");
            h.assertTrue(CrownContest.excluded(p),"no crown inheritance");
            var cards=new java.util.ArrayList<com.hooman.hypercrown.network.TrackerPayload.Card>();
            Honored.tracker(server,cards);
            h.assertTrue(cards.size()==1,"public hunt card");
            h.assertTrue(DivineRules.radius(d)==5 && DivineRules.cooldown(d)==30,"full power before death");
            Teams.assign(server,p.getUUID(),"divine_first",TeamId.RED);
            h.assertTrue(Teams.of(p)==null,"cannot join during hunt");
            var vault=d.vault;
            h.assertTrue(vault.getItem(5).get(net.minecraft.core.component.DataComponents.BANNER_PATTERNS).layers().size()==5,"loom shield");
            int filled=0;
            for(int slot=0;slot<27;slot++) {
                var item=vault.getItem(slot);
                if(!item.isEmpty()) filled++;
                h.assertTrue(DivineRules.gear(item)==(slot<6) && !item.has(net.minecraft.core.component.DataComponents.CONTAINER),"bound gear, no boxes "+slot);
            }
            h.assertTrue(filled==21 && vault.canPlaceItem(0,vault.getItem(0)) && !vault.canPlaceItem(0,ReliquaryItem.key(d.quests.get(p.getUUID()))),"a modest kit");
            h.assertTrue(d.until==101+DivineData.huntMs() && !d.complete(d.until) && !Aftermath.fall(p,p.getUUID(),d),"offline time and self kill");
            // Gear worn when they die to nothing in particular goes back in the Reliquary, not to the ground.
            var helmet=vault.removeItemNoUpdate(0);
            DivineRules.stow(d,p.getUUID(),helmet.copy());
            h.assertTrue(DivineRules.gear(vault.getItem(0)),"gear stowed");
            inv.setItem(20,vault.removeItemNoUpdate(0));
            // Someone wearing the crown can end it as well, and their team shares the bounty.
            b.getInventory().setItem(7,new ItemStack(ModRegistries.HYPERCROWN.get()));
            Teams.assign(server,b.getUUID(),"divine_second",TeamId.RED);
            var owed=com.hooman.wintersmp.events.EventData.get(server).owed;
            h.assertTrue(Aftermath.fall(p,b.getUUID(),d) && d.phase==DivineData.Phase.FALLEN && d.vault==null,"killed");
            h.assertTrue(owed.get(b.getUUID()).size()==Aftermath.bounty().size() && Aftermath.bounty().size()>=6,"the bounty");
            Honored.reconcile(p,d);
            h.assertTrue(inv.getItem(20).isEmpty() && !DivineMoves.able(p,d)
                    && inv.countItem(WinterRegistries.RELIQUARY.get())==0 && !CrownContest.excluded(p),"the blessing is gone");
            h.assertTrue(!d.titled.contains(p.getUUID()) && d.keepsakes.isEmpty() && "closed".equals(begin(b,d)),"no title, and once a season");
            h.assertTrue(Aftermath.join(p,TeamId.RED,d)==null && Teams.of(p).id==TeamId.RED && Aftermath.join(p,TeamId.BLUE,d)!=null,"a team of their choice, once");
            owed.remove(b.getUUID());

            // Again, by the clock instead of the ceremony, and this time they last.
            Teams.assign(server,p.getUUID(),"divine_first",null);
            d.phase=DivineData.Phase.READY;
            d.chosen=p.getUUID();
            var again=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
            again.trials=5;
            d.quests.put(p.getUUID(),again);
            d.packingUntil=1000;
            for(int i=0;i<36;i++) if(inv.getItem(i).isEmpty()) inv.setItem(i,new ItemStack(Items.STONE));
            h.assertTrue(!Honored.blessAnywhere(p,d,999) && Honored.blessAnywhere(p,d,1000) && d.phase==DivineData.Phase.HUNT
                    && d.pendingKey,"the hunt begins by itself, full pack or not");
            for(int i=0;i<36;i++) if(inv.getItem(i).is(Items.STONE)) inv.setItem(i,ItemStack.EMPTY);
            Honored.reconcile(p,d);
            h.assertTrue(DivineMoves.able(p,d) && inv.countItem(WinterRegistries.RELIQUARY.get())==1,"handed over once there is room");
            d.playedMs=DivineData.minPlayMs();
            var saved=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(saved.complete(d.until) && !saved.complete(d.until-1) && DivineRules.gear(saved.vault.getItem(4)),"both clocks and vault persist");
            Aftermath.survive(server,d);
            Honored.reconcile(p,d);
            saved=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(saved.titled.contains(p.getUUID()) && saved.keepsakes.contains(p.getUUID()) && saved.teamless.contains(p.getUUID()),"title and choices persist");
            var piece=DivineKit.gear(p).get(4);
            h.assertTrue(Aftermath.keep(p,piece,d) && !Aftermath.keep(p,piece,d),"one piece, once");
            Honored.reconcile(p,d);
            h.assertTrue(inv.countItem(Items.NETHERITE_SWORD)==1 && !DivineRules.gear(piece),"kept for good");
        } finally {
            d.quests.clear(); d.returns.clear(); d.rewards.clear(); d.shrine=null; d.chosen=null; d.altar=null;
            d.phase=DivineData.Phase.OPEN; d.weakened=false; d.tick=0; d.season=0; d.until=0; d.vault=null; d.packingUntil=0; d.playedMs=0; d.chosenName="";
            d.stars.clear(); d.titled.clear(); d.keepsakes.clear(); d.teamless.clear(); d.leftovers.clear();
            Aftermath.goldName(server,d);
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

    /** What is left of a Divinitas the trials once gave is taken away, wherever it is; one from the creative menu isn't. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void oldDivinitas(GameTestHelper h) {
        var p=candidate(h,"gold_test");
        var inv=p.getInventory();
        var gem=WinterRegistries.DIVINITAS.get();
        var token=Trials.mark(new ItemStack(gem),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
        for(String name:java.util.List.of("sealed_divinity","unawakened_divinity","divine_destruction")) {
            var data=(CompoundTag)token.save(p.server.registryAccess());
            data.putString("id","wintersmp:"+name);
            var restored=ItemStack.parseOptional(p.server.registryAccess(),data);
            h.assertTrue(ItemStack.isSameItemSameComponents(restored,token),"legacy gem binding "+name);
        }
        inv.setItem(5,token.copy());
        inv.setItem(40,token.copy());
        inv.setItem(6,new ItemStack(gem));
        p.getEnderChestInventory().setItem(3,token.copy());
        p.containerMenu.setCarried(token.copy());
        Honored.clearTokens(p);
        h.assertTrue(inv.countItem(gem)==1 && inv.getItem(6).is(gem) && p.containerMenu.getCarried().isEmpty()
                && p.getEnderChestInventory().getItem(3).isEmpty(),"only the bound ones go");
        h.succeed();
    }

    /** The gem is given up by dropping it at the shrine, on purpose, after hearing what it means. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void gemDropped(GameTestHelper h) {
        var p=candidate(h,"sun_sapphire");
        var d=DivineData.get(p.server);
        var shrine=d.shrine;
        d.quests.clear();
        d.phase=DivineData.Phase.OPEN;
        d.shrine=p.blockPosition();
        try {
            var inv=p.getInventory();
            var gem=CatastropheGem.CELESTIAL_SAPPHIRE.stack();
            gem.set(ModRegistries.OWNER.get(),new CrownOwner(p.getUUID(),p.getGameProfile().getName()));
            GemDuplicates.stamp(p.server,gem);
            inv.setItem(0,ItemStack.EMPTY);
            h.assertTrue(!DivineRules.offer(p,gem,true) && d.quests.isEmpty(),"they must be heard first");
            Guide.warn(p);
            h.assertTrue(!DivineRules.offer(p,gem,false) && d.quests.isEmpty(),"one that fell out of a full pack doesn't count");
            inv.setItem(1,ItemStack.EMPTY);
            h.assertTrue(!DivineRules.offer(p,gem,true) && d.quests.isEmpty() && GemDuplicates.verified(p.server,gem),"no mace, nothing lost");
            inv.setItem(1,new ItemStack(Items.MACE));
            d.shrine=p.blockPosition().offset(9,0,0);
            h.assertTrue(!DivineRules.offer(p,gem,true) && d.quests.isEmpty(),"not at the shrine");
            d.shrine=p.blockPosition();
            // Through the game's own way of dropping an item.
            h.assertTrue(net.neoforged.neoforge.common.CommonHooks.onPlayerTossEvent(p,gem,true)==null,"the shrine takes it");
            var id=p.getUUID();
            h.assertTrue(d.vow!=null && d.quests.isEmpty() && GemDuplicates.verified(p.server,gem),"only held, nothing spent");
            h.assertTrue(!Trials.open(d) && Guide.present(p,d) && !DivineRules.offer(p,gem,true),"one at a time, and they stay");
            var midway=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
            h.assertTrue(midway.returns.get(id).is(gem.getItem()) && midway.quests.isEmpty(),"a crash owes it back");

            // Walking away gives back that very gem.
            var place=p.position();
            p.setPos(place.add(9,0,0));
            d.vow.tick(p,d);
            p.setPos(place);
            h.assertTrue(d.vow==null && d.returns.isEmpty() && ItemStack.isSameItemSameComponents(inv.getItem(0),gem),"walked away with it");
            h.assertTrue(Trials.open(d) && Guide.warned(p) && !CrownContest.excluded(p),"as if nothing had happened");

            // With no room it is owed, and so it is on leaving; without an answer it goes back too.
            inv.setItem(0,ItemStack.EMPTY);
            h.assertTrue(DivineRules.offer(p,gem,true),"again");
            for(int i=0;i<36;i++) if(inv.getItem(i).isEmpty()) inv.setItem(i,new ItemStack(Items.STONE));
            Vow.left(p,d);
            h.assertTrue(d.vow==null && ItemStack.isSameItemSameComponents(d.returns.remove(id),gem),"left with a full pack");
            for(int i=0;i<36;i++) if(inv.getItem(i).is(Items.STONE)) inv.setItem(i,ItemStack.EMPTY);
            h.assertTrue(DivineRules.offer(p,gem,true),"and again");
            for(int i=0;i<=com.hooman.wintersmp.network.VowPayload.ASKED+com.hooman.wintersmp.network.VowPayload.PATIENCE;i++) d.vow.tick(p,d);
            h.assertTrue(d.vow==null && inv.countItem(gem.getItem())==1 && d.quests.isEmpty(),"no answer");

            // Letting go: only after they ask, only from a fresh press, and only if held.
            inv.setItem(0,ItemStack.EMPTY);
            h.assertTrue(DivineRules.offer(p,gem,true),"once more");
            var vow=d.vow;
            p.setShiftKeyDown(true);
            for(int i=0;i<com.hooman.wintersmp.network.VowPayload.ASKED+80;i++) vow.tick(p,d);
            h.assertTrue(!vow.broken(),"sneaking since before they asked");
            p.setShiftKeyDown(false);
            vow.tick(p,d);
            p.setShiftKeyDown(true);
            for(int i=1;i<com.hooman.wintersmp.network.VowPayload.HOLD;i++) vow.tick(p,d);
            h.assertTrue(!vow.broken() && d.quests.isEmpty(),"not a tick early");
            vow.tick(p,d);
            p.setShiftKeyDown(false);
            var q=d.quests.get(id);
            h.assertTrue(vow.broken() && q!=null && q.original.is(gem.getItem()) && !GemDuplicates.verified(p.server,gem),"given up, and any copy is worthless");
            TrialBook.deliver(p,d,q);
            h.assertTrue(!TrialBook.carries(p,q),"no book until it has broken");
            for(int i=1;i<com.hooman.wintersmp.network.VowPayload.BOOK;i++) vow.tick(p,d);
            h.assertTrue(d.vow==vow && q.book && books(p,q).isEmpty(),"no book until they have spoken of the trials");
            vow.tick(p,d);
            var book=books(p,q);
            h.assertTrue(d.vow==null && !q.book && book.size()==1 && !TrialBook.carries(p,q),"then it is dropped, not handed over");
            var other=candidate(h,"divine_thief");
            book.getFirst().setNoPickUpDelay();
            book.getFirst().playerTouch(other);
            h.assertTrue(!TrialBook.carries(other,q),"no one else can take it");
            book.getFirst().playerTouch(p);
            h.assertTrue(inv.countItem(gem.getItem())==0 && TrialBook.carries(p,q),"the book in return");
            h.assertTrue(!DivineRules.offer(p,CatastropheGem.FROST_TOPAZ.stack(),true),"once");
            var saved=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
            h.assertTrue(saved.quests.get(p.getUUID()).original.is(gem.getItem()) && !saved.quests.get(p.getUUID()).book,"kept over a restart");
        } finally {
            d.quests.clear();
            d.returns.clear();
            d.vow=null;
            d.stars.clear();
            d.shrine=shrine;
            d.setDirty();
        }
        h.succeed();
    }

    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> books(ServerPlayer p,DivineData.Entry q) {
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(12),item -> TrialBook.is(item.getItem(),q));
    }

    /** An operator's way straight to the awakening, and out of the hunt again. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void awakenShortcut(GameTestHelper h) {
        var p=candidate(h,"divine_operator");
        var b=candidate(h,"divine_bystander");
        var server=p.server;
        var d=DivineData.get(server);
        var gem=p.getInventory().getItem(0).copy();
        try {
            d.phase=DivineData.Phase.OPEN;
            d.quests.clear();
            d.quests.put(b.getUUID(),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
            h.assertTrue("taken".equals(Honored.hurry(p,d)) && d.quests.size()==1 && d.phase==DivineData.Phase.OPEN,"never takes someone else's place");
            h.assertTrue(!Aftermath.callOff(server,d),"no hunt to end");
            d.quests.clear();
            // The ceremony needs an altar and a real player; the client scenario runs the command itself.
            var q=new DivineData.Entry(UUID.randomUUID(),gem);
            q.trials=5;
            d.quests.put(p.getUUID(),q);
            d.chosen=p.getUUID();
            d.phase=DivineData.Phase.READY;
            d.packingUntil=1000;
            h.assertTrue(Honored.blessAnywhere(p,d,1000) && "already".equals(Honored.hurry(p,d)),"not during a hunt");
            h.assertTrue(Aftermath.callOff(server,d) && d.phase==DivineData.Phase.OPEN && d.quests.isEmpty() && d.vault==null && d.chosen==null,"called off");
            h.assertTrue(d.titled.isEmpty() && d.keepsakes.isEmpty() && d.returns.containsKey(p.getUUID()),"no title, and the gem is owed back");
            Honored.reconcile(p,d);
            h.assertTrue(d.returns.isEmpty() && p.getInventory().countItem(WinterRegistries.RELIQUARY.get())==0 && !DivineMoves.able(p,d),"everything of the hunt is gone");
        } finally {
            d.quests.clear(); d.returns.clear(); d.shrine=null; d.chosen=null; d.altar=null; d.vault=null; d.chosenName="";
            d.phase=DivineData.Phase.OPEN; d.until=0; d.packingUntil=0; d.playedMs=0;
            d.teamless.clear(); d.leftovers.clear();
            Aftermath.goldName(server,d);
            d.setDirty();
        }
        h.succeed();
    }

    /** The star: for whoever has a mace, fading as they play, and back after a few days. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void maceStar(GameTestHelper h) {
        var p=candidate(h,"star_gazer");
        var b=candidate(h,"star_other");
        var d=new DivineData();
        long now=1_000_000;
        p.getInventory().setItem(1,ItemStack.EMPTY);
        Guide.appear(p,d,now);
        h.assertTrue(d.stars.isEmpty(),"no mace, no star");
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(Items.MACE));
        Guide.appear(p,d,now);
        Guide.fade(p,d,500,now);
        h.assertTrue(d.stars.get(p.getUUID()).left==Guide.STAR_TICKS && Guide.light(p,d)==0,"waits for the shrine to be placed");
        d.shrine=p.blockPosition().offset(3000,0,0);
        h.assertTrue(Guide.light(p,d)==1 && Guide.light(b,d)==0 && !Guide.present(p,d),"bright, and theirs alone");
        Guide.fade(p,d,Guide.STAR_TICKS/2,now);
        float half=Guide.light(p,d);
        h.assertTrue(half>.6 && half<.75,"dimmer: "+half);
        var saved=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        h.assertTrue(saved.stars.get(p.getUUID()).left==Guide.STAR_TICKS/2,"kept over a restart");
        p.getInventory().setItem(20,new ItemStack(ModRegistries.HYPERCROWN.get()));
        h.assertTrue(Guide.light(p,d)==0,"not while they have the crown");
        p.getInventory().setItem(20,ItemStack.EMPTY);
        d.quests.put(b.getUUID(),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
        Guide.fade(p,d,5000,now);
        h.assertTrue(Guide.light(p,d)==0 && d.stars.get(p.getUUID()).left==Guide.STAR_TICKS/2,"hidden and waiting while someone is on the trials");
        d.quests.clear();
        Guide.fade(p,d,Guide.STAR_TICKS,now);
        Guide.appear(p,d,now+Guide.STAR_AGAIN-1);
        h.assertTrue(Guide.light(p,d)==0,"gone out");
        Guide.appear(p,d,now+Guide.STAR_AGAIN);
        h.assertTrue(Guide.light(p,d)==1,"and back");
        d.shrine=p.blockPosition();
        h.assertTrue(Guide.present(p,d),"the Divine Powers come out at the shrine");
        h.succeed();
    }

    /** The shrine looks for its place a long way from spawn, and is whole once it has one. */
    @GameTest(template="test_floor",batch="winter_divine",timeoutTicks=6000) // The land there has to be generated, and tests tick far faster than that.
    public static void farShrine(GameTestHelper h) {
        var level=h.getLevel().getServer().overworld();
        for(int i=0;i<20;i++) {
            var at=DivineShrine.candidate(level,level.random).getMiddleBlockPosition(0);
            double far=Math.hypot(at.getX()-level.getSharedSpawnPos().getX(),at.getZ()-level.getSharedSpawnPos().getZ());
            h.assertTrue(far>3700 && far<4300,"distance "+far);
        }
        var d=new DivineData();
        d.shrine=BlockPos.ZERO;
        DivineShrine.search(level,d);
        h.assertTrue(d.shrine.equals(BlockPos.ZERO),"one that exists stays");
        d.shrine=null;
        h.onEachTick(()->DivineShrine.search(level,d));
        h.succeedWhen(()->{
            h.assertTrue(d.shrine!=null,"still looking");
            h.assertTrue(level.getBlockState(d.shrine).is(net.minecraft.world.level.block.Blocks.CRYING_OBSIDIAN)
                    && level.getBlockState(d.shrine.offset(2,1,2)).is(net.minecraft.world.level.block.Blocks.QUARTZ_PILLAR)
                    && level.getBlockState(d.shrine.below()).isSolidRender(level,d.shrine.below()),"a whole shrine on solid ground");
            h.assertTrue(DivineShrine.part(d,d.shrine.offset(-2,4,2)) && !DivineShrine.part(d,d.shrine.offset(3,0,0)),"what is protected");
        });
    }

    /** The book shows the trial they are on, and is given again when lost. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void trialBook(GameTestHelper h) {
        var p=candidate(h,"reader");
        var d=new DivineData();
        d.shrine=p.blockPosition();
        h.assertTrue(begin(p,d)==null,"begun");
        var q=d.quests.get(p.getUUID());
        var inv=p.getInventory();
        java.util.function.Supplier<String> read=()->{
            for(int i=0;i<inv.getContainerSize();i++) if(TrialBook.is(inv.getItem(i),q)) {
                var text=new StringBuilder();
                inv.getItem(i).get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT).getPages(false).forEach(page->text.append(page.getString()).append('|'));
                return text.toString();
            }
            return "";
        };
        String first=read.get();
        h.assertTrue(first.split("\\|").length==3 && first.contains("0/16") && first.contains("X "+d.shrine.getX()),"three pages: "+first);
        inv.add(new ItemStack(Items.AMETHYST_SHARD,5));
        TrialBook.sync(p,d,q);
        h.assertTrue(read.get().contains("5/16"),"counts what they carry");
        TrialBook.strip(p,q);
        h.assertTrue(read.get().isEmpty(),"lost");
        Honored.reconcile(p,d);
        h.assertTrue(read.get().isEmpty(),"not handed out again by itself");
        q.book=true;
        Honored.reconcile(p,d);
        Honored.reconcile(p,d);
        h.assertTrue(!q.book && !read.get().isEmpty(),"another");
        q.trials=5;
        d.phase=DivineData.Phase.READY;
        TrialBook.sync(p,d,q);
        h.assertTrue(read.get().split("\\|").length==2,"the awakening");
        h.succeed();
    }

    /** The other two lore books turn up in stronghold libraries, along with everything else there. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void libraryBooks(GameTestHelper h) {
        var level=h.getLevel();
        var table=level.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.STRONGHOLD_LIBRARY);
        var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,h.absoluteVec(net.minecraft.world.phys.Vec3.ZERO))
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        var found=new java.util.TreeMap<String,Integer>();
        int plain=0;
        for(int i=0;i<200;i++) for(var stack:table.getRandomItems(params)) {
            var book=stack.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            if(book==null) { plain++; continue; }
            h.assertTrue(book.author().equals("A Remnant") && book.getPages(false).stream().allMatch(page->page.getString().length()>20),"a whole book");
            found.merge(book.title().raw()+" "+book.getPages(false).size(),1,Integer::sum);
        }
        h.assertTrue(found.keySet().equals(java.util.Set.of("The Hypercrown 7","The Remnants 6")) && found.values().stream().allMatch(n->n>40 && n<105) && plain>400,"about a third each: "+found+", "+plain);
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void moveBalance(GameTestHelper h) {
        var up=DivineMoves.launch(new net.minecraft.world.phys.Vec3(0,1,0),40,false,false);
        var far=DivineMoves.launch(new net.minecraft.world.phys.Vec3(1,0,0),40,false,false);
        var bounce=DivineMoves.rebound(new net.minecraft.world.phys.Vec3(-.65,-2,.35),false);
        h.assertTrue(up.y>2.5 && far.x>3 && far.x<3.9,"long grapple launch");
        h.assertTrue(bounce.x==-.65 && bounce.z==.35 && bounce.y>1,"directional bounce");
        var p=candidate(h,"sun_test");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.quests.put(p.getUUID(),q);
        d.chosen=p.getUUID();
        d.until=System.currentTimeMillis()+60000;
        h.assertTrue(!DivineMoves.able(p,d),"no powers in trials");
        d.phase=DivineData.Phase.HUNT;
        h.assertTrue(DivineMoves.able(p,d),"powers in the hunt, with nothing to hold");
        p.setOnGround(true);
        p.setShiftKeyDown(false);
        d.slamming=d.airborne=true;
        d.landingEnd=p.server.getTickCount()+10;
        d.chainReady=System.currentTimeMillis()+10000;
        DivineMoves.tick(p,d);
        h.assertTrue(!d.slamming && d.landingEnd==0 && d.reboundEnd==0 && d.pulseReady==0
                && d.chainReady>System.currentTimeMillis(),"standing slam ends without bounce or refund");
        d.chosen=UUID.randomUUID();
        h.assertTrue(!DivineMoves.able(p,d),"someone else's hunt");
        d.chosen=p.getUUID();
        h.assertTrue(DivineMoves.reboundFall(11,65,65)==0 && DivineMoves.reboundFall(16,65,60)==5,
                "rebound removes only its own fall height");
        d.chainReady=12345678;
        d.secondReady=98765432;
        d.wardReady=87654321;
        d.wardEnd=15;
        var saved=DivineData.load(d.save(new CompoundTag(),p.server.registryAccess()),p.server.registryAccess());
        h.assertTrue(saved.chainReady==d.chainReady && saved.secondReady==d.secondReady && saved.wardReady==d.wardReady && saved.wardEnd==0,"cooldowns persist without guard");
        DivineRules.weaken(d);
        h.assertTrue(DivineMoves.range(d)==12 && DivineMoves.chainSeconds(d)==18 && DivineMoves.wardSeconds(d)==30,
                "weaker kit after death");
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
        h.assertTrue(form(WHITE-1)==0 && form(WHITE)==1 && form(RED)==2 && form(TRIGGER)==2
                && form(END)==3,"gold trim after phrase");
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

    @GameTest(template="test_floor",batch="winter_divine")
    public static void trialsGivenUp(GameTestHelper h) {
        var p=candidate(h,"divine_quitter");
        var b=candidate(h,"divine_next");
        var d=new DivineData();
        d.shrine=p.blockPosition();
        var original=p.getMainHandItem().copy();
        h.assertTrue(Trials.carriesMace(p) && begin(p,d)==null,"entered");
        h.assertTrue(Trials.release(p.server,d,true) && Trials.open(d) && !Trials.release(p.server,d,true),"an operator frees the place");
        Honored.reconcile(p,d);
        Honored.reconcile(p,d);
        h.assertTrue(p.getInventory().countItem(original.getItem())==1 && !GemDuplicates.verified(p.server,original),"the gem comes back once");
        h.assertTrue(begin(b,d)==null && "closed".equals(begin(p,d)),"someone else can start");
        var q=d.quests.get(b.getUUID());
        h.assertTrue(TrialBook.carries(b,q) && Trials.release(b.server,d,false) && d.returns.isEmpty(),
                "giving up doesn't give the gem back");
        h.succeed();
    }

    /** A death that names no killer still belongs to whoever they were fighting. */
    @GameTest(template="test_floor",batch="winter_divine")
    public static void indirectKills(GameTestHelper h) {
        var p=candidate(h,"divine_prey");
        var foe=new ServerPlayer(p.server,h.getLevel(),new GameProfile(UUID.randomUUID(),"divine_hunter"),net.minecraft.server.level.ClientInformation.createDefault());
        com.hooman.wintersmp.combat.Combat.clearAll();
        try {
            h.assertTrue(Aftermath.killer(p,p.damageSources().fall())==null,"no one's kill");
            h.assertTrue(foe.getUUID().equals(Aftermath.killer(p,p.damageSources().playerAttack(foe))),"struck down");
            h.assertTrue(Aftermath.killer(p,p.damageSources().playerAttack(p))==null,"not their own");
            foe.connection=p.connection;
            com.hooman.wintersmp.combat.Combat.tag(foe,p);
            for (var source : java.util.List.of(p.damageSources().fall(),p.damageSources().lava(),p.damageSources().fellOutOfWorld(),p.damageSources().freeze()))
                h.assertTrue(foe.getUUID().equals(Aftermath.killer(p,source)),"driven to it: "+source.getMsgId());
        } finally {
            com.hooman.wintersmp.combat.Combat.clearAll();
        }
        h.succeed();
    }

    /** The ruin: built round an altar far from the other tests, protected, open to walk through, and waking and sleeping. */
    @GameTest(template="test_floor",batch="winter_divine") public static void altarRuin(GameTestHelper h) {
        var p=candidate(h,"divine_ruin");
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var level=h.getLevel().getServer().overworld();
        var quests=com.hooman.hypercrown.quest.WeaponQuestData.get(level.getServer());
        var d=DivineData.get(level.getServer());
        var before=quests.altar();
        var ruin=d.ruin;
        var spawn=level.getSharedSpawnPos();
        try {
            var spot=h.absolutePos(net.minecraft.core.BlockPos.ZERO).offset(3000,0,3000);
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) level.getChunk((spot.getX()>>4)+x,(spot.getZ()>>4)+z);
            var ground=level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,spot).below();
            // A bump and a hollow, to be levelled.
            level.setBlock(ground.offset(9,1,9),net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(),2);
            level.setBlock(ground.offset(-9,0,9),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
            var base=ground.above(7); // Room below for the hidden room, in a flat world.
            var altar=com.hooman.hypercrown.block.ForgingAltarBlock.relocate(level.getServer(),base);
            h.assertTrue(AltarRuin.build(level)==null && AltarRuin.stands(level,altar),"build");
            h.assertTrue(level.getBlockState(altar).is(com.hooman.hypercrown.registry.ModRegistries.FORGING_ALTAR_BLOCK.get()),"altar kept");
            var foot=base.offset(AltarRuin.column(7)).above(6);
            h.assertTrue(!level.getBlockState(foot).isAir() && !p.gameMode.destroyBlock(foot) && !level.getBlockState(foot).isAir(),"column protected");
            h.assertTrue(level.getBlockEntity(altar.offset(AltarRuin.LECTERN)) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity l
                    && !l.getBook().isEmpty(),"book on its lectern");
            var stand=(net.minecraft.world.level.block.entity.LecternBlockEntity)level.getBlockEntity(altar.offset(AltarRuin.LECTERN));
            stand.setBook(new ItemStack(net.minecraft.world.item.Items.WRITTEN_BOOK)); // As an older version's.
            h.assertTrue(AltarRuin.build(level)==null && ItemStack.isSameItemSameComponents(stand.getBook(),AltarRuin.chronicle()),"book renewed");
            h.assertTrue(level.getBlockState(altar.offset(AltarRuin.LECTERN))
                    .getValue(net.minecraft.world.level.block.LecternBlock.HAS_BOOK),"book still shown after building again");
            var out=level.getSharedSpawnPos();
            h.assertTrue(out.equals(spawn) || Math.hypot(out.getX()-altar.getX(),out.getZ()-altar.getZ())>20,"spawn outside");

            // From the entrance, on foot, to the hidden stone.
            var seen=new java.util.HashSet<net.minecraft.core.BlockPos>();
            var todo=new java.util.ArrayDeque<net.minecraft.core.BlockPos>();
            todo.add(base.offset(0,1,13));
            boolean reached=false;
            while(!todo.isEmpty() && !reached) {
                var at=todo.poll();
                if(!seen.add(at) || at.getY()>base.getY()+3 || at.distManhattan(base)>40
                        || !level.getBlockState(at).getCollisionShape(level,at).isEmpty() && !level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.LADDER)
                        || !level.getBlockState(at.above()).getCollisionShape(level,at.above()).isEmpty()
                        && !level.getBlockState(at.above()).is(net.minecraft.world.level.block.Blocks.LADDER)) continue;
                reached=at.distManhattan(altar.offset(AltarRuin.HEART))<=1;
                for(var way:net.minecraft.core.Direction.values()) todo.add(at.relative(way));
            }
            h.assertTrue(reached,"way down blocked");

            var strip=base.offset(9,6,0); // On column 0, facing the altar.
            var asleep=level.getBlockState(strip);
            h.assertTrue(asleep.is(net.minecraft.world.level.block.Blocks.CHISELED_TUFF) && AltarRuin.light(level,altar,3),"asleep at first");
            h.assertTrue(level.getBlockState(strip).getBlock() instanceof net.minecraft.world.level.block.StainedGlassBlock
                    && level.getBlockState(strip.east()).is(net.minecraft.world.level.block.Blocks.SEA_LANTERN),"column wakes");
            var last=base.offset(AltarRuin.column(9)).above(6);
            h.assertTrue(!level.getBlockState(last).is(net.minecraft.world.level.block.Blocks.SEA_LANTERN),"only the first three");
            h.assertTrue(AltarRuin.light(level,altar,0) && level.getBlockState(strip)==asleep
                    && !level.getBlockState(strip.east()).is(net.minecraft.world.level.block.Blocks.SEA_LANTERN),"sleeps again");
        } finally {
            quests.setAltar(before);
            d.ruin=ruin;
            level.setDefaultSpawnPos(spawn,0);
        }
        h.succeed();
    }
}
