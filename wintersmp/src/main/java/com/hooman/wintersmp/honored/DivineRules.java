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

    /** A piece of the Honored One's own gear, bound to the hunt (what they keep at the end isn't). */
    public static boolean gear(ItemStack s) {
        var tag=s.get(DataComponents.CUSTOM_DATA);
        return tag!=null && tag.contains("divineGear");
    }

    /** Puts gear away safely: in the Reliquary, or if that's full, on the list handed back as they have room. */
    static void stow(DivineData d, UUID owner, ItemStack gear) {
        var left=d.vault==null?gear:d.vault.addItem(gear);
        if(!left.isEmpty()) d.leftovers.computeIfAbsent(owner,k->new java.util.ArrayList<>()).add(left);
        d.setDirty();
    }

    static boolean temporary(ItemStack s) {
        return s.is(WinterRegistries.MANDATE.get()) && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY)
                .copyTag().hasUUID("divineRun");
    }
    /** A Divinitas from when the trials gave one. */
    static boolean token(ItemStack s) {
        return s.getItem() instanceof DivinityItem && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains("divineRun");
    }
    public static boolean bound(ItemStack s) { return token(s) || s.getItem() instanceof ReliquaryItem || temporary(s) || gear(s); }

    static int radius(DivineData d) { return d.weakened ? 3 : 5; }
    static int cooldown(DivineData d) { return d.weakened ? 60 : 30; }

    static void slam(ServerPlayer p,DivineData d) {
        long now=System.currentTimeMillis();
        com.hooman.wintersmp.network.DivineFx.send(p,com.hooman.wintersmp.network.DivineFx.SLAM,p.position(),p.position());
        int r=radius(d);

        d.setDirty();

        for (LivingEntity target : p.serverLevel().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(r))) {
            if (target==p || p.isAlliedTo(target) || !target.isAlive() || target.isSpectator() || target.distanceToSqr(p)>r*r
                    || !p.hasLineOfSight(target) || !target.isPushable()) continue;
            if (target instanceof ServerPlayer foe && (foe.isCreative() || !p.server.isPvpAllowed() || !p.canHarmPlayer(foe))) continue;
            if (target instanceof ServerPlayer foe) com.hooman.wintersmp.combat.Combat.tag(p,foe);
            target.setDeltaMovement(0,d.weakened?.8:1.38,0);
            target.hurtMarked=true;
        }
        for (int i=0;i<48;i++) {
            double a=i*Math.PI/24;
            p.serverLevel().sendParticles(ParticleTypes.END_ROD,p.getX()+r*Math.cos(a),p.getY()+.65,
                    p.getZ()+r*Math.sin(a),1,0,.08,0,.02);
        }
    }

    private static boolean circle(DivineData d, Entity e) {
        return e!=null && e.level().dimension()==Level.OVERWORLD && d.altar.closerThan(e.blockPosition(),9);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void damage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity().level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var d=DivineData.get(level.getServer());
        if (d.phase!=Phase.CEREMONY || d.tick<Manifestation.GATHER) return;
        var source=e.getSource().getEntity();
        if (e.getEntity() instanceof ServerPlayer && (circle(d,e.getEntity()) || circle(d,source))
                || source instanceof ServerPlayer sp && d.host(sp.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var d=DivineData.get(p.server);
        ReliquaryItem.reconcile(p,d,true);
        reconcile(p,d);
        Guide.left(p); // What they were last shown went with their last connection.
        Guide.show(p,d);
        if (d.phase==Phase.HUNT && d.host(p.getUUID())) {
            d.chosenName=p.getGameProfile().getName();
            Aftermath.goldName(p.server,d);
            broadcast(p.server,"online",d.chosenName);
        }
        if (d.phase==Phase.CEREMONY && d.tick<Manifestation.GATHER)
            p.sendSystemMessage(msg("gather",(Manifestation.GATHER-d.tick+19)/20),true);
        else if (d.live()) PacketDistributor.sendToPlayer(p,new ManifestPayload(d.chosen,d.altar,
                d.phase==Phase.HUNT ? Manifestation.END+100 : d.tick));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var d=DivineData.get(p.server);
        if (p.getUUID().equals(d.chosen)) {
            d.clearMoves();
            d.samplePlay(0);
        }
        if (p.getUUID().equals(d.chosen) && d.phase==Phase.CEREMONY) cancel(p.server,d);
        if (p.getUUID().equals(d.chosen) && d.phase==Phase.HUNT) broadcast(p.server,"offline",p.getGameProfile().getName());
        if (p.getUUID().equals(d.fighter)) DivineArena.reset(p.server,d,false);
        Vow.left(p,d);
        Guide.left(p);
    }

    static void weaken(DivineData d) {
        d.weakened=true;
        d.rearm=true;
        d.setDirty();
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void beforeQualityLoss(LivingDeathEvent event) {
        if(event.isCanceled() || !com.hooman.wintersmp.WinterConfig.GEMS_BREAK.get() || !(event.getEntity() instanceof ServerPlayer victim)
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
        if (p.getUUID().equals(d.chosen)) {
            d.clearMoves();
            d.samplePlay(0);
        }
        if (p.getUUID().equals(d.chosen) && d.phase==Phase.CEREMONY) cancel(p.server,d);
        if (p.getUUID().equals(d.fighter)) DivineArena.reset(p.server,d,false);
        if (d.phase==Phase.HUNT && p.getUUID().equals(d.chosen)) {
            // Killed by a player, by any means, ends the hunt. Any other death only costs them the time.
            UUID killer=Aftermath.killer(p,e.getSource());
            if (killer!=null && Aftermath.fall(p,killer,d)) return;
            if(d.vault==null) weaken(d);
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
                if (gear(s)) {
                    // Back into the Reliquary, if the hunt goes on.
                    if (d.phase==Phase.HUNT && d.host(p.getUUID()) && Trials.belongs(s,q)) stow(d,p.getUUID(),s.copy());
                    return true;
                }
                if (bound(s)) return true;
                if (TrialBook.is(s,q)) {
                    // Whoever killed them has no business reading it. They get it back.
                    q.book=true;
                    d.setDirty();
                    return true;
                }
                if (q==null || !s.is(WinterRegistries.FRAGMENT.get()) || !Trials.belongs(s,q)) return false;
                q.owed=Math.min(q.trials,q.owed+s.getCount());
                d.setDirty();
                return true;
            });
        }
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Restoration.respawned(p);
            var d=DivineData.get(p.server);
            ReliquaryItem.reconcile(p,d,true);
            reconcile(p,d);
        }
    }

    public static void creativeClosed(ServerPlayer p) {
        if(p.isCreative() && p.isAlive()) ReliquaryItem.reconcile(p,DivineData.get(p.server),true);
    }

    // A creative move can send the destination before clearing the old slot. Keep the
    // destination, even if it is later in the inventory. Only accept this player's token.
    public static boolean creativeGem(ServerPlayer p,int slot,ItemStack stack) {
        if(!(stack.getItem() instanceof ReliquaryItem)) return true;
        var d=DivineData.get(p.server);
        if(d.vault==null || !d.vault.stillValid(p)) return false;
        var q=d.quests.get(p.getUUID());
        if(q==null || !p.isCreative() || slot<9 || slot>45 || !Trials.belongs(stack,q)
                || stack.getCount()!=1 || p.containerMenu!=p.inventoryMenu
                || !ItemStack.isSameItemSameComponents(stack,ReliquaryItem.key(q))) return false;
        var inv=p.getInventory();
        int target=p.inventoryMenu.getSlot(slot).getContainerSlot();
        for(int i=0;i<inv.getContainerSize();i++)
            if(i!=target && inv.getItem(i).is(stack.getItem())) inv.setItem(i,ItemStack.EMPTY);
        d.pendingKey=false;
        return true;
    }

    @SubscribeEvent public static void toss(ItemTossEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer p)) return;
        var item=e.getEntity().getItem();
        if (bound(item)) {
            e.setCanceled(true);
            if (token(item)) return;
            var left=item.copy();
            p.getInventory().add(left);
            if(gear(left) && !left.isEmpty()) stow(DivineData.get(p.server),p.getUUID(),left);
        } else if (offer(p,item,((com.hooman.hypercrown.mixin.ItemEntityAccessor)e.getEntity()).hypercrown$thrower()!=null)) e.setCanceled(true);
    }

    /**
     * A gem dropped at the shrine is held there while its owner decides ({@link Vow}). Only one they threw themself: a gem can also fall out of
     * a full inventory. If it isn't taken it goes back to its owner, as any dropped gem does.
     */
    static boolean offer(ServerPlayer p, ItemStack gem, boolean thrown) {
        var d=DivineData.get(p.server);
        if (!thrown || !(gem.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem) || !Trials.near(p,d) || !Guide.welcome(p,d)) return false;
        String error=Vow.begin(p,d,gem);
        if (error!=null) Guide.say(p,0,error);
        return error==null;
    }

    static boolean locked(ServerPlayer p) {
        var d=DivineData.get(p.server);
        return d.phase==Phase.CEREMONY && d.tick>=Manifestation.GATHER && p.getUUID().equals(d.chosen);
    }

    @SubscribeEvent public static void item(PlayerInteractEvent.RightClickItem e) {
        if(e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }

    /** Their case does nothing to anyone; their gear only can't be handed to something that would keep it. */
    private static boolean cannotOffer(ItemStack s, Entity to) {
        return bound(s) && (!gear(s) || to instanceof net.minecraft.world.entity.decoration.ItemFrame
                || to instanceof net.minecraft.world.entity.decoration.ArmorStand || to instanceof net.minecraft.world.entity.animal.allay.Allay);
    }

    @SubscribeEvent public static void entity(PlayerInteractEvent.EntityInteract e) {
        if(cannotOffer(e.getItemStack(),e.getTarget())
                || e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }

    @SubscribeEvent public static void entityAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if(cannotOffer(e.getItemStack(),e.getTarget())) e.setCanceled(true);
    }

    /**
     * Using the shrine gives the current trial's offering, or enters the arena. The chosen one calls the ceremony by
     * sneaking and using the Forging Altar with an empty hand (or the stone under it).
     */
    @SubscribeEvent public static void interact(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if(locked(p)) { e.setCanceled(true); return; }
        if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || p.level().dimension()!=Level.OVERWORLD) return;
        if(Restoration.begin(p,e.getPos()) || AltarRuin.interact(p,e.getPos())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            return;
        }
        var d=DivineData.get(p.server);
        if (d.phase==Phase.READY && p.getUUID().equals(d.chosen) && p.isShiftKeyDown() && e.getItemStack().isEmpty()
                && e.getPos().equals(com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            String reason=start(p,d);
            if (reason!=null) p.sendSystemMessage(msg(reason),true);
            return;
        }
        if (!e.getPos().equals(d.shrine)) return;
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        e.setCanceled(true);
        var q=d.quests.get(p.getUUID());
        if (q==null) {
            if (Guide.welcome(p,d) && Guide.warned(p)) Guide.say(p,0,"hail.3");
            return;
        }
        if (Vow.by(p,d)) return; // They are still speaking.
        if (!TrialBook.carries(p,q)) { // Lost it? Here is another.
            q.book=true;
            TrialBook.deliver(p,d,q);
        }
        String error=Trials.offer(p,d);
        if (error!=null) p.displayClientMessage(msg(error),true);
    }

    @SubscribeEvent public static void build(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof Level level && level.dimension()==DivineArena.KEY) e.setCanceled(true);
    }

    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e) {
        if (e.getPlayer().level().dimension()==DivineArena.KEY) e.setCanceled(true);
        if(e.getPlayer() instanceof ServerPlayer p && p.level().dimension()==Level.OVERWORLD && !p.isCreative()) {
            if(DivineShrine.part(DivineData.get(p.server),e.getPos())) e.setCanceled(true);
            var altar=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
            if(altar!=null && (e.getPos().equals(altar.above(22)) || e.getPos().equals(altar.above(23))
                    || e.getPos().equals(altar.offset(-3,-2,6))) && p.level().getBlockState(altar.above(22))
                    .is(net.minecraft.world.level.block.Blocks.LODESTONE)) e.setCanceled(true);
        }
    }
}
