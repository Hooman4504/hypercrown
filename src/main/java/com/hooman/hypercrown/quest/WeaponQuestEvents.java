package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Checks the questline steps as they happen: journeys each second, deeds and the Starcaster's fishing on their events. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class WeaponQuestEvents {
    private WeaponQuestEvents() {}

    /** The Last Hour's journey: all three dimensions within one Minecraft day. */
    public static final long ONE_DAY = 24000;
    public static final double LIGHTNING_REACH = 8, LONG_SHOT = 50, SMASH_FALL = 20, HIGH_FALL_START = 200, HIGH_FALL_DROP = 100;
    public static final double STAR_HEIGHT = 250, GALE_HEIGHT = 300;

    /** The Gale Dancer's deed: the highest point each player has reached since they last stood on the ground. */
    private static final Map<UUID, Double> PEAKS = new HashMap<>();

    private static @Nullable WeaponQuest.Progress quest(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || !ForgingQuests.enabled()) return null;
        return ForgingQuests.quest(player);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        WeaponQuest.Progress quest = quest(player);
        if (quest == null) return;
        if (quest.kind == CrownWeaponKind.GALE_DANCER && !quest.deedDone()) highFall(player, quest);
        if (player.tickCount % 20 == 0 && !quest.journey && journeyHere(player, quest)) ForgingQuests.journey(player, quest);
    }

    /** Whether where the player is now finishes their journey (the Last Hour's also notes the dimension they're in). */
    public static boolean journeyHere(ServerPlayer player, WeaponQuest.Progress quest) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        return switch (quest.kind) {
            case STARCASTER -> level.dimension() == Level.OVERWORLD && player.getY() > STAR_HEIGHT && level.isNight() && level.canSeeSky(pos);
            case APOCALYPSE_BLADE -> inside(level, pos, BuiltinStructures.FORTRESS);
            case VOID_REAPER -> inside(level, pos, BuiltinStructures.STRONGHOLD);
            case FROSTMAW -> level.getBiome(pos).is(Biomes.ICE_SPIKES);
            case HELIOSCOPE -> inside(level, pos, BuiltinStructures.DESERT_PYRAMID);
            case EVENT_HORIZON -> inside(level, pos, BuiltinStructures.ANCIENT_CITY);
            case TECTONIC_BREAKER -> inside(level, pos, BuiltinStructures.TRIAL_CHAMBERS);
            case GALE_DANCER -> player.getY() >= GALE_HEIGHT;
            case LAST_HOUR -> visited(player, quest);
            case DIAMONDBACK -> false; // a lightning strike nearby: see onJoin
        };
    }

    private static boolean inside(ServerLevel level, BlockPos pos, ResourceKey<Structure> structure) {
        return level.structureManager().getStructureWithPieceAt(pos, (Holder<Structure> holder) -> holder.is(structure)).isValid();
    }

    /** Notes the dimension the player is in; true once the Overworld, the Nether and the End were all visited within a day. */
    private static boolean visited(ServerPlayer player, WeaponQuest.Progress quest) {
        long now = player.server.overworld().getGameTime();
        String here = player.level().dimension().location().toString();
        if (!quest.visits.containsKey(here) || quest.visits.get(here) != now) {
            quest.visits.put(here, now);
            WeaponQuestData.get(player.server).setDirty();
        }
        for (ResourceKey<Level> dimension : java.util.List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
            Long at = quest.visits.get(dimension.location().toString());
            if (at == null || now - at > ONE_DAY) return false;
        }
        return true;
    }

    /** A fall from above Y 200 to the ground, at least 100 blocks, lived through (water, gliding and flying don't count). */
    private static void highFall(ServerPlayer player, WeaponQuest.Progress quest) {
        double y = player.getY();
        if (player.isInWater() || player.isFallFlying() || player.getAbilities().flying || player.isPassenger()) {
            PEAKS.put(player.getUUID(), y);
            return;
        }
        if (player.onGround()) {
            Double peak = PEAKS.put(player.getUUID(), y);
            if (peak != null && peak >= HIGH_FALL_START && peak - y >= HIGH_FALL_DROP && !player.isDeadOrDying()) ForgingQuests.deed(player, quest, 1);
            return;
        }
        PEAKS.merge(player.getUUID(), y, Math::max);
    }

    /** The Diamondback's journey: a lightning strike within 8 blocks. */
    /** A catastrophe gem dropped near the Forging Altar by its owner floats to the altar instead of going back to them. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onToss(net.neoforged.neoforge.event.entity.item.ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getEntity().getItem();
        if (!(stack.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem)) return;
        if (com.hooman.hypercrown.gem.GemBinding.follows(stack) && !com.hooman.hypercrown.gem.GemBinding.ownedBy(stack, player)) return;
        var altar = ForgingQuests.altarNear(player);
        if (altar != null) altar.offer(player.getUUID(), event.getEntity());
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof LightningBolt bolt) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (bolt.getTags().contains(com.hooman.hypercrown.block.ForgingAltarBlockEntity.FORGE_BOLT)) return; // the altar's own strike
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(bolt) > LIGHTNING_REACH * LIGHTNING_REACH) continue;
            WeaponQuest.Progress quest = quest(player);
            if (quest != null && quest.kind == CrownWeaponKind.DIAMONDBACK) ForgingQuests.journey(player, quest);
        }
    }

    /** Kills: Phantoms, the Wither, Shulkers, an Elder Guardian, Blazes, a Warden. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        WeaponQuest.Progress quest = quest(event.getSource().getEntity());
        if (quest == null || quest.deedDone()) return;
        EntityType<?> type = event.getEntity().getType();
        EntityType<?> wanted = switch (quest.kind) {
            case STARCASTER -> EntityType.PHANTOM;
            case APOCALYPSE_BLADE -> EntityType.WITHER;
            case VOID_REAPER -> EntityType.SHULKER;
            case FROSTMAW -> EntityType.ELDER_GUARDIAN;
            case HELIOSCOPE -> EntityType.BLAZE;
            case EVENT_HORIZON -> EntityType.WARDEN;
            default -> null;
        };
        if (type == wanted) ForgingQuests.deed((ServerPlayer) event.getSource().getEntity(), quest, 1);
    }

    /** The Diamondback's long crossbow shot and the Tectonic Breaker's high smash, as the blow lands. */
    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent event) {
        WeaponQuest.Progress quest = quest(event.getSource().getEntity());
        if (quest == null || quest.deedDone()) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (quest.kind == CrownWeaponKind.DIAMONDBACK && direct instanceof AbstractArrow arrow) {
            ItemStack weapon = arrow.getWeaponItem();
            if (weapon != null && weapon.getItem() instanceof CrossbowItem && player.distanceTo(event.getEntity()) >= LONG_SHOT)
                ForgingQuests.deed(player, quest, 1);
        } else if (quest.kind == CrownWeaponKind.TECTONIC_BREAKER && direct == player
                && player.getMainHandItem().getItem() instanceof MaceItem && player.fallDistance >= SMASH_FALL && MaceItem.canSmashAttack(player)) {
            ForgingQuests.deed(player, quest, 1);
        }
    }

    /** The Last Hour's deed: a Raid won (its heroes are given Hero of the Village). */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Added event) {
        if (!event.getEffectInstance().getEffect().is(MobEffects.HERO_OF_THE_VILLAGE)) return;
        WeaponQuest.Progress quest = quest(event.getEntity());
        if (quest != null && quest.kind == CrownWeaponKind.LAST_HOUR) ForgingQuests.deed((ServerPlayer) event.getEntity(), quest, 1);
    }

    /** The Starcaster's gathering: treasures fished up at night. */
    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        WeaponQuest.Progress quest = quest(event.getEntity());
        if (quest == null || quest.kind != CrownWeaponKind.STARCASTER || quest.gatherDone() || !event.getEntity().level().isNight()) return;
        int treasures = 0;
        for (ItemStack stack : event.getDrops()) if (treasure(stack)) treasures++;
        if (treasures > 0) ForgingQuests.gathered((ServerPlayer) event.getEntity(), quest, treasures);
    }

    /** Fishing's treasure: enchanted books, saddles, name tags, nautilus shells, and enchanted bows and rods. */
    public static boolean treasure(ItemStack stack) {
        if (stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.SADDLE) || stack.is(Items.NAME_TAG) || stack.is(Items.NAUTILUS_SHELL)) return true;
        return (stack.is(Items.BOW) || stack.is(Items.FISHING_ROD)) && stack.has(DataComponents.ENCHANTMENTS) && !stack.getEnchantments().isEmpty();
    }

    /** The world's Forging Altar goes by its spawn on the first start (the test server places its own). */
    @SubscribeEvent
    public static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        if (net.neoforged.neoforge.gametest.GameTestHooks.isGametestServer()) return;
        com.hooman.hypercrown.block.ForgingAltarBlock.placeAtSpawn(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        com.hooman.hypercrown.block.ForgingAltarBlockEntity.deliverOwed(player);
        WeaponQuest.Progress quest = ForgingQuests.quest(player);
        if (quest != null) QuestBook.sync(player, quest);
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        PEAKS.remove(event.getEntity().getUUID());
    }
}
