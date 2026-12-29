package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class CourtProtection {
    private CourtProtection() {}

    public static boolean inside(LevelAccessor level,BlockPos pos) {
        if(!(level instanceof ServerLevel world) || world.dimension()!=Level.OVERWORLD) return false;
        var spawn=world.getSharedSpawnPos();
        long dx=pos.getX()-spawn.getX(), dz=pos.getZ()-spawn.getZ();
        return dx*dx+dz*dz<=40*40;
    }

    private static boolean operator(Entity actor) {
        return actor instanceof ServerPlayer p && p.hasPermissions(2);
    }

    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e) {
        if(!operator(e.getPlayer()) && inside(e.getLevel(),e.getPos())) e.setCanceled(true);
    }

    @SubscribeEvent public static void place(BlockEvent.EntityPlaceEvent e) {
        if(operator(e.getEntity())) return;
        if(inside(e.getLevel(),e.getPos()) || e instanceof BlockEvent.EntityMultiPlaceEvent multi
                && multi.getReplacedBlockSnapshots().stream().anyMatch(s->inside(e.getLevel(),s.getPos())))
            e.setCanceled(true);
    }

    @SubscribeEvent public static void use(PlayerInteractEvent.RightClickBlock e) {
        if(operator(e.getEntity()) || !(e.getLevel() instanceof ServerLevel level)) return;
        var item=e.getItemStack().getItem();
        if(!(item instanceof BucketItem || item instanceof SolidBucketItem || item instanceof FlintAndSteelItem
                || item instanceof FireChargeItem || item instanceof EndCrystalItem || item instanceof MinecartItem
                || item instanceof ArmorStandItem || item instanceof HoeItem || item instanceof ShovelItem
                || item instanceof AxeItem || item instanceof BoneMealItem)) return;
        if(inside(level,e.getPos()) || e.getFace()!=null && inside(level,e.getPos().relative(e.getFace())))
            e.setCanceled(true);
    }

    @SubscribeEvent public static void bucket(PlayerInteractEvent.RightClickItem e) {
        if(!(e.getItemStack().getItem() instanceof BucketItem) || operator(e.getEntity())) return;
        var hit=e.getEntity().pick(e.getEntity().blockInteractionRange(),1,true);
        if(hit instanceof net.minecraft.world.phys.BlockHitResult b && (inside(e.getLevel(),b.getBlockPos())
                || inside(e.getLevel(),b.getBlockPos().relative(b.getDirection())))) e.setCanceled(true);
    }

    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate e) {
        e.getAffectedBlocks().removeIf(pos->inside(e.getLevel(),pos));
    }

    @SubscribeEvent public static void piston(PistonEvent.Pre e) {
        if(inside(e.getLevel(),e.getPos()) || inside(e.getLevel(),e.getFaceOffsetPos())) {
            e.setCanceled(true);
            return;
        }
        var resolver=e.getStructureHelper();
        if(resolver==null || !resolver.resolve()) return;
        for(var pos:resolver.getToPush()) {
            if(inside(e.getLevel(),pos) || inside(e.getLevel(),pos.relative(resolver.getPushDirection()))) {
                e.setCanceled(true);
                return;
            }
        }
        if(resolver.getToDestroy().stream().anyMatch(pos->inside(e.getLevel(),pos))) e.setCanceled(true);
    }

    @SubscribeEvent public static void mob(net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent e) {
        if(inside(e.getEntity().level(),e.getPos())) e.setCanceled(true);
    }

    @SubscribeEvent public static void liquid(BlockEvent.FluidPlaceBlockEvent e) {
        if(inside(e.getLevel(),e.getPos())) e.setCanceled(true);
    }
}
