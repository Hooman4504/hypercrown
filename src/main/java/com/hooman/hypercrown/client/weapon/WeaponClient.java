package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.event.WeaponProcRules;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.network.WeaponInputPayload;
import com.hooman.hypercrown.network.WeaponStatePayload;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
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
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/** Forged-weapon input and view: the Diamondback's trigger, reports of swings at air, scopes, and who is charging. */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class WeaponClient {
    /** Scoping slows the turn along with the zoom, so aiming stays steady. */
    private static final double SCOPE_SENSITIVITY = 0.45;
    private static final Map<Integer, Long> CHARGING = new HashMap<>();
    private static boolean triggerHeld, attackWasDown, attackPressed;

    private WeaponClient() {}

    public static void receive(WeaponStatePayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (payload.charging()) CHARGING.put(payload.entityId(), level.getGameTime());
        else CHARGING.remove(payload.entityId());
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
        if (stack.getItem() instanceof DiamondbackItem) {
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
        attackPressed = false;
        attackWasDown = down;
    }

    private static void send(WeaponInputPayload.Action action) {
        PacketDistributor.sendToServer(new WeaponInputPayload(action));
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        if (!firstPerson()) return;
        if (railScoped(event.getPlayer())) event.setNewFovModifier(WeaponTuning.RAIL_SCOPE_FOV);
        else if (helioScoped(event.getPlayer())) event.setNewFovModifier(WeaponTuning.HELIO_SCOPE_FOV);
    }

    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && firstPerson() && (railScoped(player) || helioScoped(player)))
            event.setMouseSensitivity(event.getMouseSensitivity() * SCOPE_SENSITIVITY);
    }

    /** Looking through the scope, the weapon itself is out of sight. */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && (railScoped(player) || helioScoped(player))) event.setCanceled(true);
    }

    /** The Diamondback's HUD brings its own reticle. */
    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && firstPerson() && (player.getMainHandItem().getItem() instanceof DiamondbackItem || helioScoped(player)))
            event.setCanceled(true);
    }
}
