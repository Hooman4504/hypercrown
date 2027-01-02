package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.ManifestPayload;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.UUID;
import static com.hooman.wintersmp.honored.DivineData.*;
import static com.hooman.wintersmp.honored.Honored.*;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class DivineRules {
    private DivineRules() {}
    public static boolean independent(MinecraftServer server, UUID id) {
        var d = DivineData.get(server);
        return d.phase==Phase.HUNT && id.equals(d.chosen);
    }

    static boolean temporary(ItemStack s) {
        return s.is(WinterRegistries.MANDATE.get()) && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY)
                .copyTag().hasUUID("divineRun");
    }
    public static boolean bound(ItemStack s) { return s.getItem() instanceof DivinityItem || s.getItem() instanceof ReliquaryItem || temporary(s); }

    static int radius(DivineData d) { return d.weakened ? 3 : 5; }

    static void use(ServerPlayer p, ItemStack s) {
        DivineData d=DivineData.get(p.server);
        var q=d.quests.get(p.getUUID());
        if (!Trials.belongs(s,q) || p.isSpectator() || !p.isAlive()) return;
        if (d.phase!=Phase.HUNT) {
            Journal.act(p,0);
            return;
        }
        long now=System.currentTimeMillis();
        if (!d.host(p.getUUID()) || d.complete(now) || !s.is(WinterRegistries.DIVINITAS.get())) return;
        DivineMoves.cast(p,false);
    }

    static void slam(ServerPlayer p,DivineData d) {
        com.hooman.wintersmp.network.DivineFx.send(p,com.hooman.wintersmp.network.DivineFx.SLAM,p.position(),p.position());
        int r=radius(d);

        d.setDirty();

        for (LivingEntity target : p.serverLevel().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(r))) {
            if (target==p || p.isAlliedTo(target) || !target.isAlive() || target.isSpectator() || target.distanceToSqr(p)>r*r
                    || !p.hasLineOfSight(target) || !target.isPushable()) continue;
            if (target instanceof ServerPlayer foe && (foe.isCreative() || !p.server.isPvpAllowed() || !p.canHarmPlayer(foe))) continue;
            if (target instanceof ServerPlayer foe) com.hooman.wintersmp.combat.Combat.tag(p,foe);
            double distance=target.distanceTo(p);
            float damage=(float)(8-5*distance/r);
            if(!target.hurt(p.damageSources().playerAttack(p),damage)) continue;
            if(distance<=2.5 && target instanceof ServerPlayer victim)
                victim.getCooldowns().addCooldown(net.minecraft.world.item.Items.WIND_CHARGE,100);
            target.setDeltaMovement(0,d.weakened ? .46 : .78,0);
            target.hurtMarked=true;
        }
        for (int i=0;i<48;i++) {
            double a=i*Math.PI/24;
            p.serverLevel().sendParticles(ParticleTypes.END_ROD,p.getX()+r*Math.cos(a),p.getY()+.65,
                    p.getZ()+r*Math.sin(a),1,0,.08,0,.02);
        }
    }

    public static boolean sanctuary(ServerPlayer p) {
        var d=DivineData.get(p.server);
        return d.phase==Phase.CEREMONY && circle(d,p);
    }

    private static boolean circle(DivineData d, Entity e) {
        return e!=null && e.level().dimension()==Level.OVERWORLD && d.altar!=null
                && Math.abs(e.getX()-d.altar.getX()-.5)<=18 && Math.abs(e.getZ()-d.altar.getZ()-.5)<=18
                && Math.abs(e.getY()-d.altar.getY())<=40;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void damage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity().level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var d=DivineData.get(level.getServer());
        if (d.phase!=Phase.CEREMONY) return;
        var source=e.getSource().getEntity();
        if (e.getEntity() instanceof ServerPlayer && (circle(d,e.getEntity()) || circle(d,source))
                || d.tick>=Manifestation.GATHER && source instanceof ServerPlayer sp && d.host(sp.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent public static void resetGuide(net.neoforged.neoforge.event.server.ServerStartingEvent e) {
        Guide.restart();
        RemoteShrine.restart();
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if(p.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME))==0)
            CrownSpawn.arrive(p);
        var d=DivineData.get(p.server);
        if(p.isCreative()) reconcileGem(p,d.quests.get(p.getUUID()),true);
        ReliquaryItem.reconcile(p,d,true);
        reconcile(p,d);
        if (d.phase==Phase.OPEN) {
            DivineShrine.find(p.server.overworld(),d);
        }
        if (d.phase==Phase.CEREMONY && d.tick<Manifestation.GATHER)
            p.sendSystemMessage(msg("gather",(Manifestation.GATHER-d.tick+19)/20));
        else if (d.live()) PacketDistributor.sendToPlayer(p,new ManifestPayload(d.chosen,d.altar,
                d.phase==Phase.HUNT ? Manifestation.END+100 : d.tick));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var d=DivineData.get(p.server);
        Vow.left(p,d);
        Guide.left(p);
        if (p.getUUID().equals(d.chosen)) {
            d.returnOfferUntil=0;
            d.clearMoves();
            d.samplePlay(0);
        }
        if (p.getUUID().equals(d.chosen) && d.phase==Phase.CEREMONY) cancel(p.server,d);
        if (p.getUUID().equals(d.fighter)) DivineArena.reset(p.server,d,false);
    }

    static void weaken(DivineData d) {
        d.weakened=true;
        d.rearm=true;
        d.setDirty();
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void beforeQualityLoss(LivingDeathEvent event) {
        if(event.isCanceled() || !(event.getEntity() instanceof ServerPlayer victim)
                || !(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || victim==attacker || victim.isSpectator() || victim.isCreative()) return;
        var d=DivineData.get(victim.server);
        if(d.phase==Phase.HUNT && d.host(attacker.getUUID()) && !d.complete(System.currentTimeMillis()))
            Restoration.fallen(victim);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void death(LivingDeathEvent e) {
        if (e.isCanceled() || e.getEntity().level().isClientSide) return;
        var d=DivineData.get(e.getEntity().getServer());
        if (DivineArena.guard(e.getEntity())) DivineArena.killed(e.getEntity(),e.getSource().getEntity(),d);
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if(d.phase==Phase.HUNT && e.getSource().getEntity() instanceof ServerPlayer victor
                && victor!=p && d.host(victor.getUUID()) && !d.complete(System.currentTimeMillis()))
            broadcast(p.server,"victory",victor.getName(),p.getName());
        if (p.getUUID().equals(d.chosen)) {
            d.returnOfferUntil=0;
            d.clearMoves();
            d.samplePlay(0);
        }
        if (p.getUUID().equals(d.chosen) && d.phase==Phase.CEREMONY) cancel(p.server,d);
        if (p.getUUID().equals(d.fighter)) DivineArena.reset(p.server,d,false);
        if(d.phase==Phase.HUNT && d.host(p.getUUID())) {
            var killer=com.hooman.wintersmp.combat.Combat.attacker(e.getSource());
            if(killer==null || killer==p) killer=com.hooman.wintersmp.combat.Combat.lastAttacker(p);
            if(e.getSource().is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)
                    || p.getY()<p.level().getMinBuildHeight()) {
                if(killer!=null && FallenRelics.eligible(killer) && p.server.isPvpAllowed() && killer.canHarmPlayer(p))
                    Honored.pass(p,killer,d,System.currentTimeMillis());
                return;
            }
            FallenRelics.drop(p,d);
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void drops(LivingDropsEvent e) {
        if (DivineArena.guard(e.getEntity())) e.getDrops().clear();
        if (e.getEntity() instanceof ServerPlayer p) {
            var d=DivineData.get(p.server);
            var q=d.quests.get(p.getUUID());
            e.getDrops().removeIf(item -> {
                var s=item.getItem();
                if (bound(s)) return true;
                if (q==null || !s.is(WinterRegistries.FRAGMENT.get()) || !Trials.belongs(s,q)) return false;
                q.owed=Math.min(q.trials,q.owed+s.getCount());
                d.setDirty();
                return true;
            });
        }
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            if(!e.isEndConquered()) CrownSpawn.arrive(p);
            Restoration.respawned(p);
            var d=DivineData.get(p.server);
            if(p.isCreative()) reconcileGem(p,d.quests.get(p.getUUID()),true);
            ReliquaryItem.reconcile(p,d,true);
            reconcile(p,d);
        }
    }

    public static void creativeClosed(ServerPlayer p) {
        if(p.isCreative() && p.isAlive()) {
            var d=DivineData.get(p.server);
            reconcileGem(p,d.quests.get(p.getUUID()),true);
            ReliquaryItem.reconcile(p,d,true);
            p.inventoryMenu.sendAllDataToRemote();
        }
    }

    // A creative move can send the destination before clearing the old slot. Keep the
    // destination, even if it is later in the inventory. Only accept this player's token.
    public static boolean creativeGem(ServerPlayer p,int slot,ItemStack stack) {
        boolean box=stack.getItem() instanceof ReliquaryItem;
        if(!box && !(stack.getItem() instanceof DivinityItem)) return true;
        var d=DivineData.get(p.server);
        if(slot<0) {
            recoverDrop(p);
            return false;
        }
        if(box && (d.vault==null || !d.vault.stillValid(p))) return false;
        var q=d.quests.get(p.getUUID());
        if(q==null || q.revealAt!=0 || !p.isCreative() || slot<9 || slot>45 || !Trials.belongs(stack,q)
                || stack.getCount()!=1 || p.containerMenu!=p.inventoryMenu
                || !ItemStack.isSameItemSameComponents(stack,box?ReliquaryItem.key(q):Trials.token(q))) return false;
        var inv=p.getInventory();
        int target=p.inventoryMenu.getSlot(slot).getContainerSlot();
        for(int i=0;i<inv.getContainerSize();i++)
            if(i!=target && inv.getItem(i).is(stack.getItem())) inv.setItem(i,ItemStack.EMPTY);
        if(box) d.pendingKey=false;
        else q.pendingGem=false;
        return true;
    }

    @SubscribeEvent public static void toss(ItemTossEvent e) {
        if(e.getPlayer() instanceof ServerPlayer owner && e.getEntity().getItem().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem
                && ((com.hooman.hypercrown.mixin.ItemEntityAccessor)e.getEntity()).hypercrown$thrower()!=null) {
            var state=DivineData.get(owner.server);
            if(Trials.near(owner,state) && Guide.welcome(owner,state)
                    && Vow.begin(owner,state,e.getEntity().getItem())==null) e.setCanceled(true);
            return;
        }
        if (e.getPlayer() instanceof ServerPlayer p && bound(e.getEntity().getItem())) {
            e.setCanceled(true);
            var item=e.getEntity().getItem();
            if(temporary(item)) p.getInventory().add(item);
            else recoverDrop(p);

        }
    }

    public static void recoverDrop(ServerPlayer p) {
        var d=DivineData.get(p.server);
        reconcileGem(p,d.quests.get(p.getUUID()),true);
        ReliquaryItem.reconcile(p,d,true);
        p.containerMenu.sendAllDataToRemote();
    }

    private static boolean canReturn(ServerPlayer a, ServerPlayer b) {
        return a!=null && b!=null && a.isAlive() && b.isAlive() && !a.isSpectator() && !b.isSpectator()
                && !com.hooman.wintersmp.combat.Combat.inCombat(a) && !com.hooman.wintersmp.combat.Combat.inCombat(b) && !Honored.hasCrown(b);
    }

    static int offerReturn(ServerPlayer p) {
        var d=DivineData.get(p.server);
        if(d.phase!=Phase.HUNT || !d.host(p.getUUID())) return 0;
        var old=d.previousHolder==null?null:p.server.getPlayerList().getPlayer(d.previousHolder);
        if(!canReturn(p,old)) {
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("Previous bearer must be eligible and online. Both must be out of combat."),true);
            return 0;
        }
        if(d.returnOfferUntil>p.server.getTickCount()) return 0;
        d.returnOfferUntil=p.server.getTickCount()+400;
        old.sendSystemMessage(net.minecraft.network.chat.Component.literal("Reclaim Divinitas and the Reliquary? /honored reclaim within 20s. You leave your team and restart the 10-hour play requirement."));
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Return offered for 20 seconds. You keep both items until accepted."));
        return 1;
    }

    static int reclaim(ServerPlayer p) {
        var d=DivineData.get(p.server);
        var holder=d.chosen==null?null:p.server.getPlayerList().getPlayer(d.chosen);
        if(d.phase==Phase.HUNT && p.getUUID().equals(d.previousHolder) && d.returnOfferUntil>p.server.getTickCount()
                && canReturn(holder,p) && Honored.pass(holder,p,d,System.currentTimeMillis())) return 1;
        p.displayClientMessage(net.minecraft.network.chat.Component.literal("No valid return offer. Check combat timers."),true);
        return 0;
    }

    public static boolean preventDrop(net.minecraft.world.entity.player.Player player) {
        if(player instanceof ServerPlayer p) {
            if(p.isShiftKeyDown()) offerReturn(p);
            else if(p.containerMenu==p.inventoryMenu) FallenRelics.release(p,DivineData.get(p.server));
            p.containerMenu.sendAllDataToRemote();
        }
        return false;
    }

    static boolean locked(ServerPlayer p) {
        var d=DivineData.get(p.server);
        return d.phase==Phase.CEREMONY && d.tick>=Manifestation.GATHER && p.getUUID().equals(d.chosen);
    }

    @SubscribeEvent public static void item(PlayerInteractEvent.RightClickItem e) {
        if(e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }

    @SubscribeEvent public static void entity(PlayerInteractEvent.EntityInteract e) {
        if(e.getItemStack().getItem() instanceof ReliquaryItem || e.getItemStack().getItem() instanceof DivinityItem
                || e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }

    @SubscribeEvent public static void entityAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if(e.getItemStack().getItem() instanceof ReliquaryItem || e.getItemStack().getItem() instanceof DivinityItem) e.setCanceled(true);
    }

    /** Shift-use the actual hidden shrine with the token (or a mace at Final Judgement). */
    @SubscribeEvent public static void interact(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if(locked(p)) { e.setCanceled(true); return; }
        if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || p.level().dimension()!=Level.OVERWORLD) return;
        if(Restoration.begin(p,e.getPos()) || CrimsonQuest.interact(p,e.getPos()) || AltarRuin.interact(p,e.getPos()) || CrownSpawn.interact(p,e.getPos())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            return;
        }
        if(!p.isShiftKeyDown()) {
            if(e.getPos().equals(DivineData.get(p.server).shrine)) {
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                e.setCanceled(true);
                Journal.act(p,0);
            }
            return;
        }
        var d=DivineData.get(p.server);
        if (d.phase==Phase.READY && p.getUUID().equals(d.chosen) && e.getItemStack().getItem() instanceof DivinityItem
                && e.getPos().equals(com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            String reason=start(p,d);
            if (reason!=null) p.sendSystemMessage(msg(reason));
            return;
        }
        if (!e.getPos().equals(d.shrine)) return;
        var q=d.quests.get(p.getUUID());
        if (q==null || !(e.getItemStack().getItem() instanceof DivinityItem
                || (q.trials==4 && e.getItemStack().getItem() instanceof net.minecraft.world.item.MaceItem))) return;
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        e.setCanceled(true);
        String error=Trials.offer(p,d);
        if (error!=null) p.displayClientMessage(msg(error),true);
    }

    @SubscribeEvent public static void build(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof Level level && level.dimension()==DivineArena.KEY) e.setCanceled(true);
    }

    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e) {
        if (e.getPlayer().level().dimension()==DivineArena.KEY) e.setCanceled(true);
        if(e.getPlayer() instanceof ServerPlayer p && p.level().dimension()==Level.OVERWORLD && !p.hasPermissions(2)) {
            var altar=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
            if(RemoteShrine.part(DivineData.get(p.server),e.getPos())) e.setCanceled(true);
            if(altar!=null && (e.getPos().equals(altar.above(22)) || e.getPos().equals(altar.above(23))
                    || e.getPos().equals(altar.offset(-2,22,0))) && p.level().getBlockState(altar.above(22))
                    .is(net.minecraft.world.level.block.Blocks.LODESTONE)) e.setCanceled(true);
        }
    }
}
