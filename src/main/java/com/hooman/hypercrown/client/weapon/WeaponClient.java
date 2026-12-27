package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.client.gun.GunView;
import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.entity.SingularityMissile;
import com.hooman.hypercrown.event.WeaponProcRules;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.item.weapon.EventHorizonItem;
import com.hooman.hypercrown.item.weapon.GaleDancerItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.network.HorizonLockPayload;
import com.hooman.hypercrown.network.WeaponInputPayload;
import com.hooman.hypercrown.network.WeaponStatePayload;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Forged-weapon input and view: the Diamondback's trigger, reports of swings at air, the scopes' zoom, and who is charging. */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class WeaponClient {
    /** Scoping slows the turn along with the zoom, so aiming stays steady. */
    private static final double SCOPE_SENSITIVITY = 0.45;
    private static final Map<Integer, Long> CHARGING = new HashMap<>();
    private static final List<SingularityMissile> MISSILES = new ArrayList<>();
    private static boolean triggerHeld, attackWasDown, attackPressed, galeHintShown;
    private static HorizonLockPayload horizonLock;

    private WeaponClient() {}

    public static void receive(WeaponStatePayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (payload.charging()) CHARGING.put(payload.entityId(), level.getGameTime());
        else CHARGING.remove(payload.entityId());
    }

    public static void receive(HorizonLockPayload payload) {
        horizonLock = payload;
    }

    /** What the seeker of the Event Horizon in your hands last reported; null when you are not looking through it. */
    public static HorizonLockPayload horizonLock() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && horizonScoped(player) ? horizonLock : null;
    }

    /** The missiles in flight that this client knows of. */
    public static List<SingularityMissile> missiles() {
        MISSILES.removeIf(SingularityMissile::isRemoved);
        return MISSILES;
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof SingularityMissile missile) {
            MISSILES.add(missile);
            Minecraft.getInstance().getSoundManager().play(new MissileSound(missile));
        }
    }

    /** How long {@code entity} has been charging a Diamondback, or -1 if it is not. */
    public static float chargeTicks(Entity entity, float partial) {
        Long start = CHARGING.get(entity.getId());
        return start == null ? -1 : Math.max(0, entity.level().getGameTime() - start + partial);
    }

    public static boolean railScoped(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof DiamondbackItem;
    }

    public static boolean helioScoped(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof HelioscopeItem;
    }

    /** A tap fires at once, so the sight only comes up once the button has been held for a moment. */
    public static boolean horizonScoped(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof EventHorizonItem && player.getTicksUsingItem() >= WeaponTuning.HORIZON_SCOPE_DELAY;
    }

    private static boolean firstPerson() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    /** The attack button never reaches the world while a Diamondback is out; it is the trigger. */
    @SubscribeEvent
    public static void onAttackInput(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        ItemStack stack = player.getMainHandItem();
        if (stack.getItem() instanceof DiamondbackItem || stack.getItem() instanceof HelioscopeItem) {
            event.setCanceled(true);
            event.setSwingHand(false);
            attackPressed = true;
        } else if (stack.getItem() instanceof ForgedWeapon && !attackWasDown
                && player.getAttackStrengthScale(0.5f) >= WeaponProcRules.FULL_CHARGE) {
            send(WeaponInputPayload.Action.SWING);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            triggerHeld = false;
            CHARGING.clear();
            return;
        }
        boolean down = mc.screen == null && mc.options.keyAttack.isDown();
        ItemStack stack = player.getMainHandItem();
        // The button is polled, because while the scope is up (the item in use) vanilla swallows attack clicks unseen.
        if (stack.getItem() instanceof DiamondbackItem) {
            if ((down || attackPressed) && !triggerHeld && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                triggerHeld = true;
                send(WeaponInputPayload.Action.RAIL_CHARGE);
            }
            if (triggerHeld && !down) {
                triggerHeld = false;
                send(WeaponInputPayload.Action.RAIL_FIRE);
            }
        } else if (triggerHeld) {
            triggerHeld = false;
            send(WeaponInputPayload.Action.RAIL_CANCEL);
        }
        // The Helioscope's flare, from the hip or through the glass: held, it charges and fires once full; let go while
        // charging and it goes out, while burning and the ray stops.
        boolean helio = stack.getItem() instanceof HelioscopeItem;
        if (helio && (down || attackPressed) && !attackWasDown && !GunView.helioFlaring()
                && !player.getCooldowns().isOnCooldown(stack.getItem()) && (HelioscopeItem.sun(stack) > 0 || player.hasInfiniteMaterials())) {
            send(WeaponInputPayload.Action.HELIO_FLARE);
            GunView.helioCharge();
        } else if (GunView.helioCharging()) {
            if (!helio || !down) {
                send(WeaponInputPayload.Action.HELIO_FLARE_CANCEL);
                GunView.helioCancel();
            } else if (GunView.helioCharge01() >= 1) {
                GunView.helioFire(com.hooman.hypercrown.weapon.HelioFlare.rayTicks(player.hasInfiniteMaterials()
                        ? com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX : HelioscopeItem.sun(stack)));
            }
        } else if (GunView.helioBurning() && (!helio || !down)) {
            send(WeaponInputPayload.Action.HELIO_FLARE_RELEASE);
            GunView.helioStop();
        }
        attackPressed = false;
        attackWasDown = down;
        seekerTone(mc, player);
        // The fan does two different things off one button, and which depends on your feet: say so, once a session.
        if (!galeHintShown && stack.getItem() instanceof GaleDancerItem) {
            galeHintShown = true;
            player.displayClientMessage(Component.translatable("hud.hypercrown.gale_dancer_hint"), true);
        }
    }

    /** A slow, low pip while the seeker works on a target, and a fast, high one with a lock. */
    private static void seekerTone(Minecraft mc, LocalPlayer player) {
        HorizonLockPayload lock = horizonLock();
        if (lock == null) {
            horizonLock = player.isUsingItem() ? horizonLock : null;
            return;
        }
        long now = mc.level.getGameTime();
        if (lock.locked() ? now % 3 == 0 : lock.progress() > 0 && now % 6 == 0) {
            float pitch = lock.locked() ? 1.9f : 0.8f + 0.5f * lock.progress();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, 0.35f));
        }
    }

    private static void send(WeaponInputPayload.Action action) {
        PacketDistributor.sendToServer(new WeaponInputPayload(action));
    }

    /** The zoom follows the gun up to the eye (see GunView), instead of snapping in. */
    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        if (!firstPerson() || event.getPlayer() != Minecraft.getInstance().player) return;
        com.hooman.hypercrown.client.gun.Gun gun = com.hooman.hypercrown.client.gun.Gun.of(event.getPlayer().getMainHandItem());
        float zoom = com.hooman.hypercrown.client.gun.GunView.zoom();
        // The Helioscope only comes up to the eye: nothing is magnified.
        if (gun == null || zoom <= 0 || gun == com.hooman.hypercrown.client.gun.Gun.HELIOSCOPE) return;
        float scoped = switch (gun) {
            case DIAMONDBACK -> WeaponTuning.RAIL_SCOPE_FOV;
            case HELIOSCOPE -> 1f;
            case EVENT_HORIZON -> WeaponTuning.HORIZON_SCOPE_FOV;
        };
        event.setNewFovModifier(net.minecraft.util.Mth.lerp(zoom, event.getNewFovModifier(), scoped));
    }

    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !firstPerson()) return;
        float aim = com.hooman.hypercrown.client.gun.GunView.aim(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (aim > 0 && com.hooman.hypercrown.client.gun.Gun.of(player.getMainHandItem()) != com.hooman.hypercrown.client.gun.Gun.HELIOSCOPE) event.setMouseSensitivity(event.getMouseSensitivity() * net.minecraft.util.Mth.lerp(aim, 1, SCOPE_SENSITIVITY));
    }
}
