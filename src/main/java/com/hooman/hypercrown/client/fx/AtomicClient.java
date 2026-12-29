package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Atomic;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/**
 * What ATOMIC does to a viewer beyond what is drawn in the world ({@link AtomicFx}): the sky and fog turning violet, the
 * silence and the white before the blast, the ash that falls after it, and the pull toward its wearer on this client's own
 * player (the server only guesses at how fast a player is walking, so it can't add to their speed without stopping them).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class AtomicClient {
    private AtomicClient() {}

    private static final float[] FOG = {0.2f, 0.07f, 0.34f};
    private static final DustParticleOptions GLOWING_ASH = new DustParticleOptions(new Vector3f(0.72f, 0.4f, 1f), 0.9f);

    private static float sky, white;
    private static boolean hushed;

    /** How violet the sky is just now (0..1). */
    static float sky() { return sky; }

    /** Whether the game's own clouds are gone from it (they would be drawn over the mushroom cloud, near or far). */
    public static boolean cloudless() { return sky > 0.3f; }

    private static boolean is(FxEffect e, int mode) {
        return e.kind == GemVisuals.Kind.CROWN && Math.round(e.extra(0, -1)) == mode;
    }

    private static float smooth(double t) {
        float c = Fx.clamp01(t);
        return c * c * (3 - 2 * c);
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        sky = 0;
        white = 0;
        float quiet = 0;
        if (mc.level != null && mc.getCameraEntity() != null) {
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            long now = mc.level.getGameTime();
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            for (FxEffect e : GemFxClient.effects()) {
                boolean charge = is(e, CrownVisuals.MODE_ATOMIC_CHARGE);
                if (!charge && !is(e, CrownVisuals.MODE_ATOMIC_BLAST)) continue;
                float age = e.age(now, partial);
                double distance = eye.distanceTo(e.position(now, partial));
                // Whole within the warning's reach, gone a little past it.
                float near = 1 - smooth((distance - CrownTuning.ATOMIC_WARNED * 0.85) / 60);
                float blinding = near * (1 - 0.6f * smooth((distance - CrownTuning.ATOMIC_REACH) / 160));
                if (charge) {
                    float hush = age - CrownTuning.ATOMIC_CHARGE_TICKS;
                    sky = Math.max(sky, near * smooth(age / (CrownTuning.ATOMIC_CHARGE_TICKS * 0.7)));
                    white = Math.max(white, blinding * smooth((hush - 2) / 5));
                    quiet = Math.max(quiet, near * smooth((hush + 2) / 4));
                } else {
                    float end = e.duration;
                    sky = Math.max(sky, near * (1 - 0.6f * smooth((age - 80) / 260)) * (1 - smooth((age - end + 300) / 300)));
                    white = Math.max(white, blinding * (1 - smooth((age - 3) / 26)));
                }
            }
        }
        hush(mc, quiet);
    }

    /** Turns everything down, and back to the player's own volume when it is over (or the world is left). */
    private static void hush(Minecraft mc, float quiet) {
        if (quiet <= 0.001f && !hushed) return;
        hushed = quiet > 0.001f;
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, mc.options.getSoundSourceVolume(SoundSource.MASTER) * (1 - 0.95f * quiet));
    }

    /** The white: over the world, under the HUD. The flash setting turns it down like any other flash. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        float a = white * 0.97f * (float) (double) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        if (a <= 0.004f) return;
        int color = Math.round(Math.min(1, a) * 255) << 24 | 0xF4ECFF;
        event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), color);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (sky <= 0.001f) return;
        float a = sky * 0.85f;
        event.setRed(Mth.lerp(a, event.getRed(), FOG[0]));
        event.setGreen(Mth.lerp(a, event.getGreen(), FOG[1]));
        event.setBlue(Mth.lerp(a, event.getBlue(), FOG[2]));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        for (FxEffect e : GemFxClient.effects()) {
            if (is(e, CrownVisuals.MODE_ATOMIC_CHARGE)) pull(mc, player, e, now);
            else if (is(e, CrownVisuals.MODE_ATOMIC_BLAST)) ash(mc, e, now);
        }
    }

    private static void pull(Minecraft mc, LocalPlayer player, FxEffect e, long now) {
        float age = e.age(now, 0);
        if (age < 0 || age > CrownTuning.ATOMIC_CHARGE_TICKS || player.isCreative() || player.isSpectator() || player.isPassenger()) return;
        int id = Math.round(e.extra(CrownVisuals.HEADER, -1));
        if (id == player.getId()) return;
        Entity wearer = mc.level.getEntity(id);
        if (wearer != null && (wearer.isAlliedTo(player) || player.isAlliedTo(wearer))) return;
        if (com.hooman.hypercrown.ability.Shadowstalk.phased(player)) return;
        Vec3 in = (wearer != null ? wearer.position() : e.position(now, 0)).subtract(player.position());
        double distance = in.length(), across = in.horizontalDistance();
        if (distance > e.radius || across < 1.5) return;
        double strength = CrownTuning.ATOMIC_PULL * Atomic.build(age) * (player.onGround() ? 1 : CrownTuning.ATOMIC_PULL_AIR) / across;
        player.setDeltaMovement(player.getDeltaMovement().add(in.x * strength, 0, in.z * strength));
    }

    /** Ash about the viewer, thickest soon after the blast and near it, some of it still glowing. */
    private static void ash(Minecraft mc, FxEffect e, long now) {
        float age = e.age(now, 0);
        if (age < 70) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double near = 1 - smooth((eye.distanceTo(e.position(now, 0)) - 60) / 70);
        double amount = near * smooth((age - 70) / 100) * Fx.fade((age - e.duration * 0.55) / (e.duration * 0.45));
        RandomSource random = mc.level.random;
        int count = Mth.floor(14 * amount + random.nextFloat());
        for (int i = 0; i < count; i++) {
            double x = eye.x + (random.nextDouble() - 0.5) * 36, y = eye.y - 3 + random.nextDouble() * 15, z = eye.z + (random.nextDouble() - 0.5) * 36;
            boolean glowing = random.nextInt(5) == 0;
            mc.level.addParticle(glowing ? GLOWING_ASH : random.nextInt(3) == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, x, y, z, 0, -0.05, 0);
        }
    }
}
