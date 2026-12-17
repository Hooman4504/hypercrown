package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.block.AltarStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Nothing can break, blow up, push or build on the Forging Altar's structure, except an op in creative (to repair it):
 * not players, not explosions, not pistons, not the Wither. Its braziers can't be lit or put out by hand.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class AltarProtection {
    private AltarProtection() {}

    /** The world's altar, if {@code level} is the Overworld that has one. */
    private static @Nullable BlockPos altar(@Nullable LevelAccessor level) {
        if (!(level instanceof ServerLevel server) || server.dimension() != Level.OVERWORLD) return null;
        return WeaponQuestData.get(server.getServer()).altar();
    }

    private static boolean exempt(@Nullable Entity entity) {
        return entity instanceof Player player && player.isCreative() && player.hasPermissions(2);
    }

    public static boolean protects(@Nullable LevelAccessor level, BlockPos pos) {
        BlockPos altar = altar(level);
        return altar != null && AltarStructure.isPart(altar, pos);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!exempt(event.getPlayer()) && protects(event.getLevel(), event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        BlockPos altar = altar(event.getLevel());
        if (altar != null && AltarStructure.inZone(altar, event.getPos()) && !exempt(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        BlockPos altar = altar(event.getLevel());
        if (altar != null) event.getAffectedBlocks().removeIf(pos -> AltarStructure.isPart(altar, pos));
    }

    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        BlockPos altar = altar(event.getLevel());
        if (altar == null) return;
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) return;
        for (BlockPos pos : resolver.getToPush()) {
            if (AltarStructure.isPart(altar, pos) || AltarStructure.inZone(altar, pos.relative(resolver.getPushDirection()))) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos pos : resolver.getToDestroy()) {
            if (AltarStructure.isPart(altar, pos)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onMobGrief(LivingDestroyBlockEvent event) {
        if (protects(event.getEntity().level(), event.getPos())) event.setCanceled(true);
    }

    /** The braziers and stones can't be used (lit, put out, stripped), and nothing can be poured or placed onto the platform. */
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (exempt(event.getEntity())) return;
        BlockPos altar = altar(event.getLevel());
        if (altar == null) return;
        BlockPos pos = event.getPos();
        boolean part = AltarStructure.isPart(altar, pos) && !pos.equals(altar);
        var held = event.getItemStack().getItem();
        boolean building = (held instanceof BlockItem || held instanceof BucketItem) && event.getFace() != null
                && AltarStructure.inZone(altar, pos.relative(event.getFace()));
        if (part || building) event.setCanceled(true);
    }
}
