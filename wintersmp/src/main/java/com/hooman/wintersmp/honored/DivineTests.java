package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.network.DivineFx;

import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.combat.Combat;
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
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;
import static com.hooman.wintersmp.honored.Manifestation.*;

@GameTestHolder(WinterSmp.MODID)
@PrefixGameTestTemplate(false)
public final class DivineTests {
    private DivineTests() {}

    @GameTest(template="test_floor",batch="winter_aratix")
    public static void crimsonForge(GameTestHelper h) {
        var p=candidate(h,"red_smith");
        var id=p.getUUID();
        var inv=p.getInventory();
        inv.clearContent();
        var a=new Aratix();
        h.assertTrue(a.quest.join(id) && !a.quest.join(id),"join once");
        var w=a.quest.progress(id);
        h.assertTrue(QuestBooks.crimson(p,w,true) && QuestBooks.crimson(p,w,true)
                && inv.countItem(Items.WRITTEN_BOOK)==1,"one crimson book on repeated request");
        inv.clearContent();
        inv.setItem(0,new ItemStack(Items.AMETHYST_SHARD));
        inv.setItem(40,new ItemStack(Items.REDSTONE,7));
        h.assertTrue(!CrimsonQuest.forge(p,a,w) && !inv.getItem(0).isEmpty(),"no partial offerings");
        inv.getItem(40).grow(1);
        h.assertTrue(CrimsonQuest.forge(p,a,w) && inv.getItem(40).isEmpty(),"forge shard");
        var victim=UUID.randomUUID();
        h.assertTrue(w.credit(victim) && !w.credit(victim),"cannot farm a single victim");
        a=Aratix.load(a.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        w=a.quest.progress(id);
        h.assertTrue(!w.credit(victim) && w.credit(UUID.randomUUID()) && w.credit(UUID.randomUUID()),
                "distinct kills survive reload");
        inv.setItem(0,new ItemStack(Items.NETHERITE_SCRAP,2));
        inv.setItem(40,new ItemStack(Items.GHAST_TEAR));
        h.assertTrue(CrimsonQuest.forge(p,a,w),"bind core");
        inv.setItem(0,new ItemStack(Items.NETHER_STAR,2));
        for(int i=1;i<35;i++) inv.setItem(i,new ItemStack(Items.STONE));
        h.assertTrue(!CrimsonQuest.forge(p,a,w) && inv.getItem(0).getCount()==2,"reserve two slots before spending star");
        inv.setItem(34,ItemStack.EMPTY);
        h.assertTrue(CrimsonQuest.forge(p,a,w) && !CrimsonQuest.forge(p,a,w) && inv.getItem(0).getCount()==1
                && a.matches(inv.getItem(34)) && a.key(inv.getItem(35)) && a.vault.stillValid(p)
                && a.quest.progress(id)==null,"one star, one gem, one functioning key");
        inv.clearContent();
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_aratix")
    public static void crimsonCharge(GameTestHelper h) {
        var a=new Aratix();
        var id=UUID.randomUUID();
        h.assertTrue(a.charge(id,50) && !a.combo && a.charge(id,58) && a.combo,"two quick shots open Spore");
        h.assertTrue(!a.charge(id,59) && !a.charge(id,349),"cannot fire third saw");
        var saved=Aratix.load(a.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(saved.charge(id,350) && !saved.combo && !saved.charge(id,357)
                && saved.charge(UUID.randomUUID(),358) && !saved.combo,"independent cooldowns and holder swap");
        var v=new net.minecraft.world.phys.Vec3(1,-1,0).normalize();
        var bounced=Aratix.reflect(v,new net.minecraft.world.phys.Vec3(0,1,0));
        h.assertTrue(bounced.x==v.x && bounced.y==-v.y,"bounce preserves incidence angle");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_aratix")
    public static void crimsonDamage(GameTestHelper h) {
        var p=candidate(h,"red_caster");
        var a=Aratix.get(p.server);
        var inv=p.getInventory();
        inv.clearContent();
        h.assertTrue(a.issue(p) && !a.issue(p),"one test gem");
        try {
            h.assertTrue(a.key(inv.getItem(1)) && !a.matches(inv.getItem(1)),"separate sealed reliquary");
            h.assertTrue(a.vault.getItem(4).is(Items.NETHERITE_SWORD) && a.vault.stillValid(p),"holder vault");
            a.vault.removeItem(4,1);
            var reload=Aratix.load(a.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
            h.assertTrue(reload.vault.getItem(4).isEmpty() && reload.vault.getItem(0).is(Items.NETHERITE_HELMET)
                    && !reload.vault.canPlaceItem(4,new ItemStack(Items.DIRT)),"crimson vault persists withdrawals");
            var gem=inv.getItem(0);
            h.assertTrue(a.matches(gem) && !a.matches(new ItemStack(WinterRegistries.ARATIX.get())),"ignore unsealed item");
            for(boolean dive:new boolean[]{true,false}) {
                var z=new net.minecraft.world.entity.monster.Zombie(h.getLevel());
                z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
                for(var piece:java.util.List.of(Items.NETHERITE_BOOTS,Items.NETHERITE_LEGGINGS,Items.NETHERITE_CHESTPLATE,Items.NETHERITE_HELMET)) {
                    var stack=new ItemStack(piece);
                    stack.enchant(p.registryAccess().holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION),4);
                    z.setItemSlot(z.getEquipmentSlotForItem(stack),stack);
                }
                z.tick();
                Aratix.strike(p,z,dive);
                float hearts=(20-z.getHealth())*.5f;
                WinterSmp.LOGGER.info("Aratix dive={} Protection IV hearts={}",dive,hearts);
                h.assertTrue(Math.abs(hearts-(dive?3:3.3))<.12,"mitigated hearts "+hearts);
                z.discard();
            }
            var one=h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,new BlockPos(1,2,1));
            var two=h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,new BlockPos(2,2,1));
            a.linkTargets(p,java.util.Set.of(one.getUUID(),two.getUUID()),h.getLevel().getGameTime());
            float before=one.getHealth(), other=two.getHealth();
            one.hurt(p.damageSources().generic(),6);
            float direct=before-one.getHealth(), shared=other-two.getHealth();
            h.assertTrue(direct>0 && Math.abs(direct*.5f-shared)<.001,"shared damage "+direct+" -> "+shared);
            one.discard();
            two.discard();
            var miss=new Aratix.Flight(p);
            miss.windup=0;
            var ground=p.blockPosition().below();
            h.getLevel().setBlockAndUpdate(ground,Blocks.STONE.defaultBlockState());
            p.setOnGround(true);
            p.setXRot(85);
            h.assertTrue(miss.advance(a,0) && miss.impacts==0 && p.getDeltaMovement().y==0
                    && p.getDeltaMovement().horizontalDistance()>1.6,"skim floor without spending a rebound");
            p.setXRot(-30);
            h.assertTrue(miss.advance(a,1) && p.getDeltaMovement().y>0,"can steer off the floor");
            for(int count=1;count<=3;count++) {
                boolean more=miss.rebound(new net.minecraft.world.phys.Vec3(1,-1,0));
                h.assertTrue(more==(count<3) && p.getDeltaMovement().y>1.19 && p.getDeltaMovement().x<0,
                        "rebound including final impact "+count);
            }
            var friend=candidate(h,"red_ally");
            Teams.assign(p.server,p.getUUID(),"red_caster",TeamId.RED);
            Teams.assign(p.server,friend.getUUID(),"red_ally",TeamId.RED);
            h.assertTrue(!Aratix.enemy(p,friend),"allies excluded");
            Teams.assign(p.server,p.getUUID(),"red_caster",null);
            Teams.assign(p.server,friend.getUUID(),"red_ally",null);
            inv.setItem(1,new ItemStack(ModRegistries.HYPERCROWN.get()));
            h.assertTrue(!a.held(p),"Crown disables Aratix");
        } finally {
            a.vault=null;
            a.clearTransient();
            a.seal=null;
            inv.clearContent();
        }
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void testHuntKit(GameTestHelper h) {
        var p=candidate(h,"test_kit");
        var d=new DivineData();
        h.assertTrue(DivineCommands.giveTest(p,d) && d.host(p.getUUID()) && d.vault!=null
                && p.getOffhandItem().is(WinterRegistries.DIVINITAS.get())
                && p.getInventory().getItem(8).is(WinterRegistries.RELIQUARY.get())
                && p.getMainHandItem().is(Items.NETHERITE_SWORD),"test gear");
        h.assertTrue(!DivineCommands.giveTest(p,d),"no repeat grant");
        var copy=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        FallenRelics.drop(p,copy);
        h.assertTrue(DivineCommands.resetTest(p.server,copy) && Trials.open(copy) && copy.fallen==null
                && copy.vault==null && copy.quests.isEmpty(),"reset after drop and reload");
        copy.phase=DivineData.Phase.HUNT;
        h.assertTrue(!DivineCommands.resetTest(p.server,copy),"protect normal hunt");
        h.succeed();
    }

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
        d.playedMs=DivineData.MIN_PLAY_MS-50;
        d.samplePlay(5000200);
        h.assertTrue(d.playedMs==DivineData.MIN_PLAY_MS && d.complete(100) && !d.complete(99),"cap and deadline");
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
        var id=p.getUUID();
        h.assertTrue(CrownSpawn.hint(id,10).equals(CrownSpawn.hint(id,10))
                && !CrownSpawn.hint(id,10).equals(CrownSpawn.hint(id,11)),"daily clue");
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
            Trials.reveal(p,d,d.quests.get(p.getUUID()),Long.MAX_VALUE);
            h.assertTrue(Journal.page(p,d).action()==2,"first offering at shrine");
            var token=p.getOffhandItem().copy();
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
            h.assertTrue(!GemDuplicates.verified(server,original) && GemDuplicates.verified(server,b.getMainHandItem())
                    && !GemDuplicates.sameGem(original,b.getMainHandItem()),"only the refund is spendable");
            original.set(ModRegistries.GEM_IDENTITY.get(),b.getMainHandItem().get(ModRegistries.GEM_IDENTITY.get()));
            h.assertTrue(ItemStack.isSameItemSameComponents(original,b.getMainHandItem())
                    && b.getInventory().countItem(original.getItem())==1,"exact gem returned once");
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
            h.assertTrue(Honored.awaken(p,d,101) && !Honored.awaken(p,d,102),"one awakening");
            for(int i:packed) if(inv.getItem(i).is(Items.STONE)) inv.setItem(i,ItemStack.EMPTY);
            h.assertTrue(d.vault.getItem(1).get(net.minecraft.core.component.DataComponents.CONTAINER).stream()
                    .anyMatch(s->s.is(Items.DIAMOND_HELMET)),"original helmet packed");
            for(var slot:DivineArmor.SLOTS) {
                var piece=p.getItemBySlot(slot);
                var r=p.registryAccess();
                var ench=piece.getEnchantments();
                h.assertTrue(ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION))==4
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING))==1
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING))==3
                        && ench.getLevel(r.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.THORNS))==0
                        && piece.get(net.minecraft.core.component.DataComponents.TRIM).material().is(net.minecraft.world.item.armortrim.TrimMaterials.GOLD),
                        "gold armor and enchants "+slot);
            }
            h.assertTrue(inv.getItem(40)==token && inv.countItem(WinterRegistries.DIVINITAS.get())==1,
                    "awakening keeps the same gem");
            h.assertTrue(Teams.of(p)==null && inv.getItem(8).is(WinterRegistries.RELIQUARY.get()),"team exit and kit");
            h.assertTrue(inv.countItem(Items.NETHERITE_SWORD)==1 && d.until==101+48L*3600000,"gear and hunt time");
            h.assertTrue(CrownContest.excluded(p),"no crown inheritance");
            var cards=new java.util.ArrayList<com.hooman.hypercrown.network.TrackerPayload.Card>();
            Honored.tracker(server,cards);
            h.assertTrue(cards.size()==1,"public hunt card");
            h.assertTrue(DivineRules.radius(d)==5 && DivineMoves.chainSeconds(d)==8,"full power before death");
            Teams.assign(server,p.getUUID(),"divine_first",TeamId.RED);
            h.assertTrue(Teams.of(p)==null,"cannot join during hunt");
            d.playedMs=5000;
            var vault=d.vault;
            h.assertTrue(!com.hooman.hypercrown.gem.StarterGems.grant(p,CatastropheGem.FROST_TOPAZ),"late starter while chosen");
            var spare=vault.getItem(19).get(net.minecraft.core.component.DataComponents.CONTAINER).stream().toList();
            var enchants=p.registryAccess();
            var lookup=enchants.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            var savedSword=p.getMainHandItem();
            int maces=0;
            for(var weapon:java.util.List.of(inv.getItem(2),inv.getItem(3))) if(weapon.is(Items.MACE)) {
                maces++;
                var test=weapon.copy();
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,test);
                p.fallDistance=6;
                test.getItem().postHurtEnemy(test,b,p);
                var active=test.getAllEnchantments(lookup);
                long left=com.hooman.wintersmp.mace.Maces.remaining(test);
                h.assertTrue(left>44000 && left<=45000 && active.size()==2
                        && active.getLevel(lookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING))==1
                        && test.getTagEnchantments().size()==4,"kit mace keeps utility only during recharge");
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,test,
                        tag->tag.putLong("WinterSmashReady",1));
                h.assertTrue(test.getAllEnchantments(lookup).size()==4,"all mace enchants return after cooldown");
            }
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,savedSword);
            h.assertTrue(maces==2 && spare.stream().noneMatch(s->s.is(Items.MACE)),"two maces without duplicates");
            h.assertTrue(inv.getItem(4).is(Items.WIND_CHARGE) && inv.getItem(5).is(Items.ENDER_PEARL)
                    && inv.getItem(6).is(Items.GOLDEN_APPLE) && inv.getItem(7).is(Items.WATER_BUCKET)
                    && inv.countItem(Items.TOTEM_OF_UNDYING)==3 && inv.countItem(Items.SPLASH_POTION)==6,"PvP layout");
            h.assertTrue(spare.get(5).getEnchantments().getLevel(enchants.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.BLAST_PROTECTION))==4,"blast spare");
            h.assertTrue(spare.get(15).getEnchantments().getLevel(enchants.holderOrThrow(com.hooman.wintersmp.combat.Lunge.LUNGE))==3,"spear lunge");
            h.assertTrue(spare.get(20).get(net.minecraft.core.component.DataComponents.FIREWORKS).flightDuration()==3,"long flight");
            var heldKey=inv.removeItemNoUpdate(inv.findSlotMatchingItem(ReliquaryItem.key(d.quests.get(p.getUUID()))));
            p.containerMenu.setCarried(heldKey);
            for(int step=0;step<10;step++) ReliquaryItem.reconcile(p,d,true);
            h.assertTrue(p.containerMenu.getCarried()==heldKey && !heldKey.isEmpty() && inv.countItem(heldKey.getItem())==0,"cursor stays stable");
            p.containerMenu.setCarried(ItemStack.EMPTY);
            inv.add(heldKey);
            var patterns=vault.getItem(5).get(net.minecraft.core.component.DataComponents.BANNER_PATTERNS);
            h.assertTrue(patterns!=null && patterns.layers().size()==5,"loom shield");
            for(int slot:new int[]{2,3,6,7,8,9,10,11,14,15,16,17,18,19,20,26}) {
                var contents=vault.getItem(slot).get(net.minecraft.core.component.DataComponents.CONTAINER);
                h.assertTrue(contents!=null && contents.stream().filter(s->!s.isEmpty()).count()==27,"supply box "+slot);
            }
            h.assertTrue(vault.getItem(4).is(Items.NETHERITE_SWORD) && vault.getItem(4)!=inv.getItem(0)
                    && vault.getItem(25).is(Items.WIND_CHARGE),"independent equipment reserves");
            vault.removeItemNoUpdate(4);
            h.assertTrue(!d.complete(d.until) && !Honored.pass(p,p,d,105),"offline time and self kill");
            b.getInventory().setItem(7,new ItemStack(ModRegistries.HYPERCROWN.get()));
            h.assertTrue(!Honored.pass(p,b,d,106) && d.chosen.equals(p.getUUID()),"crown holder cannot inherit");
            b.getInventory().setItem(7,ItemStack.EMPTY);
            for(int i=0;i<36;i++) if(b.getInventory().getItem(i).isEmpty()) b.getInventory().setItem(i,new ItemStack(Items.STONE));
            h.assertTrue(Honored.pass(p,b,d,106) && d.vault==vault && d.playedMs==0 && d.until==101+Honored.HUNT_MS,"handoff");
            h.assertTrue(inv.countItem(Items.BLACK_SHULKER_BOX)==2 && vault.getItem(0).isEmpty()
                    && vault.getItem(1).isEmpty(),"personal boxes stay with original player");
            h.assertTrue(d.pendingKey && d.quests.get(b.getUUID()).pendingGem,"full backpack queues both items");
            b.getInventory().setItem(7,ItemStack.EMPTY);
            Honored.reconcile(b,d);
            h.assertTrue(b.getInventory().getItem(7).is(WinterRegistries.DIVINITAS.get()) && d.pendingKey,"gem first");
            b.getInventory().setItem(8,ItemStack.EMPTY);
            Honored.reconcile(b,d);
            h.assertTrue(inv.countItem(WinterRegistries.DIVINITAS.get())==0 && b.getInventory().countItem(WinterRegistries.RELIQUARY.get())==1,"one owner");
            d.playedMs=DivineData.MIN_PLAY_MS;
            var saved=DivineData.load(d.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            h.assertTrue(p.getUUID().equals(saved.previousHolder) && saved.returnOfferUntil==0,"previous bearer persists without an active offer");
            h.assertTrue(saved.complete(d.until) && !saved.complete(d.until-1) && saved.vault.getItem(4).isEmpty(),"both clocks and vault persist");
            Honored.end(server,d);
            Honored.reconcile(b,d);
            h.assertTrue(d.leftovers.containsKey(b.getUUID()),"wait for space");
            for(int i=0;i<36;i++) if(b.getInventory().getItem(i).is(Items.STONE)) b.getInventory().setItem(i,ItemStack.EMPTY);
            Honored.reconcile(b,d);
            Honored.reconcile(b,d);
            h.assertTrue(b.getInventory().countItem(Items.NETHERITE_HELMET)==0 && b.getInventory().countItem(Items.NETHERITE_SWORD)==0
                    && b.getInventory().countItem(WinterRegistries.RELIQUARY.get())==0,"deliver unclaimed items once");
            d.playedMs=0;
            var solo=candidate(h,"divine_skip");
            d.phase=DivineData.Phase.OPEN;
            d.chosen=null;
            d.quests.clear();
            var entry=new DivineData.Entry(UUID.randomUUID(),solo.getMainHandItem().copy());
            d.quests.put(solo.getUUID(),entry);
            solo.getInventory().setItem(0,Trials.token(entry));
            server.getCommands().performPrefixedCommand(solo.createCommandSourceStack().withPermission(2),"winter honored skip");
            h.assertTrue(d.phase==DivineData.Phase.READY && entry.trials==5 && d.chosen.equals(solo.getUUID()),"solo skip");
            d.packingUntil=0;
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
    public static void singleDivinitas(GameTestHelper h) {
        var p=candidate(h,"gold_test");
        var inv=p.getInventory();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        var gem=WinterRegistries.DIVINITAS.get();
        var token=Trials.token(q);
        for(String name:java.util.List.of("sealed_divinity","unawakened_divinity","divine_destruction")) {
            var data=(CompoundTag)token.save(p.server.registryAccess());
            data.putString("id","wintersmp:"+name);
            var restored=ItemStack.parseOptional(p.server.registryAccess(),data);
            h.assertTrue(ItemStack.isSameItemSameComponents(restored,token),"legacy gem binding "+name);
        }
        inv.setItem(0,token.copyWithCount(2));
        p.getEnderChestInventory().setItem(3,token.copy());
        inv.setItem(9,token.copy());
        inv.setItem(40,Trials.token(new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY)));
        Honored.reconcileGem(p,q,true);
        h.assertTrue(p.getEnderChestInventory().getItem(3).isEmpty(),"stale private storage copy");
        h.assertTrue(inv.countItem(gem)==1 && inv.getItem(0).is(gem),"one valid gem across inventory and offhand");
        inv.setItem(0,ItemStack.EMPTY);
        for(int i=0;i<12;i++) Honored.reconcileGem(p,q,false);
        h.assertTrue(inv.countItem(gem)==0,"no recovery mid-move");
        for(int i=0;i<36;i++) inv.setItem(i,new ItemStack(Items.STONE,64));
        Honored.reconcileGem(p,q,true);
        h.assertTrue(q.pendingGem && inv.countItem(Items.STONE)==36*64,"no overwrites");
        inv.setItem(12,ItemStack.EMPTY);
        Honored.reconcileGem(p,q,false);
        Honored.reconcileGem(p,q,true);
        h.assertTrue(inv.countItem(gem)==1 && Trials.belongs(inv.getItem(12),q) && !q.pendingGem,"recover once");
        p.containerMenu.setCarried(token.copy());
        Honored.reconcileGem(p,null,true);
        h.assertTrue(inv.countItem(gem)==0 && p.containerMenu.getCarried().isEmpty(),"remove expired copies");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void sapphireOath(GameTestHelper h) {
        var p=candidate(h,"sun_sapphire");
        var d=new DivineData();
        d.shrine=p.blockPosition();
        var gem=CatastropheGem.CELESTIAL_SAPPHIRE.stack();
        gem.set(ModRegistries.OWNER.get(),new CrownOwner(p.getUUID(),p.getGameProfile().getName()));
        GemDuplicates.stamp(p.server,gem);
        var inv=p.getInventory();
        inv.setItem(0,gem);
        inv.setItem(1,ItemStack.EMPTY);
        h.assertTrue(!Trials.discover(p,d) && Journal.page(p,d).action()==0,"no oath or invitation before a mace");
        inv.setItem(40,new ItemStack(Items.MACE));
        h.assertTrue(Trials.discover(p,d) && !Trials.discover(p,d) && Journal.page(p,d).action()==1,"one private invitation for an offhand mace");
        h.assertTrue(inv.countItem(Items.WRITTEN_BOOK)==1,"one written invitation");
        inv.setItem(40,ItemStack.EMPTY);
        h.assertTrue("mace".equals(Trials.begin(p,d)) && inv.getItem(0)==gem && d.quests.isEmpty(),"failed oath mutated inventory");
        inv.setItem(1,new ItemStack(Items.MACE));
        h.assertTrue(Vow.hold(p,d)==null && inv.getItem(0).isEmpty(),"offer held outside hotbar");
        var pending=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        h.assertTrue(pending.returns.size()==1 && pending.quests.isEmpty(),"unconfirmed offer recoverable");
        Vow.left(p,d);
        h.assertTrue(inv.countItem(gem.getItem())==1 && d.vow==null,"cancel returns exactly one gem");
        h.assertTrue(Vow.hold(p,d)==null,"second offering after cancellation");
        p.setShiftKeyDown(true);
        for(int i=0;i<150;i++) d.vow.tick(p,d);
        h.assertTrue(d.quests.isEmpty(),"already sneaking must not confirm");
        p.setShiftKeyDown(false);
        d.vow.tick(p,d);
        p.setShiftKeyDown(true);
        for(int i=0;i<59;i++) d.vow.tick(p,d);
        h.assertTrue(d.quests.isEmpty(),"wait for all sixty ticks");
        d.vow.tick(p,d);
        p.setShiftKeyDown(false);
        h.assertTrue(d.vow.broken() && d.quests.size()==1 && Vow.hold(p,d)!=null,"sapphire oath commits once");
        var q=d.quests.get(p.getUUID());
        h.assertTrue(!GemDuplicates.verified(p.server,gem),"surrendered copy still usable");
        var saved=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        var entry=saved.quests.get(p.getUUID());
        h.assertTrue(saved.returns.isEmpty() && entry.book,"committed sacrifice owes book only");
        h.assertTrue(entry.revealAt==p.server.overworld().getGameTime()+231,"reveal survives restart");
        Honored.reconcile(p,saved);
        Honored.reconcileGem(p,entry,true);
        Trials.reveal(p,saved,entry,entry.revealAt-1);
        h.assertTrue(inv.getItem(0).isEmpty() && inv.countItem(WinterRegistries.DIVINITAS.get())==0,"no premature gem");
        for(int i=0;i<36;i++) if(inv.getItem(i).isEmpty()) inv.setItem(i,new ItemStack(Items.STONE));
        inv.setItem(40,new ItemStack(Items.SHIELD));
        Trials.reveal(p,saved,entry,entry.revealAt);
        h.assertTrue(entry.revealAt!=0 && inv.getItem(0).is(Items.STONE),"full inventory waits");
        inv.setItem(4,ItemStack.EMPTY);
        Trials.reveal(p,saved,entry,entry.revealAt);
        Trials.reveal(p,saved,entry,Long.MAX_VALUE);
        h.assertTrue(inv.getItem(0).is(Items.STONE) && inv.getItem(4).is(Items.SHIELD) && Trials.belongs(inv.getItem(40),entry),"preserve replacement");
        h.assertTrue(q.original.is(gem.getItem()) && inv.countItem(gem.getItem())==0
                && inv.countItem(WinterRegistries.DIVINITAS.get())==1 && Trials.belongs(inv.getItem(40),q),"sapphire exchanged once");
        TrialBook.deliver(p,saved,entry);
        h.assertTrue(entry.book,"full inventory keeps trial book pending");
        inv.setItem(5,ItemStack.EMPTY);
        TrialBook.deliver(p,saved,entry);
        TrialBook.deliver(p,saved,entry);
        h.assertTrue(!entry.book && TrialBook.carries(p,entry) && inv.countItem(Items.WRITTEN_BOOK)==1,"one trial book after recovery");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void courtUpgrade(GameTestHelper h) {
        var level=h.getLevel();
        var altar=h.absolutePos(new BlockPos(1,4,1));
        var glass=altar.offset(13,-2,2);
        var changed=altar.offset(13,-2,4);
        var upper=altar.offset(0,21,3);
        var arm=altar.offset(0,-2,3);
        var custom=altar.offset(0,-2,-3);
        level.setBlock(glass,Blocks.TINTED_GLASS.defaultBlockState(),2);
        level.setBlock(changed,Blocks.EMERALD_BLOCK.defaultBlockState(),2);
        level.setBlock(upper,Blocks.BLACK_STAINED_GLASS.defaultBlockState(),2);
        level.setBlock(arm,Blocks.CALCITE.defaultBlockState(),2);
        level.setBlock(custom,Blocks.DIAMOND_BLOCK.defaultBlockState(),2);
        CrownSpawn.upgradeCourt(level,altar);
        var shrineData=new DivineData();
        var oldSite=altar.above(9);
        shrineData.shrine=oldSite;
        level.setBlock(oldSite,Blocks.CRYING_OBSIDIAN.defaultBlockState(),2);
        level.setBlock(altar.above(22),Blocks.LODESTONE.defaultBlockState(),2);
        DivineShrine.connect(level,shrineData,altar.above(22));
        h.assertTrue(shrineData.shrine.equals(altar.above(22)) && level.getBlockState(oldSite).is(Blocks.CRYING_OBSIDIAN),
                "move quest to tower and preserve modified sites");
        h.assertTrue(level.isEmptyBlock(glass) && level.getBlockState(changed).is(Blocks.EMERALD_BLOCK),"only pen glass removed");
        h.assertTrue(level.getBlockState(upper).is(Blocks.BLACK_STAINED_GLASS),"upper tower glass preserved");
        h.assertTrue(level.getBlockState(arm).is(Blocks.POLISHED_ANDESITE)
                && level.getBlockState(custom).is(Blocks.DIAMOND_BLOCK),"only original paving replaced");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void giftDelivery(GameTestHelper h) {
        var a=candidate(h,"gift_sender");
        var b=candidate(h,"gift_receiver");
        var inv=b.getInventory();
        a.getInventory().setItem(0,new ItemStack(Items.DIAMOND,5));
        h.assertTrue(Gifts.offer(a,b)==1,"gift offer");
        for(int i=0;i<36;i++) inv.setItem(i,new ItemStack(Items.STONE));
        h.assertTrue(Gifts.accept(a,b)==0 && a.getMainHandItem().getCount()==5,"full recipient keeps sender stack");
        inv.setItem(3,ItemStack.EMPTY);
        a.getMainHandItem().shrink(1);
        h.assertTrue(Gifts.accept(a,b)==0,"changed stack rejected");
        h.assertTrue(Gifts.offer(a,b)==1 && Gifts.accept(a,b)==1 && Gifts.accept(a,b)==0
                && a.getMainHandItem().isEmpty() && inv.getItem(3).getCount()==4,"single delivery");
        a.getInventory().setItem(0,new ItemStack(WinterRegistries.DIVINITAS.get()));
        h.assertTrue(Gifts.offer(a,b)==0,"bound gem excluded");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void sunlineCombo(GameTestHelper h) {
        var p=candidate(h,"sun_combo");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.phase=DivineData.Phase.HUNT;
        d.chosen=p.getUUID();
        d.quests.put(d.chosen,q);
        d.until=System.currentTimeMillis()+60000;
        p.getInventory().setItem(40,Trials.token(q));
        var target=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(1,2,2));
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        p.moveTo(p.getX(),p.getY()+24,p.getZ(),0,0);
        target.moveTo(p.getX(),p.getY(),p.getZ()+4);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,p.getInventory().removeItemNoUpdate(40));
        var other=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(1,2,2));
        other.moveTo(p.getX()+2,p.getY(),p.getZ()+4);
        var pre=new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(target);
        for(var attacker:new net.minecraft.world.entity.LivingEntity[]{null,other,target}) {
            d.clearMoves();
            d.wardReady=d.chainReady=d.secondReady=0;
            target.invulnerableTime=0;
            target.setDeltaMovement(0,0,0);
            float before=target.getHealth();
            int tick=p.server.getTickCount();
            DivineMoves.cast(p,true,d);
            h.assertTrue(d.wardEnd==tick+30,"ward protects for 1.5 seconds");
            d.wardEnd=tick+1;
            DivineMoves.cast(p,false,d);
            h.assertTrue(d.wardTarget==target && d.linkDue==tick+22,"last-tick chain schedules a 22-tick flight");
            // Simulate the melee/projectile counter recorded during the same ward.
            d.counteredBy=attacker;
            d.wardEnd=tick;
            d.linkDue=tick+1;
            DivineMoves.tick(p,d);
            h.assertTrue(d.wardTarget==target && d.counteredBy==attacker && target.getHealth()==before
                    && target.getDeltaMovement().lengthSqr()<.001,"expired ward retains the pending hit without early damage or movement");
            d.linkDue=tick;
            DivineMoves.tick(p,d);
            h.assertTrue(d.linkDue==0 && target.getHealth()<before,"chain damages on arrival");
            target.tickCount+=99;
            if(attacker!=target) {
                double rise=0;
                for(double vy=target.getDeltaMovement().y;vy>0;vy=(vy-.08)*.98) rise+=vy;
                h.assertTrue(Math.abs(rise-10)<.6,"unmatched or missing parry launches about ten blocks under vanilla gravity");
                target.setDeltaMovement(0,0,0);
                DivineMoves.tether(pre);
                h.assertTrue(target.getDeltaMovement().lengthSqr()<.001,"unmatched parry cannot suspend");
            } else {
                target.setDeltaMovement(0,0,0);
                DivineMoves.tether(pre);
                h.assertTrue(target.getDeltaMovement().y>0,"matching parry still pulls toward the anchor after 99 ticks");
                target.tickCount++;
                target.setDeltaMovement(0,0,0);
                DivineMoves.tether(pre);
                h.assertTrue(target.getDeltaMovement().lengthSqr()<.001,"suspension ends at exactly 100 ticks");
            }
        }
        other.discard();
        for(int clearance=0;clearance<=22;clearance++) {
            for(int t=0;t<DivineFx.HANG_TICKS;t++) {
                double dip=DivineMoves.sag(t,clearance);
                h.assertTrue(dip>=0 && dip<=clearance,"swing within available headroom");
            }
        }
        double height=9+DivineMoves.anchorOffset(1.8)+8-.9;
        double first=DivineMoves.sag(26,height),second=DivineMoves.sag(63,height),last=DivineMoves.sag(99,height);
        h.assertTrue(first>18 && first>second && second>last && last>13,"three diminishing drops");
        h.assertTrue(DivineMoves.sag(45,height)>5 && DivineMoves.sag(82,height)>8,
                "each rebound loses height");
        h.assertTrue(d.chainReady>0 && d.wardReady>0,"threading spends both abilities");
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.secondReady==0,"ward cannot bypass cooldown twice");
        DivineMoves.bind(p,d,target,false);
        d.nextInput=0;
        target.invulnerableTime=0;
        DivineMoves.cast(p,false,d);
        h.assertTrue(target.getDeltaMovement().z<-.9 && d.secondReady>0,"follow-up breaks sky tether and reels");
        d.clearMoves();
        d.wardReady=d.chainReady=d.secondReady=0;
        target.invulnerableTime=0;
        p.getInventory().setItem(40,p.getInventory().removeItemNoUpdate(p.getInventory().selected));
        DivineMoves.cast(p,true,d);
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.groundWard && d.linkDue==p.server.getTickCount()+22,"offhand chain also waits for arrival");
        var fixedRing=d.wardCenter;
        p.getInventory().setItem(8,p.getInventory().removeItemNoUpdate(40));
        p.getInventory().setItem(0,new ItemStack(Items.DIAMOND_SWORD));
        p.moveTo(p.getX()+4,p.getY(),p.getZ()-3,110,0);
        DivineMoves.tick(p,d);
        h.assertTrue(d.linkDue!=0 && fixedRing.equals(d.wardCenter) && d.groundWard,
                "moving, turning and swapping to a sword preserves a fired offhand link");
        DivineMoves.tether(pre);
        h.assertTrue(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)>0,"no pin in flight");
        d.linkDue=p.server.getTickCount();
        DivineMoves.tick(p,d);
        DivineMoves.tether(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(target));
        h.assertTrue(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)==0,
                "offhand ward then chain blocks jumps");
        h.assertTrue(target.getDeltaMovement().lengthSqr()<.001,"ground combo holds before release");
        target.tickCount+=20;
        DivineMoves.tether(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(target));
        h.assertTrue(target.getDeltaMovement().y>.5 && target.getDeltaMovement().z<-.2,"delayed arc toward caster");
        target.tickCount+=21;
        DivineMoves.tether(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(target));
        h.assertTrue(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)>0,"pin expires");
        target.discard();
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void chainRouting(GameTestHelper h) {
        // NeoForge's default FakePlayer disallows all PvP. Model an opposing player in this fixture.
        var p=new net.neoforged.neoforge.common.util.FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"route")) {
            @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
                return other!=this && !isAlliedTo(other);
            }
        };
        p.moveTo(h.absolutePos(new BlockPos(1,2,1)),0,0);
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.phase=DivineData.Phase.HUNT;
        d.chosen=p.getUUID();
        d.quests.put(d.chosen,q);
        d.until=System.currentTimeMillis()+60000;
        p.getInventory().setItem(40,Trials.token(q));
        p.moveTo(p.getX(),p.getY()+35,p.getZ(),0,0);
        var eye=p.getEyePosition();
        var normal=p.getLookAngle();
        var center=eye.add(normal.scale(1.5));
        h.assertTrue(DivineMoves.throughRing(center,normal,eye,normal,.6),"point blank through ring");
        h.assertTrue(!DivineMoves.throughRing(center,normal,eye,normal.add(.6,0,0).normalize(),10),"outside ring");
        h.assertTrue(!DivineMoves.throughRing(center,normal,eye,normal.scale(-1),10),"behind ring");
        p.setOnGround(true);
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.chainReady==0,"empty horizontal grounded cast is free");
        p.setOnGround(false);
        d.nextInput=0;
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.chainReady>0 && p.getDeltaMovement().z>1,"open air grapples forward");
        d.clearMoves();
        d.chainReady=0;
        var target=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(1,2,2));
        target.moveTo(p.getX(),p.getY(),p.getZ()+16);
        p.setDeltaMovement(0,0,0);
        p.setShiftKeyDown(true);
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.pullTarget==target && p.getDeltaMovement().z>2,"crouched cast reels caster");
        p.setDeltaMovement(0,0,0);
        DivineMoves.tick(p,d);
        h.assertTrue(p.getDeltaMovement().z>2,"pull persists over several ticks");
        target.discard();
        DivineMoves.tick(p,d);
        h.assertTrue(d.pullTarget==null,"removed target stops pull");
        d.nextInput=0;
        DivineMoves.cast(p,true,d);
        h.assertTrue(d.wardTarget==null,"a previous chain cannot bind retroactively");
        var from=d.wardCenter.subtract(d.wardNormal);
        var to=d.wardCenter.add(d.wardNormal);
        h.assertTrue(!DivineMoves.boost(p,d,to,from),"incoming charge cannot self-boost");
        for(var direction:new net.minecraft.world.phys.Vec3[]{normal,new net.minecraft.world.phys.Vec3(1,-1,1).normalize(),
                new net.minecraft.world.phys.Vec3(0,-1,0),new net.minecraft.world.phys.Vec3(0,1,0)}) {
            d.wardNormal=direction;
            d.wardCenter=p.getEyePosition().add(direction.scale(1.5));
            d.wardEnd=p.server.getTickCount()+DivineFx.WARD_ACTIVE;
            from=d.wardCenter.subtract(direction);
            to=d.wardCenter.add(direction);
            h.assertTrue(DivineMoves.boost(p,d,from,to) && d.counteredBy==null
                    && p.getDeltaMovement().distanceToSqr(direction.scale(-2.5))<1e-8,
                    "reverse dash follows impact pitch and yaw without counter credit");
            h.assertTrue(!DivineMoves.boost(p,d,from,to),"one boost per ward");
        }
        d.wardReady=0;
        d.nextInput=0;
        DivineMoves.cast(p,true,d);
        var other=candidate(h,"wind_target");
        other.moveTo(p.getX(),p.getY(),p.getZ()+2);
        d.wardTarget=other;
        d.groundWard=true;
        boolean oldPvp=p.server.isPvpAllowed();
        try {
            p.server.setPvpAllowed(true);
            other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            DivineMoves.bind(p,d,other,true);
            DivineMoves.tether(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(other));
            h.assertTrue(other.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)==0,
                    "linked survival target cannot jump: "+p.server.isPvpAllowed()+" "+p.canHarmPlayer(other)+" "+p.hasLineOfSight(other));
        } finally {
            p.server.setPvpAllowed(oldPvp);
        }
        h.assertTrue(!other.getCooldowns().isOnCooldown(Items.WIND_CHARGE),"grounding alone leaves wind available");
        DivineMoves.resolveWard(p,d,p);
        h.assertTrue(!other.getCooldowns().isOnCooldown(Items.WIND_CHARGE),"unrelated attacker cannot trigger wind lock");
        DivineMoves.resolveWard(p,d,other);
        h.assertTrue(other.getCooldowns().isOnCooldown(Items.WIND_CHARGE),"linked attacker gets wind lock");
        h.assertTrue(other.getCooldowns().getCooldownPercent(Items.WIND_CHARGE,99)>0
                && other.getCooldowns().getCooldownPercent(Items.WIND_CHARGE,100)==0,"wind lock lasts five seconds");
        other.getCooldowns().addCooldown(Items.WIND_CHARGE,200);
        DivineMoves.resolveWard(p,d,other);
        h.assertTrue(other.getCooldowns().getCooldownPercent(Items.WIND_CHARGE,120)>0,"longer wind lock preserved");
        d.clearMoves();
        DivineMoves.tether(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(other));
        h.assertTrue(other.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)>0,"cleanup releases pin");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void forgiveOne(GameTestHelper h) {
        var a=candidate(h,"forgive_a");
        var b=candidate(h,"forgive_b");
        var c=candidate(h,"forgive_c");
        Combat.tag(a,b);
        Combat.tag(c,b);
        h.assertTrue(Combat.forgive(a,b) && Combat.inCombat(b) && Combat.inCombat(a),"third party remains");
        h.assertTrue(Combat.forgive(c,b) && !Combat.inCombat(b) && Combat.inCombat(c),"one way release");
        h.assertTrue(Combat.forgive(b,a) && !Combat.inCombat(a) && !Combat.forgive(a,b),"mutual release");
        Combat.end(c);
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void fallenPair(GameTestHelper h) {
        var p=candidate(h,"lost_pair");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.phase=DivineData.Phase.HUNT;
        d.chosen=p.getUUID();
        d.quests.put(d.chosen,q);
        d.vault=new ReliquaryItem.Vault(d);
        d.vault.setItem(12,new ItemStack(Items.DIAMOND));
        p.getInventory().setItem(40,Trials.token(q));
        p.getInventory().setItem(8,ReliquaryItem.key(q));
        FallenRelics.drop(p,d);
        var copy=DivineData.load(d.save(new CompoundTag(),p.registryAccess()),p.registryAccess());
        h.assertTrue(copy.fallen!=null && copy.fallen.pos.equals(p.position()) && !copy.host(p.getUUID()),"drop persists");
        h.assertTrue(p.getOffhandItem().isEmpty() && p.getInventory().getItem(8).isEmpty(),"no held copies");
        var next=candidate(h,"collector");
        copy.fallen.claim(next,copy);
        Honored.reconcile(next,copy);
        h.assertTrue(copy.host(next.getUUID()) && next.getInventory().countItem(WinterRegistries.DIVINITAS.get())==1
                && next.getInventory().countItem(WinterRegistries.RELIQUARY.get())==1
                && copy.vault.getItem(12).is(Items.DIAMOND),"pickup once with remaining contents");
        FallenRelics.release(next,copy);
        var pair=copy.fallen;
        h.assertTrue(pair!=null && !copy.host(next.getUUID()),"voluntary release");
        FallenRelics.release(next,copy);
        h.assertTrue(copy.fallen==pair,"second release cannot duplicate");
        pair.claim(next,copy);
        h.assertTrue(copy.host(next.getUUID()) && next.getInventory().countItem(WinterRegistries.DIVINITAS.get())==1
                && next.getInventory().countItem(WinterRegistries.RELIQUARY.get())==1,"owner recovery");
        h.assertTrue(CrownSpawn.wood("snowy_taiga").equals("spruce") && CrownSpawn.wood("forest").equals("oak")
                && CrownSpawn.wood("dark_forest").equals("dark_oak"),"court palette");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void glidingChains(GameTestHelper h) {
        var p=candidate(h,"glide_test");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.quests.put(p.getUUID(),q);
        d.chosen=p.getUUID();
        d.until=System.currentTimeMillis()+60000;
        d.phase=DivineData.Phase.HUNT;
        p.getInventory().setItem(40,Trials.token(q));
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new ItemStack(Items.ELYTRA));
        var floor=h.absolutePos(new BlockPos(1,1,1));
        p.serverLevel().setBlockAndUpdate(floor,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        // The test enclosure's barrier ceiling otherwise intercepts the downward cast.
        for(int dy=1;dy<=12;dy++) p.serverLevel().setBlockAndUpdate(floor.above(dy),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        p.moveTo(floor.getX()+.5,floor.getY()+10,floor.getZ()+.5,0,90);
        p.setOnGround(false);
        p.startFallFlying();
        DivineMoves.cast(p,false,d);
        DivineMoves.tick(p,d);
        h.assertTrue(p.isFallFlying() && p.getDeltaMovement().y < -.5 && !d.slamming && d.landingEnd==0
                && d.chainReady>0 && d.secondReady==0,"first dive stays in flight "+p.isFallFlying()+" "+p.getDeltaMovement()+" "+d.chainReady+" "+d.landingEnd+" "+p.getLookAngle());
        DivineMoves.cast(p,false,d);
        h.assertTrue(d.secondReady==0,"held input respects debounce");
        d.nextInput=0;
        DivineMoves.cast(p,false,d);
        h.assertTrue(p.isFallFlying() && d.secondReady>0,"second chain works in flight");
        p.setShiftKeyDown(true);
        d.nextInput=0;
        DivineMoves.cast(p,false,d);
        h.assertTrue(p.isFallFlying(),"empty charges cannot force a landing");
        d.chainReady=d.nextInput=0;
        DivineMoves.cast(p,false,d);
        h.assertTrue(!p.isFallFlying() && d.slamming && d.reboundQueued,"crouched dive queues rebound");
        p.setPos(p.getX(),floor.getY()+1,p.getZ());
        p.setOnGround(true);
        DivineMoves.tick(p,d);
        h.assertTrue(p.getDeltaMovement().y>1.7,"dive rebounds on landing");
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void chainProtection(GameTestHelper h) {
        var attacker=candidate(h,"chain_tester");
        for(boolean pin:new boolean[]{false,true}) for(int distance:new int[]{5,40})
        for(int tier=-1;tier<5;tier++) {
            var dummy=new net.minecraft.world.entity.monster.Zombie(h.getLevel());
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
            var pieces=switch(tier) {
                case -1 -> java.util.List.<net.minecraft.world.item.Item>of();
                case 0 -> java.util.List.of(Items.IRON_BOOTS,Items.IRON_LEGGINGS,Items.IRON_CHESTPLATE,Items.IRON_HELMET);
                case 1,3 -> java.util.List.of(Items.DIAMOND_BOOTS,Items.DIAMOND_LEGGINGS,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_HELMET);
                default -> java.util.List.of(Items.NETHERITE_BOOTS,Items.NETHERITE_LEGGINGS,Items.NETHERITE_CHESTPLATE,Items.NETHERITE_HELMET);
            };
            for(var item:pieces) {
                var stack=new ItemStack(item);
                if(tier>=2) stack.enchant(attacker.registryAccess().holderOrThrow(
                        net.minecraft.world.item.enchantment.Enchantments.PROTECTION),tier==2?2:4);
                dummy.setItemSlot(dummy.getEquipmentSlotForItem(stack),stack);
            }
            dummy.tick();
            DivineMoves.hitChain(attacker,dummy,distance,false,false);
            float single=(20-dummy.getHealth())/2;
            if(distance==40) {
                float expected=new float[]{6,5,4.5f,3.95833f,3.58333f,3.5f}[tier+1];
                h.assertTrue(Math.abs(single-expected)<.01,"opener tier "+tier+" "+single);
            }
            DivineMoves.hitChain(attacker,dummy,distance,true,pin);
            float dealt=(20-dummy.getHealth())/2;
            WinterSmp.LOGGER.info("tier={} pin={} range={} opener={} combo={}",tier,pin,distance,single,dealt);
            h.assertTrue(tier<=1 ? !dummy.isAlive() : dealt<10 && dealt>=5.7,"gear scaling "+tier+" "+dealt);
            dummy.discard();
        }
        for(int sign:new int[]{-1,1}) {
            var v=DivineMoves.tow(new net.minecraft.world.phys.Vec3(3,sign*10,0),false);
            h.assertTrue(v.y*sign>3 && v.x>0,"full vertical reel");
        }
        var protection=attacker.registryAccess().holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
        for(boolean diamond:new boolean[]{true,false}) {
            var target=new net.minecraft.world.entity.monster.Zombie(h.getLevel());
            target.setNoAi(true);
            target.moveTo(attacker.position());
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
            var gear=diamond?java.util.List.of(Items.DIAMOND_BOOTS,Items.DIAMOND_LEGGINGS,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_HELMET):
                    java.util.List.of(Items.NETHERITE_BOOTS,Items.NETHERITE_LEGGINGS,Items.NETHERITE_CHESTPLATE,Items.NETHERITE_HELMET);
            for(var item:gear) {
                var stack=new ItemStack(item);
                stack.enchant(protection,4);
                target.setItemSlot(target.getEquipmentSlotForItem(stack),stack);
            }
            target.tick();
            h.assertTrue(target.getArmorValue()==20,"full armor loaded");
            for(int i=0;i<2;i++) h.assertTrue(DivineMoves.hitChain(attacker,target,56,false,false),"both chains connect");
            float hearts=(20-target.getHealth())/2;
            WinterSmp.LOGGER.info("Two Sunline hits vs Prot IV {}: {} hearts",diamond?"diamond":"netherite",hearts);
            h.assertTrue(Math.abs(hearts-(diamond?7.16667:7))<.01,"double chain mitigation: "+hearts);
            if(!diamond) for(boolean pin:new boolean[]{false,true}) for(int distance:new int[]{5,20,40}) {
                target.setHealth(20);
                DivineMoves.hitChain(attacker,target,distance,false,false);
                DivineMoves.hitChain(attacker,target,distance,true,pin);
                float total=(20-target.getHealth())/2;
                WinterSmp.LOGGER.info("Combo pin={} distance={} hearts={}",pin,distance,total);
                h.assertTrue(total>=6 && total<=7.5 && Math.abs(total-(distance==40?(pin?7.5:7):distance==20?(pin?7.024:6.524):(pin?6.62656:6.12656)))<.01,"combo damage "+total);
            }
            target.discard();
        }
        h.succeed();
    }

    @GameTest(template="test_floor",batch="winter_divine")
    public static void moveBalance(GameTestHelper h) {
        h.assertTrue(DivineMoves.chainDamage(2)==32 && DivineMoves.chainDamage(22.5)==35.5f
                && DivineMoves.chainDamage(40)==39 && DivineMoves.chainDamage(56)==39,"chain falloff");
        h.assertTrue(DivineMoves.chainSeconds(new DivineData())==8 && DivineMoves.wardSeconds(new DivineData())==10,"hunt cooldowns");
        var up=DivineMoves.launch(new net.minecraft.world.phys.Vec3(0,1,0),40,false,false);
        var far=DivineMoves.launch(new net.minecraft.world.phys.Vec3(1,0,0),40,false,false);
        var bounce=DivineMoves.rebound(new net.minecraft.world.phys.Vec3(-.65,-2,.35),45,false);
        var forward=new net.minecraft.world.phys.Vec3(0,0,1);
        var center=forward.scale(1.5);
        var origin=net.minecraft.world.phys.Vec3.ZERO;
        h.assertTrue(DivineMoves.crossing(center,forward,forward.scale(5),origin)!=null,"front crossing");
        h.assertTrue(DivineMoves.crossing(center,forward,origin,forward.scale(5))==null,"rear passes");
        h.assertTrue(DivineMoves.crossing(center,forward,forward.scale(5).add(1.5,0,0),origin.add(1.5,0,0))!=null,"three-block disk includes its rim");
        h.assertTrue(DivineMoves.crossing(center,forward,forward.scale(5).add(1.1,1.1,0),origin.add(1.1,1.1,0))==null,"disk excludes square corners");
        h.assertTrue(DivineMoves.crossing(center,forward,forward.scale(5).add(1.51,0,0),origin.add(1.51,0,0))==null,"outside disk");
        double previous=0;
        for(int distance:new int[]{5,8,13,20,30,40,50,56}) {
            var pull=DivineMoves.launch(forward,distance,false,false);
            h.assertTrue(pull.z>previous && pull.z<=3.8,"distance scaling at "+distance);
            previous=pull.z;
        }
        var shortPull=DivineMoves.launch(forward,8,false,false);
        h.assertTrue(shortPull.z>1 && shortPull.z<1.3,"controlled close pull");
        var turn=DivineMoves.redirect(shortPull,new net.minecraft.world.phys.Vec3(2,0,-2));
        h.assertTrue(turn.x>.9 && turn.z>=shortPull.z && turn.y==shortPull.y,"redirect on second chain");
        var kick=DivineMoves.aimRebound(null,0,0,false);
        var angled=DivineMoves.aimRebound(null,0,45,false);
        h.assertTrue(angled.z>2 && angled.z<kick.z && angled.y==kick.y,"pitch controls distance only");
        var running=DivineMoves.rebound(forward.scale(2),0,false);
        h.assertTrue(kick.z>3.19 && running.z>3.84 && running.y==kick.y,"independent launch plus momentum");
        h.assertTrue(DivineMoves.rebound(forward.scale(4),0,false).horizontalDistance()<=3.851,"bounce cap");
        h.assertTrue(DivineMoves.rebound(null,0,true).horizontalDistance()==0,"weakened movement unchanged");
        h.assertTrue(up.y>2.5 && far.x>3 && far.x<3.9,"long grapple launch");
        h.assertTrue(bounce.x<-.65 && bounce.z>.35 && bounce.y>1.7,"directional bounce");
        double height=0;
        for(double vy=bounce.y;vy>0;vy=(vy-.08)*.98) height+=vy;
        h.assertTrue(height>=15 && height<=17,"vanilla rebound height: "+height);
        var p=candidate(h,"sun_test");
        var d=new DivineData();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.quests.put(p.getUUID(),q);
        d.chosen=p.getUUID();
        d.until=System.currentTimeMillis()+60000;
        p.getInventory().setItem(40,Trials.token(q));
        h.assertTrue(!DivineMoves.equipped(p,d),"no powers in trials");
        d.phase=DivineData.Phase.HUNT;
        h.assertTrue(DivineMoves.equipped(p,d),"bound offhand");
        p.setOnGround(true);
        p.setShiftKeyDown(false);
        d.airborne=true;
        d.grapplePeak=p.getY()+7;
        d.landingEnd=p.server.getTickCount()+10;
        p.setOnGround(false);
        p.setShiftKeyDown(true);
        var drift=new net.minecraft.world.phys.Vec3(.7,-.3,.4);
        p.setDeltaMovement(drift);
        DivineMoves.tick(p,d);
        h.assertTrue(p.getDeltaMovement().equals(drift) && !d.slamming,"sneaking cannot force a dive");
        p.setOnGround(true);
        p.setShiftKeyDown(false);
        d.grapplePeak=p.getY()+5.99;
        d.slamming=d.airborne=d.reboundQueued=true;
        d.landingEnd=p.server.getTickCount()+10;
        d.chainReady=System.currentTimeMillis()+10000;
        DivineMoves.tick(p,d);
        h.assertTrue(d.reboundEnd==0 && d.chainReady>0 && !d.slamming,"short jump cannot rebound or refund");
        d.grapplePeak=p.getY()+6;
        d.slamming=d.airborne=true;
        d.landingEnd=p.server.getTickCount()+10;
        d.chainReady=System.currentTimeMillis()+10000;
        DivineMoves.tick(p,d);
        h.assertTrue(!d.slamming && d.landingEnd==0 && d.reboundEnd==0
                && d.chainReady==0,"standing slam refunds without a bounce");
        var floor=h.absolutePos(new BlockPos(1,1,1));
        p.serverLevel().setBlockAndUpdate(floor,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        // The test enclosure's barrier ceiling otherwise intercepts the downward cast.
        for(int dy=1;dy<=12;dy++) p.serverLevel().setBlockAndUpdate(floor.above(dy),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

        for(int i=0;i<2;i++) {
            p.moveTo(floor.getX()+.5,floor.getY()+9,floor.getZ()+.5,0,90);
            p.setOnGround(false);
            p.setShiftKeyDown(true);
            long first=System.currentTimeMillis()+8000;
            d.chainReady=first;
            d.nextInput=0;
            DivineMoves.cast(p,false,d);
            h.assertTrue(d.secondReady>0 && d.reboundQueued,"downward Shift cast queues rebound "+i);
            p.setShiftKeyDown(false);
            p.setPos(p.getX(),floor.getY()+1,p.getZ());
            p.setOnGround(true);
            p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            DivineMoves.tick(p,d);
            h.assertTrue(!d.reboundQueued && p.getDeltaMovement().y>1.7 && p.getDeltaMovement().z>0 && p.getDeltaMovement().z<.5,"looking down limits drift");
            h.assertTrue(d.chainReady==first && (i==0?d.secondReady==0:d.secondReady>0),"only two refunds per cooldown");
        }
        p.getInventory().setItem(40,Trials.token(new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY)));
        h.assertTrue(!DivineMoves.equipped(p,d),"foreign gem");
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
}
