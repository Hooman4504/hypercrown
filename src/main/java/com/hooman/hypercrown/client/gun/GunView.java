package com.hooman.hypercrown.client.gun;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.client.weapon.WeaponClient;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.network.GunShotPayload;
import com.hooman.hypercrown.network.HitMarkerPayload;
import com.hooman.hypercrown.weapon.Diamondback;
import com.hooman.hypercrown.weapon.GunHandling;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The guns in first person: raised to the eye to aim (the scope comes up only once the gun is there), held in both hands,
 * swaying behind your turns, bobbing as you walk, lowered at a sprint, kicking when they fire and reloading by themselves
 * over the end of each cooldown. Also the gun crosshair, which opens up as you move and shoot, and the hit marker.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class GunView {
    /** Where your shoulders are, in view: the arms reach from them to the grips, and run off the bottom of the screen. */
    private static final Vector3f MAIN_SHOULDER = new Vector3f(0.55f, -0.85f, 0.1f), OFF_SHOULDER = new Vector3f(-0.62f, -0.78f, -0.12f);
    private static final float ARM_THICKNESS = 0.85f;
    /**
     * Recoil: the aim climbs over RISE seconds to PEAK times the kick, overshooting, then swings back below where it will
     * rest and settles over SETTLE seconds at HOLD times the kick. Slow enough to see the view move under the flash.
     */
    private static final float RISE = 0.1f, PEAK = 1.15f, HOLD = 0.4f, SETTLE = 0.9f;
    /** Degrees your aim climbs per shot, for each of the Diamondback's stages; the Event Horizon's below. */
    private static final float[] RAIL_KICK = {3f, 5.5f, 9f, 14f}, RAIL_BACK = {0.05f, 0.08f, 0.12f, 0.18f}, RAIL_TILT = {4, 7, 11, 16};
    private static final float HORIZON_KICK = 10f;

    private static Gun held;
    /** When the Helioscope came out, in ticks: it twirls up into the hand. */
    private static float helioOut = -100;
    /** When your own flare began to charge and when it fired, in nanoseconds (0 for not); how long its ray lasts. */
    private static long helioChargeAt, helioFiredAt;
    private static float helioRaySeconds;
    /** How far the Helioscope has come to the middle of the view for a flare (0 to 1), and when that was last eased. */
    private static float helioFocus, helioFocusNow;
    private static long helioFocusAt;
    private static float aim, aimO, sprint, sprintO, spread, spreadO;
    // The last shot of your own.
    private static long shotAt;
    private static Gun shotGun;
    private static int shotPower;
    private static float kickPitch, kickYaw, appliedPitch, appliedYaw;
    private static boolean recoiling;
    /** The camera's own jolt on top of the real kick: a snap up and a tilt to one side that settle at once. */
    private static float punchRoll;
    /** How long the muzzle flash lasts, in seconds. */
    private static final float FLASH = 0.1f;
    // The reload that the last shot began.
    private static Gun reloadGun;
    private static int reloadTotal;
    private static long ticks, reloadEnd;
    private static float lastPhase;
    // The hit marker.
    private static long markerAt;
    private static boolean markerKill;
    private static long markerSoundTick = Long.MIN_VALUE;
    /** Everyone's last shot, by entity id, for their arms' kick. */
    private static final Map<Integer, Long> SHOTS = new HashMap<>();
    /** From the gun's model to the hand's view, as last drawn; for effects that sit on the gun. */
    private static final Matrix4f HAND = new Matrix4f();
    private static long handFrame = -10;
    private static long frame;

    /** For screenshots: when set, every shot and hit marker is shown this many seconds old. */
    public static float debugAge = -1;

    private GunView() {}

    private static float age(long since) {
        return debugAge >= 0 ? debugAge : (System.nanoTime() - since) / 1e9f;
    }

    // ------------------------------------------------------------------ messages

    public static void receive(GunShotPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Gun gun = Gun.byId(payload.gun());
        if (gun == null) return;
        long now = System.nanoTime();
        SHOTS.put(payload.entityId(), now);
        Entity entity = level.getEntity(payload.entityId());
        boolean self = mc.player != null && payload.entityId() == mc.player.getId();
        if (self) {
            shotAt = now;
            shotGun = gun;
            shotPower = payload.power();
            boolean scoped = aim > 0.9f;
            // The Event Horizon's power is the round: 0 a missile, 1 a pearl, which kicks far less.
            float kick = gun == Gun.DIAMONDBACK ? RAIL_KICK[Mth.clamp(shotPower, 0, 3)] : shotPower == 1 ? 4f : HORIZON_KICK;
            kickPitch = kick * (scoped ? 0.85f : 1f);
            punchRoll = (level.random.nextBoolean() ? 1 : -1) * kick * 0.35f;
            kickYaw = kick * (level.random.nextFloat() - 0.5f) * 0.35f;
            appliedPitch = appliedYaw = 0;
            recoiling = true;
            spread += gun == Gun.DIAMONDBACK ? 6 + 3 * shotPower : 14;
            reloadGun = gun;
            reloadTotal = payload.cooldown();
            reloadEnd = ticks + payload.cooldown();
            lastPhase = 0;
        }
        if (entity != null && !(self && mc.options.getCameraType().isFirstPerson())) muzzleSparks(level, entity, gun);
    }

    public static void receive(HitMarkerPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        markerAt = System.nanoTime();
        markerKill = payload.kill();
        long tick = mc.level.getGameTime();
        if (payload.kill() || tick - markerSoundTick >= 3) {
            markerSoundTick = tick;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ARROW_HIT_PLAYER, payload.kill() ? 0.75f : 1.35f, payload.kill() ? 0.6f : 0.35f));
        }
    }

    /** A burst at the muzzle as others see a shot (and you, in third person). */
    private static void muzzleSparks(ClientLevel level, Entity entity, Gun gun) {
        Vec3 look = entity.getViewVector(1), eye = entity.getEyePosition(1);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        double side = entity instanceof Player player && player.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
        Vec3 muzzle = eye.add(look.scale(gun == Gun.HELIOSCOPE ? 0.9 : 1.5)).add(right.scale(0.3 * side)).add(0, -0.25, 0);
        for (int i = 0; i < 10; i++) {
            Vec3 v = look.scale(0.15 + level.random.nextDouble() * 0.2).add(level.random.nextGaussian() * 0.04, level.random.nextGaussian() * 0.04, level.random.nextGaussian() * 0.04);
            level.addParticle(gun == Gun.EVENT_HORIZON ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.ELECTRIC_SPARK, muzzle.x, muzzle.y, muzzle.z, v.x, v.y, v.z);
        }
        level.addParticle(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, look.x * 0.05, 0.02, look.z * 0.05);
    }

    // ------------------------------------------------------------------ state other code reads

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** How far the gun in your hands is raised to the eye, eased, from 0 (at the hip) to 1. */
    public static float aim(float partial) {
        return smooth(Mth.lerp(partial, aimO, aim));
    }

    /** How far the scope's overlay is up: it comes up only over the last part of the raise. */
    public static float scopeAlpha(float partial) {
        float alpha = (aim(partial) - 0.72f) / 0.28f;
        return alpha >= 0.995f ? 1 : Mth.clamp(alpha, 0, 1);
    }

    /** The share of the zoom to apply now; the view's own smoothing does the rest between ticks. */
    public static float zoom() {
        return smooth(aim);
    }

    /**
     * A point of the gun in your hands, in the hand's view (x right, y up, z back), where it was last drawn; null if no gun
     * has been drawn lately. {@code px} is in the model's pixels.
     */
    public static double[] handPoint(Vector3f px) {
        if (frame - handFrame > 2) return null;
        Vector3f p = HAND.transformPosition(model(px), new Vector3f());
        return new double[]{p.x, p.y, p.z};
    }

    /** How much the gun in your hands is scaled from its model's pixels to the hand's view, where it was last drawn; 0 if none. */
    public static float handScale() {
        if (frame - handFrame > 2) return 0;
        return HAND.getScale(new Vector3f()).x;
    }

    /** How far {@code entity}'s arms are kicked up by their last shot, from 0 to 1. */
    public static float thirdPersonKick(Entity entity) {
        Long at = SHOTS.get(entity.getId());
        if (at == null) return 0;
        float t = age(at);
        if (t > 1.5f) {
            SHOTS.remove(entity.getId());
            return 0;
        }
        return kick(t);
    }

    /** A kick: snaps back in a moment, settles over a few tenths of a second. */
    private static float kick(float t) {
        return t < 0.025f ? t / 0.025f : (float) Math.exp(-(t - 0.025f) * 11);
    }

    private static Vector3f model(Vector3f px) {
        return new Vector3f(px.x / 16 - 0.5f, px.y / 16 - 0.5f, px.z / 16 - 0.5f);
    }

    private static boolean using(Player player, Gun gun) {
        return player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND && Gun.of(player.getUseItem()) == gun;
    }

    /** How far through its automatic reload the gun in hand is, from 0 to 1; 0 while there is none. */
    private static float reload(LocalPlayer player, Gun gun, float partial) {
        if (gun == null || gun != reloadGun || gun.loadPort == null) return 0;
        // A cooldown the server has cleared (a reset, a respawn) ends the reload with it.
        if (!player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())) return 0;
        int window = gun == Gun.DIAMONDBACK ? GunHandling.RELOAD_TICKS_DIAMONDBACK : GunHandling.RELOAD_TICKS_HORIZON;
        return GunHandling.reloadPhase(reloadEnd - (ticks + partial), reloadTotal, window);
    }

    /** A slow reload takes the gun down from the eye; a quick one is a twitch you can stay scoped through. */
    private static boolean lowersForReload(LocalPlayer player, Gun gun) {
        return reloadTotal >= 24 && reload(player, gun, 0) > 0;
    }

    /** The reload's motion: in, held while the round goes in, out. */
    private static float reloadMotion(float phase) {
        if (phase <= 0) return 0;
        float amount = reloadGun == Gun.DIAMONDBACK ? Mth.clamp(reloadTotal / 24f, 0.45f, 1) : 1;
        return amount * smooth(phase / 0.2f) * (1 - smooth((phase - 0.8f) / 0.2f));
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            held = null;
            aim = aimO = 0;
            SHOTS.clear();
            return;
        }
        ticks++;
        Gun gun = Gun.of(player.getMainHandItem());
        if (gun != held) {
            held = gun;
            if (gun == Gun.HELIOSCOPE) helioOut = ticks;
            aim = aimO = 0;
            sprint = sprintO = player.isSprinting() ? 1 : 0;
        }
        aimO = aim;
        sprintO = sprint;
        spreadO = spread;
        if (gun != null) {
            float target = using(player, gun) && !lowersForReload(player, gun) ? 1 : 0;
            float step = 1f / gun.aimTicks;
            aim = target > aim ? Math.min(target, aim + step) : Math.max(target, aim - step * 1.5f);
        } else {
            aim = 0;
        }
        sprint = Mth.approach(sprint, player.isSprinting() && aim == 0 ? 1 : 0, 0.25f);
        Vec3 motion = player.getDeltaMovement();
        float moving = (float) Math.sqrt(motion.x * motion.x + motion.z * motion.z) * 28 + (player.onGround() ? 0 : 5);
        spread = Math.max(spread * 0.72f, moving);
        reloadSounds(mc, player, gun);
    }

    /** The reload's sounds, as it passes each step: the gun opens, the round goes in, it closes. */
    private static void reloadSounds(Minecraft mc, LocalPlayer player, Gun gun) {
        float phase = reload(player, gun, 0);
        if (phase > 0 && reloadMotion(phase) > 0.2f) {
            boolean rail = gun == Gun.DIAMONDBACK;
            if (lastPhase < 0.05f && phase >= 0.05f)
                play(mc, rail ? SoundEvents.CROSSBOW_LOADING_START.value() : SoundEvents.ARMOR_EQUIP_NETHERITE.value(), rail ? 1.5f : 0.8f, 0.5f);
            if (lastPhase < 0.48f && phase >= 0.48f)
                play(mc, rail ? SoundEvents.AMETHYST_BLOCK_PLACE : SoundEvents.RESPAWN_ANCHOR_CHARGE, rail ? 1.6f : 1.4f, 0.55f);
            if (lastPhase < 0.85f && phase >= 0.85f)
                play(mc, SoundEvents.CROSSBOW_LOADING_END.value(), rail ? 1.4f : 0.75f, 0.6f);
        }
        lastPhase = phase;
    }

    private static void play(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** Recoil moves your aim for real, a little each frame: up in a moment, most of the way back after. */
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        frame++;
        LocalPlayer player = Minecraft.getInstance().player;
        if (!recoiling || player == null) return;
        float t = (System.nanoTime() - shotAt) / 1e9f;
        float f = recoil(t);
        if (t > RISE + SETTLE) recoiling = false;
        float pitch = kickPitch * f, yaw = kickYaw * f;
        player.turn((yaw - appliedYaw) / 0.15, -(pitch - appliedPitch) / 0.15);
        appliedPitch = pitch;
        appliedYaw = yaw;
    }

    /** The share of the kick your aim is moved by, {@code t} seconds after the shot. */
    static float recoil(float t) {
        if (t <= 0) return 0;
        if (t < RISE) {
            float x = 1 - t / RISE;
            return PEAK * (1 - x * x * x);
        }
        float s = t - RISE;
        if (s >= SETTLE) return HOLD;
        return HOLD + (PEAK - HOLD) * (float) Math.exp(-6 * s) * Mth.cos(11 * s);
    }

    /** The camera's jolt on top of the real kick: the view tips up a little further and rolls, and settles with it. */
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (shotAt == 0 || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        float t = age(shotAt);
        if (t > 1f) return;
        float k = t < 0.07f ? smooth(t / 0.07f) : (float) Math.exp(-(t - 0.07f) * 5);
        event.setPitch(event.getPitch() - kickPitch * 0.3f * k);
        event.setRoll(event.getRoll() + punchRoll * k);
    }

    // ------------------------------------------------------------------ first person

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // Seen through something else's eyes, there is no hand of yours to draw.
        if (player == null || mc.getCameraEntity() != player) return;
        ItemStack stack = player.getMainHandItem();
        Gun gun = Gun.of(stack);
        if (gun == null) return;
        // The Helioscope is held in one hand, so the other keeps what it holds.
        if (gun == Gun.HELIOSCOPE && event.getHand() != InteractionHand.MAIN_HAND) return;
        // Both hands are on the gun: the off hand's item is put away while it's out.
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        float partial = event.getPartialTick();
        if (scopeAlpha(partial) >= 1) return;
        if (gun == Gun.HELIOSCOPE) {
            helioHand(event, mc, player, stack, partial);
            return;
        }

        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack local = new PoseStack();
        transform(local, player, gun, side, partial, event.getEquipProgress());
        Matrix4f toGun = new Matrix4f(local.last().pose());
        Matrix3f toGunNormal = new Matrix3f(local.last().normal());

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        float flash = shotGun == gun ? Mth.clamp(1 - age(shotAt) / FLASH, 0, 1) : 0;
        boolean beaming = gun == Gun.HELIOSCOPE && using(player, gun) && HelioscopeItem.sun(player.getUseItem()) > 0;
        int light = flash > 0.3f ? LightTexture.FULL_BRIGHT : event.getPackedLight();

        pose.pushPose();
        pose.last().pose().mul(toGun);
        pose.last().normal().mul(toGunNormal);
        mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.NONE, false, pose, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        HAND.set(pose.last().pose());
        handFrame = frame;
        if (flash > 0) muzzleFlash(pose, buffers, gun, flash, (gun == Gun.EVENT_HORIZON ? 1.3f : 0.95f) + 0.25f * shotPower, shotAt);
        if (beaming) muzzleFlash(pose, buffers, gun, 0.35f + 0.15f * Mth.sin(player.tickCount * 1.7f), 0.28f, player.tickCount / 2);
        float charge = gun == Gun.DIAMONDBACK ? WeaponClient.chargeTicks(player, partial) : -1;
        if (charge >= 0) chargeGlow(pose, buffers, charge, player.tickCount + partial);
        pose.popPose();

        // The arms, reaching from off screen to the grips. While reloading, the off hand goes to the gun's port with a round.
        float phase = reload(player, gun, partial);
        Vector3f offGrip = gun.leftGrip;
        ItemStack round = ItemStack.EMPTY;
        if (gun.loadPort != null && phase > 0 && reloadMotion(phase) > 0) {
            float reach = smooth((phase - 0.08f) / 0.25f) * (1 - smooth((phase - 0.62f) / 0.25f));
            float seat = smooth((phase - 0.3f) / 0.18f);
            Vector3f out = gun == Gun.DIAMONDBACK ? new Vector3f(0, -6, 0) : new Vector3f(0, 2, 7);
            Vector3f port = new Vector3f(out).mul(1 - seat).add(gun.loadPort);
            offGrip = new Vector3f(gun.leftGrip).lerp(port, reach);
            // The round loaded is the one that goes next.
            com.hooman.hypercrown.item.weapon.EventHorizonItem.Round next = gun == Gun.DIAMONDBACK ? null : com.hooman.hypercrown.item.weapon.EventHorizonItem.next(player);
            boolean ammo = gun == Gun.DIAMONDBACK ? Diamondback.ammo(player) > 0 : next != null;
            if (ammo && phase > 0.06f && phase < 0.47f) round = new ItemStack(gun == Gun.DIAMONDBACK ? Items.DIAMOND
                    : next == com.hooman.hypercrown.item.weapon.EventHorizonItem.Round.MISSILE ? com.hooman.hypercrown.registry.ModRegistries.SINGULARITY_MISSILE.get() : Items.ENDER_PEARL);
        }
        Vector3f main = toGun.transformPosition(model(gun.rightGrip), new Vector3f());
        Vector3f off = toGun.transformPosition(model(offGrip), new Vector3f());
        PlayerRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer r ? r : null;
        int armLight = event.getPackedLight();
        if (renderer != null && !player.isInvisible()) {
            arm(pose, buffers, armLight, player, renderer, main, mirror(MAIN_SHOULDER, side), side > 0);
            arm(pose, buffers, armLight, player, renderer, off, mirror(OFF_SHOULDER, side), side < 0);
        }
        if (!round.isEmpty()) {
            pose.pushPose();
            pose.translate(off.x, off.y + 0.02f, off.z);
            pose.mulPose(Axis.YP.rotationDegrees(30));
            pose.scale(0.22f, 0.22f, 0.22f);
            mc.getItemRenderer().renderStatic(player, round, ItemDisplayContext.FIXED, false, pose, buffers, player.level(), armLight, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }

    /** Your flare began to charge: the star comes up at the glass. */
    public static void helioCharge() {
        helioChargeAt = System.nanoTime();
        helioFiredAt = 0;
    }

    /** Your charge was let go too soon, or broken off. */
    public static void helioCancel() {
        helioChargeAt = 0;
    }

    /** Your flare fired, its ray to last {@code rayTicks}. */
    public static void helioFire(int rayTicks) {
        helioChargeAt = 0;
        helioFiredAt = System.nanoTime();
        helioRaySeconds = rayTicks / 20f;
    }

    public static boolean helioCharging() { return helioChargeAt != 0; }

    /** True while your flare's ray burns. */
    public static boolean helioBurning() { return helioFiredAt != 0 && helioFireAge() < helioRaySeconds; }

    /** You let go while the ray burned: it stops now. */
    public static void helioStop() {
        helioRaySeconds = Math.min(helioRaySeconds, helioFireAge());
    }

    /** How full your flare's charge is, 0 to 1. */
    public static float helioCharge01() {
        return helioChargeAt == 0 ? 0 : Mth.clamp(age(helioChargeAt) / (com.hooman.hypercrown.weapon.WeaponTuning.FLARE_CHARGE / 20f), 0, 1);
    }

    /** Seconds since your flare fired; large if none lately. */
    public static float helioFireAge() {
        return helioFiredAt == 0 ? 99 : age(helioFiredAt);
    }

    /** How strong your flare's ray is now (0 to 1): on as it fires, easing off over its last moments. */
    public static float helioBurn() {
        float age = helioFireAge();
        if (age >= helioRaySeconds + 0.15f) return 0;
        return Math.min(1, age / 0.08f) * Mth.clamp((helioRaySeconds + 0.15f - age) / 0.4f, 0, 1);
    }

    /** True while your flare charges or fires: the held ray gives way, and from the hip the glass comes to the middle. */
    public static boolean helioFlaring() {
        return helioChargeAt != 0 || helioFireAge() < helioRaySeconds + 0.15f;
    }

    /** The flare's star, from 0: it grows as the charge fills; as the flare fires it flashes past 1 and is gone. */
    public static float helioStar() {
        if (helioChargeAt != 0) return 0.2f + 0.8f * smooth(helioCharge01());
        return Math.max(0, 1 - helioFireAge() / 0.15f) * 1.7f;
    }

    /** Eases how far the glass has come to the middle for a flare, each frame. */
    private static float helioFocus() {
        long now = System.nanoTime();
        float dt = helioFocusAt == 0 ? 0 : Math.min(0.1f, (now - helioFocusAt) / 1e9f);
        helioFocusAt = now;
        float target = helioFlaring() ? 1 : 0;
        helioFocus += (target - helioFocus) * Math.min(1, dt * (target > helioFocus ? 9 : 5));
        return helioFocusNow = smooth(helioFocus);
    }

    /**
     * A four-pointed star at {@code c} in the hand's view, {@code size} blocks from tip to middle, white at the heart and
     * gold at the tips.
     */
    private static void star(VertexConsumer out, Matrix4f m, Vector3f c, float size, float alpha, float spin) {
        Vector3f front = c;
        for (int i = 0; i < 4; i++) {
            float angle = spin + i * Mth.HALF_PI, dx = Mth.cos(angle), dy = Mth.sin(angle);
            float w = size * 0.13f;
            Vector3f tip = new Vector3f(front).add(dx * size, dy * size, 0);
            quad(out, m, new Vector3f(front).add(-dy * w, dx * w, 0), new Vector3f(front).add(dy * w, -dx * w, 0), tip, tip,
                    1, 1, 1, alpha, 1, 0.78f, 0.3f, 0);
        }
        float core = size * 0.22f;
        for (int s = 0; s < 12; s++) {
            float a0 = Mth.TWO_PI * s / 12, a1 = Mth.TWO_PI * (s + 1) / 12;
            quad(out, m, front, front, new Vector3f(front).add(Mth.cos(a1) * core, Mth.sin(a1) * core, 0),
                    new Vector3f(front).add(Mth.cos(a0) * core, Mth.sin(a0) * core, 0), 1, 1, 1, alpha, 1, 0.85f, 0.45f, 0);
        }
    }

    /**
     * The flare's plume on the spyglass, in the hand's view: as if a rocket engine burned straight at the glass from just
     * beyond it, its flame splashing on the glass and curling round the frame's edges back toward you. {@code c} is the
     * middle of the glass and {@code toGlass} the spyglass's own frame, both in the hand's view.
     */
    private static void plume(VertexConsumer out, Matrix4f m, Matrix4f toGlass, Vector3f c, float burn, float time) {
        if (burn <= 0.002f) return;
        Vector3f ax = toGlass.transformDirection(new Vector3f(1, 0, 0), new Vector3f());
        Vector3f ay = toGlass.transformDirection(new Vector3f(0, 1, 0), new Vector3f());
        Vector3f nz = toGlass.transformDirection(new Vector3f(0, 0, 1), new Vector3f());
        float unit = ax.length();
        ax.normalize();
        ay.normalize();
        nz.normalize();
        if (nz.dot(c) < 0) nz.negate(); // away from the eye
        float half = HELIO_FRAME_HALF_MODEL * unit, reach = half * 2.2f;
        Vector3f nozzle = new Vector3f(nz).mul(reach).add(c);
        int streams = 22, segs = 10;
        for (int i = 0; i < streams; i++) {
            float theta = Mth.TWO_PI * (i + 0.5f) / streams + 0.05f * Mth.sin(time * 0.3f + i);
            float cos = Mth.cos(theta), sin = Mth.sin(theta);
            float edge = half / Math.max(Math.abs(cos), Math.abs(sin));
            float wobble = 0.8f + 0.2f * Mth.sin(time * (0.9f + 0.07f * i) + i * 2.1f);
            // Each tongue curls the same way round as it leaves the frame, by a little more or less.
            float swirl = (0.5f + 0.35f * Mth.sin(i * 1.7f + time * 0.2f)) * wobble;
            Vector3f u = new Vector3f(ax).mul(cos).add(ay.x * sin, ay.y * sin, ay.z * sin);
            // From just off the nozzle, past the frame's edge just in front of it, then out and a little back.
            Vector3f p0 = new Vector3f(u).mul(half * 0.1f).add(nozzle);
            Vector3f p1 = new Vector3f(u).mul(edge * 1.1f).add(c).add(nz.x * half * 0.3f, nz.y * half * 0.3f, nz.z * half * 0.3f);
            float back = reach * 0.3f * wobble;
            Vector3f p2 = new Vector3f(u).mul(edge * (1.45f + 0.35f * wobble)).add(c).sub(nz.x * back, nz.y * back, nz.z * back);
            Vector3f prev = null, prevSide = null;
            float[] prevColor = null;
            for (int k = 0; k <= segs; k++) {
                float s = k / (float) segs, r = 1 - s;
                Vector3f p = new Vector3f(p0).mul(r * r).add(new Vector3f(p1).mul(2 * r * s)).add(new Vector3f(p2).mul(s * s));
                // Curled about the glass's middle, more the further out it is.
                float curl = swirl * Math.max(0, s - 0.4f) * Math.max(0, s - 0.4f) * 2.5f;
                p.sub(c).rotateAxis(curl, nz.x, nz.y, nz.z).add(c);
                Vector3f tangent = prev == null ? new Vector3f(p1).sub(p0) : new Vector3f(p).sub(prev);
                Vector3f side = tangent.cross(p, new Vector3f());
                if (side.lengthSquared() < 1e-12f) side.set(ax);
                side.normalize().mul(half * (0.07f + 0.2f * Mth.sin(Mth.PI * Math.min(1, s * 1.1f))) * (0.8f + 0.2f * wobble));
                float flick = 0.65f + 0.35f * Mth.sin(s * 11 - time * 1.6f + i * 2.3f);
                float alpha = 0.8f * burn * (float) Math.pow(1 - s, 0.9) * flick;
                // A white-gold root where it strikes the glass, orange round the frame, deep red at the tips.
                float[] color = s < 0.25f ? new float[]{1, 0.92f - 0.6f * s, 0.6f - 1.4f * s, alpha}
                        : new float[]{1, Math.max(0.22f, 0.77f - 0.75f * (s - 0.25f)), Math.max(0.04f, 0.25f - 0.3f * (s - 0.25f)), alpha};
                if (prev != null)
                    quad(out, m, new Vector3f(prev).sub(prevSide), new Vector3f(prev).add(prevSide), new Vector3f(p).add(side), new Vector3f(p).sub(side),
                            prevColor[0], prevColor[1], prevColor[2], prevColor[3], color[0], color[1], color[2], color[3]);
                prev = p;
                prevSide = side;
                prevColor = color;
            }
        }
        // The engine's light through the glass: the glass itself glows white-gold.
        Vector3f heart = new Vector3f(nz).mul(-0.004f).add(c);
        float core = half * (0.85f + 0.06f * Mth.sin(time * 3.7f));
        Vector3f r = new Vector3f(ax), up = new Vector3f(ay);
        for (int s = 0; s < 16; s++) {
            float a0 = Mth.TWO_PI * s / 16, a1 = Mth.TWO_PI * (s + 1) / 16;
            Vector3f e0 = new Vector3f(r).mul(Mth.cos(a0) * core).add(up.x * Mth.sin(a0) * core, up.y * Mth.sin(a0) * core, up.z * Mth.sin(a0) * core).add(heart);
            Vector3f e1 = new Vector3f(r).mul(Mth.cos(a1) * core).add(up.x * Mth.sin(a1) * core, up.y * Mth.sin(a1) * core, up.z * Mth.sin(a1) * core).add(heart);
            quad(out, m, heart, heart, e1, e0, 1, 0.97f, 0.85f, 0.55f * burn, 1, 0.7f, 0.25f, 0);
        }
    }

    /** A point on the spyglass's glass, {@code x} and {@code y} pixels from its middle, on the face at {@code z}. */
    private static Vector3f onGlass(float x, float y, float z) {
        return model(new Vector3f(8 + x, 13 + y, z));
    }

    /**
     * The stored light on the glass itself, as on the scope's diamond: a thin square bar a little in from the gold, filling
     * clockwise from the corner that stands at the top when it is aimed, over a faint track.
     */
    private static void fluxBar(VertexConsumer out, Matrix4f m, float z, float sun, float alpha) {
        float outer = 4.2f, inner = 3.75f;
        float[] track = {1, 0.7f, 0.2f, 0.2f * alpha}, fill = {1, 0.72f, 0.18f, 0.9f * alpha};
        for (int side = 0; side < 4; side++) {
            band(out, m, z, side, 0, 1, outer, inner, track);
            float from = side / 4f, part = Mth.clamp((sun - from) * 4, 0, 1);
            if (part > 0) band(out, m, z, side, 0, part, outer, inner, fill);
        }
    }

    /**
     * Part of one side of the flux bar, {@code a} to {@code b} of the way along it. The sides run clockwise from the
     * corner at the top when aimed: down the right edge, along the bottom, up the left, along the top.
     */
    private static void band(VertexConsumer out, Matrix4f m, float z, int side, float a, float b, float outer, float inner, float[] c) {
        float len = 2 * outer, s0 = outer - a * len, s1 = outer - b * len;
        Vector3f p0, p1, p2, p3;
        switch (side) {
            case 0 -> { p0 = onGlass(inner, s0, z); p1 = onGlass(outer, s0, z); p2 = onGlass(outer, s1, z); p3 = onGlass(inner, s1, z); }
            case 1 -> { p0 = onGlass(s0, -inner, z); p1 = onGlass(s0, -outer, z); p2 = onGlass(s1, -outer, z); p3 = onGlass(s1, -inner, z); }
            case 2 -> { p0 = onGlass(-inner, -s0, z); p1 = onGlass(-outer, -s0, z); p2 = onGlass(-outer, -s1, z); p3 = onGlass(-inner, -s1, z); }
            default -> { p0 = onGlass(-s0, inner, z); p1 = onGlass(-s0, outer, z); p2 = onGlass(-s1, outer, z); p3 = onGlass(-s1, inner, z); }
        }
        quad(out, m, p0, p1, p2, p3, c[0], c[1], c[2], c[3], c[0], c[1], c[2], c[3]);
    }

    /**
     * The flare's sight on the glass: a chevron toward each corner, pointing out from the middle, which with the glass at
     * 45 degrees stand above, below and to either side of where it will land. Each is a corner of a square, its arms
     * running along the glass's edges.
     */
    private static void sightChevrons(VertexConsumer out, Matrix4f m, float z, float alpha, float time) {
        float a = 3.1f, arm = 1.7f, t = 0.42f, h = t / 2;
        float lit = alpha * (0.85f + 0.15f * Mth.sin(time * 0.6f));
        for (int i = 0; i < 4; i++) {
            float sx = i == 0 || i == 3 ? 1 : -1, sy = i < 2 ? 1 : -1;
            // One arm back along x from the point, the other back along y, meeting at it without overlapping.
            quad(out, m, onGlass(sx * (a - arm), sy * (a - h), z), onGlass(sx * (a + h), sy * (a - h), z),
                    onGlass(sx * (a + h), sy * (a + h), z), onGlass(sx * (a - arm), sy * (a + h), z), 1, 1, 1, lit, 1, 1, 1, lit);
            quad(out, m, onGlass(sx * (a - h), sy * (a - arm), z), onGlass(sx * (a + h), sy * (a - arm), z),
                    onGlass(sx * (a + h), sy * (a - h), z), onGlass(sx * (a - h), sy * (a - h), z), 1, 1, 1, lit, 1, 1, 1, lit);
        }
    }

    /** Half the spyglass frame's width, in the model's own units (6 pixels). */
    private static final float HELIO_FRAME_HALF_MODEL = 6 / 16f;

    /** How long the Helioscope's twirl takes as it comes out, in ticks: two turns lying flat, then rising into the hold. */
    private static final float HELIO_TWIRL = 26;
    /** Its tilt at rest; aiming turns it on to 45 degrees, where the frame stands as a diamond. Both counter-clockwise. */
    private static final float HELIO_REST_ROLL = 15, HELIO_AIM_ROLL = 45;
    /**
     * Which way its arm runs, from the shoulder to the hand: held straight out ahead, then tipped a few degrees up and in
     * toward the middle, so the spyglass stands clear above the hand.
     */
    private static final Vector3f HELIO_ARM = new Vector3f(-0.1f, 0.14f, -1).normalize();

    /** The Helioscope in your hand: one arm, reaching to its handle. */
    private static void helioHand(RenderHandEvent event, Minecraft mc, LocalPlayer player, ItemStack stack, float partial) {
        Gun gun = Gun.HELIOSCOPE;
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack local = new PoseStack();
        helioTransform(local, player, side, partial, event.getEquipProgress());
        Matrix4f toGlass = new Matrix4f(local.last().pose());
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        pose.pushPose();
        pose.last().pose().mul(toGlass);
        pose.last().normal().mul(new Matrix3f(local.last().normal()));
        mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.NONE, false, pose, buffers, player.level(), event.getPackedLight(),
                OverlayTexture.NO_OVERLAY, player.getId());
        HAND.set(pose.last().pose());
        handFrame = frame;
        // On the glass itself: the stored light as a bar round its edge, and while a flare is out, the sight's chevrons.
        float shown = 1 - scopeAlpha(partial);
        if (shown > 0) {
            float face = toGlass.transformPosition(model(new Vector3f(8, 13, 7.8f)), new Vector3f()).length()
                    < toGlass.transformPosition(model(new Vector3f(8, 13, 8.2f)), new Vector3f()).length() ? 7.77f : 8.23f;
            VertexConsumer light = glow(buffers);
            fluxBar(light, pose.last().pose(), face, com.hooman.hypercrown.item.weapon.HelioscopeItem.sun(stack) / (float) com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX, shown);
            if (helioFocusNow > 0.01f) sightChevrons(light, pose.last().pose(), face, helioFocusNow * shown, player.tickCount + partial);
        }
        pose.popPose();
        Vector3f glass = toGlass.transformPosition(model(gun.sight), new Vector3f());
        float star = helioStar();
        if (star > 0) {
            // Held off the glass toward the eye, so the frame never cuts into it.
            Vector3f c = new Vector3f(glass).mul(0.86f);
            float flicker = 0.9f + 0.1f * Mth.sin(player.tickCount * 2.3f + partial);
            star(glow(buffers), pose.last().pose(), c, 0.11f * star * flicker, Math.min(1, star), 0.06f * (player.tickCount + partial));
        }
        float burn = helioBurn();
        if (burn > 0) plume(glow(buffers), pose.last().pose(), toGlass, glass, burn * (1 - scopeAlpha(partial)), player.tickCount + partial);
        PlayerRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer r ? r : null;
        if (renderer != null && !player.isInvisible()) {
            Vector3f grip = toGlass.transformPosition(model(gun.rightGrip), new Vector3f());
            Vector3f shoulder = new Vector3f(grip).sub(mirror(HELIO_ARM, side));
            arm(pose, buffers, event.getPackedLight(), player, renderer, grip, shoulder, side > 0);
        }
    }

    /**
     * Where the Helioscope is: low at the side, nearly upright (tilted a little counter-clockwise in the right hand), its
     * glass toward you. Coming out, it lies almost flat and spins twice round the hand like a twirled knife, then rises
     * into the hold. Aimed, it turns to 45 degrees and the middle of its glass comes to the middle of the view, close
     * enough that the frame stands as a diamond around it.
     */
    private static void helioTransform(PoseStack pose, LocalPlayer player, float side, float partial, float equip) {
        Gun gun = Gun.HELIOSCOPE;
        float aimed = aim(partial);
        // A flare from the hip brings the glass to the middle of the view at 45 degrees, as far off as it was: a sight.
        float focus = helioFocus();
        float a = Math.max(aimed, focus), loose = 1 - a;
        float time = player.tickCount + partial;
        float twirl = Mth.clamp((ticks + partial - helioOut) / HELIO_TWIRL, 0, 1);
        // Two turns over the first three quarters, slowing to a stop, while it lies flat; then it stands up.
        float spun = Mth.clamp(twirl / 0.75f, 0, 1);
        float spin = (1 - spun) * (1 - spun) * (1 - spun);
        float flat = (1 - smooth((twirl - 0.62f) / 0.38f)) * (1 - a);
        Vector3f centre = new Vector3f(0, 0, gun.hip.z).lerp(gun.ads, aimed);
        Vector3f at = mirror(gun.hip, side).lerp(centre, a);
        float walk = player.walkDist + (player.walkDist - player.walkDistO) * partial;
        float bob = Mth.lerp(partial, player.oBob, player.bob);
        float phase = walk * Mth.PI;
        at.add(Mth.sin(phase) * bob * 0.1f * loose, -Math.abs(Mth.cos(phase)) * bob * 0.1f * loose + Mth.sin(time * 0.07f) * 0.004f * loose, 0);
        // The flare's ray shakes it.
        float burn = helioBurn();
        if (burn > 0) at.add(Mth.sin(time * 5.1f) * 0.004f * burn, Mth.sin(time * 6.7f + 1) * 0.004f * burn, 0);
        float yawLag = Mth.clamp(Mth.wrapDegrees(player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)), -25, 25);
        float pitchLag = Mth.clamp(player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob), -25, 25);
        at.add(-yawLag * 0.0025f * loose, pitchLag * 0.002f * loose, 0);
        float s = smooth(Mth.lerp(partial, sprintO, sprint));
        // Coming up from below as it twirls, and dipped when the game swaps items.
        // Lifted a little while it spins flat, so the turns are in plain view.
        at.y -= 0.6f * equip - 0.06f * flat + 0.08f * s;
        pose.translate(at.x, at.y, at.z);
        // The twirl: about the upright through the hand, the spyglass laid nearly flat, glass up and pointing ahead.
        pose.mulPose(Axis.YP.rotationDegrees(side * 720 * spin * (1 - a)));
        pose.mulPose(Axis.XP.rotationDegrees(-80 * flat));
        pose.mulPose(Axis.YP.rotationDegrees(-side * 14 * loose + yawLag * 0.2f * loose));
        pose.mulPose(Axis.XP.rotationDegrees(-pitchLag * 0.15f * loose - 12 * s));
        float roll = Mth.lerp(a, HELIO_REST_ROLL * (1 - flat), HELIO_AIM_ROLL);
        pose.mulPose(Axis.ZP.rotationDegrees(side * roll + Mth.sin(phase) * bob * 8 * loose * side));
        pose.scale(gun.scale, gun.scale, gun.scale);
        // Turned about the hand while held, about the middle of the glass once it's before the eye.
        Vector3f pivot = model(gun.rightGrip).lerp(model(gun.sight), a);
        pose.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    private static Vector3f mirror(Vector3f v, float side) {
        return new Vector3f(v.x * side, v.y, v.z);
    }

    /** Where the gun is this frame: from the hip to the eye, then everything that moves it. */
    private static void transform(PoseStack pose, LocalPlayer player, Gun gun, float side, float partial, float equip) {
        float a = aim(partial), loose = 1 - 0.85f * a;
        float s = smooth(Mth.lerp(partial, sprintO, sprint));
        float time = player.tickCount + partial;
        Vector3f at = mirror(gun.hip, side).lerp(gun.ads, a);

        // Walking bob, breathing, and a shiver while it charges or pours out light.
        float walk = player.walkDist + (player.walkDist - player.walkDistO) * partial;
        float bob = Mth.lerp(partial, player.oBob, player.bob);
        float phase = walk * Mth.PI;
        at.add(Mth.sin(phase) * bob * 0.14f * loose, -Math.abs(Mth.cos(phase)) * bob * 0.12f * loose + Mth.sin(time * 0.07f) * 0.004f * loose, 0);
        float charge = gun == Gun.DIAMONDBACK ? WeaponClient.chargeTicks(player, partial) : -1;
        boolean beaming = gun == Gun.HELIOSCOPE && using(player, gun);
        if (charge >= 0 || beaming) {
            float shiver = beaming ? 0.0015f : 0.0008f * (1 + Diamondback.stage((int) charge, Diamondback.ammo(player)));
            at.add((player.getRandom().nextFloat() - 0.5f) * shiver, (player.getRandom().nextFloat() - 0.5f) * shiver, 0);
        }

        // Sway: the gun trails your turns a little, and less once raised.
        float yawLag = Mth.clamp(Mth.wrapDegrees(player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)), -25, 25);
        float pitchLag = Mth.clamp(player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob), -25, 25);
        at.add(-yawLag * 0.0025f * loose, pitchLag * 0.002f * loose, 0);

        at.y -= 0.6f * equip;
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(side * 3.5f * (1 - a) + yawLag * 0.25f * loose));
        pose.mulPose(Axis.XP.rotationDegrees(-40 * equip - pitchLag * 0.2f * loose));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(phase) * bob * 12 * loose * side));
        if (s > 0) {
            pose.translate(-0.06f * s * side, -0.1f * s, 0.06f * s);
            pose.mulPose(Axis.YP.rotationDegrees(side * 30 * s));
            pose.mulPose(Axis.XP.rotationDegrees(-16 * s));
            pose.mulPose(Axis.ZP.rotationDegrees(side * 10 * s));
        }
        float reloading = reloadMotion(reload(player, gun, partial));
        if (reloading > 0) {
            if (gun == Gun.DIAMONDBACK) {
                pose.translate(-0.05f * reloading * side, -0.07f * reloading, 0.04f * reloading);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 30 * reloading));
                pose.mulPose(Axis.XP.rotationDegrees(14 * reloading));
            } else {
                // Swung aside, muzzle out, so the breech at the back comes round to the middle for the pearl.
                pose.translate(-0.16f * reloading * side, 0.02f * reloading, 0.1f * reloading);
                pose.mulPose(Axis.YP.rotationDegrees(-side * 32 * reloading));
                pose.mulPose(Axis.XP.rotationDegrees(8 * reloading));
                pose.mulPose(Axis.ZP.rotationDegrees(-side * 14 * reloading));
            }
        }
        if (shotGun == gun) {
            float k = kick(age(shotAt));
            int power = Mth.clamp(shotPower, 0, 3);
            float back = gun == Gun.DIAMONDBACK ? RAIL_BACK[power] : 0.22f, tilt = gun == Gun.DIAMONDBACK ? RAIL_TILT[power] : 10;
            pose.translate(0, 0, back * k * (1 - 0.5f * a));
            pose.mulPose(Axis.XP.rotationDegrees(tilt * k * (1 - 0.5f * a)));
        }
        pose.scale(gun.scale, gun.scale, gun.scale);
        Vector3f sight = model(gun.sight);
        pose.translate(-sight.x, -sight.y, -sight.z);
    }

    /** One of your arms, from {@code shoulder} to its hand at {@code hand}, drawn thinner than the game's to suit a gun. */
    private static void arm(PoseStack pose, MultiBufferSource buffers, int light, LocalPlayer player, PlayerRenderer renderer,
                            Vector3f hand, Vector3f shoulder, boolean right) {
        Vector3f along = new Vector3f(hand).sub(shoulder).normalize();
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, along.x, along.y, along.z));
        pose.scale(ARM_THICKNESS, 1, ARM_THICKNESS);
        // The model's hand ends 12 pixels below its shoulder pivot, 6 out from the body's middle.
        pose.translate(right ? 6 / 16f : -6 / 16f, -12 / 16f, 0);
        GunPose.firstPerson = true;
        try {
            if (right) renderer.renderRightHand(pose, buffers, light, player);
            else renderer.renderLeftHand(pose, buffers, light, player);
        } finally {
            GunPose.firstPerson = false;
        }
        pose.popPose();
    }

    /** Rays of light flickering out from {@code c}, white at the root and the gun's colour at the tips. */
    private static void muzzleFlashAt(VertexConsumer out, Matrix4f m, Vector3f c, float r, float alpha, int rgb, long seed) {
        Random random = new Random(seed);
        float red = (rgb >> 16 & 255) / 255f, green = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        float spin = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < 5; i++) {
            float angle = spin + i * Mth.TWO_PI / 5, length = r * (0.6f + 0.7f * random.nextFloat());
            float dx = Mth.cos(angle), dy = Mth.sin(angle), w = r * 0.12f;
            Vector3f tip = new Vector3f(c).add(dx * length, dy * length, 0);
            quad(out, m, new Vector3f(c).add(-dy * w, dx * w, 0), new Vector3f(c).add(dy * w, -dx * w, 0), tip, tip,
                    1, 1, 1, alpha, red, green, blue, 0);
        }
    }

    /** The buffer for light on the gun. The gun is drawn out first, so the light (which writes no depth) is tested against it. */
    private static VertexConsumer glow(MultiBufferSource buffers) {
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
        return buffers.getBuffer(com.hooman.hypercrown.client.fx.GemFxRenderTypes.GUN_GLOW);
    }

    /** A star of light at the muzzle with a short flame out of it, in the gun's colour; additive, so it glows. */
    private static void muzzleFlash(PoseStack pose, MultiBufferSource buffers, Gun gun, float strength, float size, long seed) {
        VertexConsumer out = glow(buffers);
        Matrix4f m = pose.last().pose();
        Vector3f c = model(gun.muzzle);
        Random random = new Random(seed);
        float r = size * strength;
        int rgb = gun.flash;
        float red = (rgb >> 16 & 255) / 255f, green = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        float spin = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < 6; i++) {
            float angle = spin + i * Mth.TWO_PI / 6, length = r * (0.6f + 0.7f * random.nextFloat());
            float dx = Mth.cos(angle), dy = Mth.sin(angle), w = r * 0.16f;
            Vector3f tip = new Vector3f(c).add(dx * length, dy * length, -r * 0.3f * random.nextFloat());
            quad(out, m, new Vector3f(c).add(-dy * w, dx * w, 0), new Vector3f(c).add(dy * w, -dx * w, 0), tip, tip,
                    1, 1, 1, 0.9f * strength, red, green, blue, 0);
        }
        float core = r * 0.55f;
        for (int s = 0; s < 16; s++) {
            float a0 = Mth.TWO_PI * s / 16, a1 = Mth.TWO_PI * (s + 1) / 16;
            quad(out, m, c, c, new Vector3f(c).add(Mth.cos(a1) * core, Mth.sin(a1) * core, 0), new Vector3f(c).add(Mth.cos(a0) * core, Mth.sin(a0) * core, 0),
                    1, 1, 1, strength, red, green, blue, 0);
        }
        // The flame, seen from behind as two crossed blades.
        Vector3f end = new Vector3f(c).add(0, 0, -r * 2.4f);
        float w = r * 0.35f;
        quad(out, m, new Vector3f(c).add(-w, 0, 0), new Vector3f(c).add(w, 0, 0), end, end, red, green, blue, 0.8f * strength, red, green, blue, 0);
        quad(out, m, new Vector3f(c).add(0, -w, 0), new Vector3f(c).add(0, w, 0), end, end, red, green, blue, 0.8f * strength, red, green, blue, 0);
    }

    /** The Diamondback's coils, from the breech forward, light one per stage reached. */
    private static final float[] COIL_Z = {5.8f, -0.2f, -6.2f, -12.2f};

    /**
     * The Diamondback charging in your hands, drawn on the gun itself so it sits exactly on it: each stage reached lights
     * a coil with a ring of light around the rails, the channel between them brightens, and the slug's glow grows at the muzzle.
     */
    private static void chargeGlow(PoseStack pose, MultiBufferSource buffers, float charge, float time) {
        com.hooman.hypercrown.weapon.WeaponTuning.RailStage[] stages = com.hooman.hypercrown.weapon.WeaponTuning.RAIL_STAGES;
        int count = com.hooman.hypercrown.weapon.WeaponTuning.railStages(), lit = 0;
        for (int i = 0; i < count; i++) if (charge >= stages[i].chargeTicks()) lit++;
        float full = Mth.clamp(charge / stages[count - 1].chargeTicks(), 0, 1);
        VertexConsumer out = glow(buffers);
        Matrix4f m = pose.last().pose();
        int rgb = Gun.DIAMONDBACK.flash;
        float red = (rgb >> 16 & 255) / 255f, green = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        float cx = 0, cy = 10 / 16f - 0.5f;
        for (int i = 0; i < lit; i++) {
            float z = COIL_Z[i] / 16 - 0.5f, pulse = 0.75f + 0.25f * Mth.sin(time * 0.9f - i * 1.3f);
            // A frame of light just outside the copper coil (see weapon_models.py: it grows 0.15 px per coil toward the breech).
            float grow = 0.15f * (COIL_Z.length - 1 - i);
            float ix = (2.2f + grow) / 16, iy = (4.6f + grow) / 16, spread = (0.9f + 0.5f * pulse) / 16;
            float ox = ix + spread, oy = iy + spread;
            float[][] sides = {{-ix, iy, ix, iy, ox, oy, -ox, oy}, {ix, iy, ix, -iy, ox, -oy, ox, oy},
                    {ix, -iy, -ix, -iy, -ox, -oy, ox, -oy}, {-ix, -iy, -ix, iy, -ox, oy, -ox, -oy}};
            for (float[] q : sides)
                quad(out, m, new Vector3f(cx + q[0], cy + q[1], z), new Vector3f(cx + q[2], cy + q[3], z),
                        new Vector3f(cx + q[4], cy + q[5], z), new Vector3f(cx + q[6], cy + q[7], z),
                        1, 1, 1, 0.8f * pulse, red, green, blue, 0);
        }
        // The channel between the rails, both sides, brighter the further the charge has gone.
        float glow = 0.25f + 0.6f * full, half = 1.6f / 16, back = 8 / 16f - 0.5f, front = -15.5f / 16 - 0.5f;
        for (float x : new float[]{-0.6f / 16, 0.6f / 16})
            quad(out, m, new Vector3f(x, cy - half, back), new Vector3f(x, cy + half, back), new Vector3f(x, cy + half, front), new Vector3f(x, cy - half, front),
                    red, green, blue, glow, red, green, blue, glow);
        // The slug's glow at the muzzle.
        float size = (0.8f + 3.2f * full) / 16, mz = -16.4f / 16 - 0.5f;
        float core = 0.5f + 0.4f * full;
        for (int s = 0; s < 16; s++) {
            float a0 = Mth.TWO_PI * s / 16, a1 = Mth.TWO_PI * (s + 1) / 16;
            Vector3f c = new Vector3f(0, cy, mz);
            quad(out, m, c, c, new Vector3f(Mth.cos(a1) * size, cy + Mth.sin(a1) * size, mz), new Vector3f(Mth.cos(a0) * size, cy + Mth.sin(a0) * size, mz),
                    1, 1, 1, core, red, green, blue, 0);
        }
        long seed = (long) (time / 2);
        muzzleFlashAt(out, m, new Vector3f(0, cy, mz), size * 1.6f, 0.4f + 0.5f * full, rgb, seed);
    }

    /** A quad drawn from both sides; the first two corners in one colour, the last two in another. */
    private static void quad(VertexConsumer out, Matrix4f m, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                             float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        out.addVertex(m, a.x, a.y, a.z).setColor(r0, g0, b0, a0);
        out.addVertex(m, b.x, b.y, b.z).setColor(r0, g0, b0, a0);
        out.addVertex(m, c.x, c.y, c.z).setColor(r1, g1, b1, a1);
        out.addVertex(m, d.x, d.y, d.z).setColor(r1, g1, b1, a1);
        out.addVertex(m, d.x, d.y, d.z).setColor(r1, g1, b1, a1);
        out.addVertex(m, c.x, c.y, c.z).setColor(r1, g1, b1, a1);
        out.addVertex(m, b.x, b.y, b.z).setColor(r0, g0, b0, a0);
        out.addVertex(m, a.x, a.y, a.z).setColor(r0, g0, b0, a0);
    }

    // ------------------------------------------------------------------ crosshair and hit marker

    /** The game's crosshair is put away while a gun is out; the gun's own is drawn in its place (see {@link #renderHud}). */
    @SubscribeEvent
    public static void onCrosshair(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.options.getCameraType().isFirstPerson() && Gun.of(mc.player.getMainHandItem()) != null) event.setCanceled(true);
    }

    private static BufferBuilder buffer;

    public static void renderHud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson() || mc.screen != null) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        Gun gun = Gun.of(player.getMainHandItem());
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // The Diamondback's fire control brings its own reticle.
        if (gun != null && gun != Gun.DIAMONDBACK) {
            // The Helioscope's glass is the sight while a flare is out.
            float shown = 1 - Mth.clamp(Math.max(aim(partial), gun == Gun.HELIOSCOPE && helioFlaring() ? 1 : 0) * 1.8f, 0, 1);
            if (shown > 0) crosshair(m, cx, cy, Mth.lerp(partial, spreadO, spread), shown);
            float cooling = player.getCooldowns().getCooldownPercent(player.getMainHandItem().getItem(), partial);
            if (cooling > 0 && shown > 0) ring(m, cx, cy, 10, 11.5f, 1 - cooling, withAlpha(0xFFFFFFFF, 0.75f * shown));
        }
        if (gun != null && shotGun == gun) flash(m, g.guiWidth(), g.guiHeight(), gun, age(shotAt), scopeAlpha(partial));
        float age = age(markerAt), life = markerKill ? 0.55f : 0.3f;
        if (markerAt != 0 && age < life) marker(m, cx, cy, age, life);
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /**
     * The shot lights up the whole view for a moment, in the gun's colour. Through the scope, where the gun itself is out
     * of sight, a bloom fills the middle of the lens as well.
     */
    private static void flash(Matrix4f m, float width, float height, Gun gun, float age, float scope) {
        float strength = 1 - age / (FLASH * 1.6f);
        if (strength <= 0) return;
        strength *= strength;
        float power = 1 + 0.35f * shotPower;
        rect(m, 0, 0, width, height, withAlpha(0xFF000000 | gun.flash, Math.min(0.5f, 0.16f * power * strength)));
        if (scope <= 0) return;
        float cx = width / 2, cy = height / 2, radius = height * 0.22f * power;
        int core = withAlpha(0xFFFFFFFF, 0.85f * strength * scope), edge = withAlpha(0xFF000000 | gun.flash, 0);
        int mid = withAlpha(0xFF000000 | gun.flash, 0.55f * strength * scope);
        int segments = 32;
        for (int i = 0; i < segments; i++) {
            float a0 = Mth.TWO_PI * i / segments, a1 = Mth.TWO_PI * (i + 1) / segments;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1), r = radius * 0.3f;
            buffer.addVertex(m, cx, cy, 0).setColor(core);
            buffer.addVertex(m, cx, cy, 0).setColor(core);
            buffer.addVertex(m, cx + c1 * r, cy + s1 * r, 0).setColor(mid);
            buffer.addVertex(m, cx + c0 * r, cy + s0 * r, 0).setColor(mid);
            buffer.addVertex(m, cx + c0 * r, cy + s0 * r, 0).setColor(mid);
            buffer.addVertex(m, cx + c1 * r, cy + s1 * r, 0).setColor(mid);
            buffer.addVertex(m, cx + c1 * radius, cy + s1 * radius, 0).setColor(edge);
            buffer.addVertex(m, cx + c0 * radius, cy + s0 * radius, 0).setColor(edge);
        }
    }

    /** Four ticks around a dot, pushed apart by moving and shooting. */
    private static void crosshair(Matrix4f m, float cx, float cy, float spread, float shown) {
        float gap = 3 + Math.min(spread, 24), length = 4;
        int fill = withAlpha(0xFFFFFFFF, 0.9f * shown), edge = withAlpha(0xFF000000, 0.45f * shown);
        for (int i = 0; i < 4; i++) {
            float dx = i == 0 ? 1 : i == 1 ? -1 : 0, dy = i == 2 ? 1 : i == 3 ? -1 : 0;
            float x0 = cx + dx * gap, y0 = cy + dy * gap, x1 = cx + dx * (gap + length), y1 = cy + dy * (gap + length);
            float hx = dx == 0 ? 0.5f : 0, hy = dy == 0 ? 0.5f : 0;
            rect(m, Math.min(x0, x1) - hx - 0.5f, Math.min(y0, y1) - hy - 0.5f, Math.max(x0, x1) + hx + 0.5f, Math.max(y0, y1) + hy + 0.5f, edge);
            rect(m, Math.min(x0, x1) - hx, Math.min(y0, y1) - hy, Math.max(x0, x1) + hx, Math.max(y0, y1) + hy, fill);
        }
        rect(m, cx - 1, cy - 1, cx + 1, cy + 1, edge);
        rect(m, cx - 0.5f, cy - 0.5f, cx + 0.5f, cy + 0.5f, fill);
    }

    /** An X around the crosshair that pops in and fades: white for a hit, red and larger for a kill. */
    private static void marker(Matrix4f m, float cx, float cy, float age, float life) {
        float pop = 1 + 0.6f * (1 - Mth.clamp(age / 0.06f, 0, 1));
        float alpha = 1 - smooth((age / life - 0.5f) * 2);
        int color = withAlpha(markerKill ? 0xFFFF3B3B : 0xFFFFFFFF, alpha);
        float inner = (markerKill ? 4.5f : 4) * pop, outer = (markerKill ? 10 : 8.5f) * pop, half = markerKill ? 0.9f : 0.65f;
        for (int i = 0; i < 4; i++) {
            float dx = (i & 1) == 0 ? 0.7071f : -0.7071f, dy = (i & 2) == 0 ? 0.7071f : -0.7071f;
            float nx = -dy * half, ny = dx * half;
            float ax = cx + dx * inner, ay = cy + dy * inner, bx = cx + dx * outer, by = cy + dy * outer;
            buffer.addVertex(m, ax + nx, ay + ny, 0).setColor(color);
            buffer.addVertex(m, ax - nx, ay - ny, 0).setColor(color);
            buffer.addVertex(m, bx - nx, by - ny, 0).setColor(color);
            buffer.addVertex(m, bx + nx, by + ny, 0).setColor(color);
        }
    }

    /** The reload's progress, a ring filling clockwise from the top. */
    private static void ring(Matrix4f m, float cx, float cy, float inner, float outer, float progress, int color) {
        int segments = 40;
        for (int i = 0; i < segments * progress; i++) {
            float a0 = -Mth.HALF_PI + Mth.TWO_PI * i / segments, a1 = -Mth.HALF_PI + Mth.TWO_PI * Math.min(i + 1, segments * progress) / segments;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buffer.addVertex(m, cx + c0 * inner, cy + s0 * inner, 0).setColor(color);
            buffer.addVertex(m, cx + c0 * outer, cy + s0 * outer, 0).setColor(color);
            buffer.addVertex(m, cx + c1 * outer, cy + s1 * outer, 0).setColor(color);
            buffer.addVertex(m, cx + c1 * inner, cy + s1 * inner, 0).setColor(color);
        }
    }

    private static void rect(Matrix4f m, float x0, float y0, float x1, float y1, int color) {
        buffer.addVertex(m, x0, y1, 0).setColor(color);
        buffer.addVertex(m, x1, y1, 0).setColor(color);
        buffer.addVertex(m, x1, y0, 0).setColor(color);
        buffer.addVertex(m, x0, y0, 0).setColor(color);
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round((color >>> 24) * Mth.clamp(alpha, 0, 1));
        return a << 24 | color & 0xFFFFFF;
    }
}
