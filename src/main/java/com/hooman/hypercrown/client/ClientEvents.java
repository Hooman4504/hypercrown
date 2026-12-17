package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.dev.DeveloperWorkspace;
import com.hooman.hypercrown.network.ActivateAbilityPayload;
import com.hooman.hypercrown.network.ClientCrownState;
import com.hooman.hypercrown.network.OpenCrownForgePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.List;

@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.68f, 0.32f, 1.0f), 0.72f);
    /** The slot whose key is held to charge the Energy Beam, or -1. */
    private static int beamSlot = -1;
    private static int beamChargeTicks;
    /** The charged move held on {@link #beamSlot}: the Energy Beam or Backblast. */
    private static Ability chargeMove = Ability.ENERGY_BEAM;
    /** The slot whose key is held to keep a Black Hole open, or -1 (letting go tells the server to close it). */
    private static int holeSlot = -1;
    /** The move key Zero Hook was thrown with, while it is held, or -1. */
    private static int hookSlot = -1;
    private static final boolean[] SLOT_DOWN = new boolean[com.hooman.hypercrown.crown.CrownMoves.COUNT];

    public static boolean isBeamCharging() {
        return beamSlot >= 0;
    }

    /** Whether this charged move (the Energy Beam or Backblast) is being charged. */
    public static boolean isCharging(Ability ability) {
        return beamSlot >= 0 && chargeMove == ability;
    }

    public static float beamChargeProgress() {
        return Math.min(1.0f, beamChargeTicks / (float) chargeTicks(chargeMove));
    }

    /** Ticks to a full charge: the Energy Beam's two seconds, Backblast's one. */
    private static int chargeTicks(Ability move) {
        return move == Ability.BACKBLAST ? com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_CHARGE_TICKS
                : com.hooman.hypercrown.crown.CrownTuning.BEAM_CHARGE_TICKS;
    }

    /** Lets go of a beam being charged without firing it (the crown was switched to another gem). */
    public static void dropBeam() {
        beamSlot = -1;
        beamChargeTicks = 0;
    }

    /** The abilities the Crown of Tactics' HUD lists: its own. */
    public static List<Ability> displayedAbilities(LocalPlayer player) {
        return Ability.ACTIVES.stream().filter(ability -> CrownHelper.has(player, ability)).toList();
    }

    /**
     * The move key an ability is on right now, or null: a Crown of Tactics move's (none for the two an offhand gem has
     * taken over), or a Hypercrown move's.
     */
    public static KeyMapping keyFor(LocalPlayer player, Ability ability) {
        if (ability.tactical()) {
            int slot = ClientSetup.TACTICAL.indexOf(ability);
            if (slot < 0 || offhandGem(player) != null && gemSlot(slot)) return null;
            return ClientSetup.MOVE_KEYS.get(slot);
        }
        int slot = CrownHelper.isHypercrown(player) ? com.hooman.hypercrown.crown.Hyperswap.slotOn(CrownHelper.wornCrown(player), ability)
                : com.hooman.hypercrown.crown.CrownMoves.slotOf(ability);
        return slot < 0 ? null : ClientSetup.MOVE_KEYS.get(slot);
    }

    /** The gem the worn Hypercrown is switched to, or null. */
    private static com.hooman.hypercrown.gem.CatastropheGem activeGem(LocalPlayer p) {
        com.hooman.hypercrown.crown.CrownGems.Socketed active = com.hooman.hypercrown.crown.CrownGems.active(CrownHelper.wornCrown(p));
        return active == null ? null : active.gem();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ClientCrownState.tick();
        while (ClientSetup.DEVELOPER.consumeClick()) DeveloperToolClient.open();
        while (ClientSetup.BAN_BOARD.consumeClick()) if (mc.screen == null) BanBoardScreen.open();
        handleKeys(mc.player);
        spawnTrails(mc);
    }

    /** The catastrophe gem in the offhand, or null. */
    private static com.hooman.hypercrown.item.CatastropheGemItem offhandGem(LocalPlayer p) {
        return p.getOffhandItem().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem item ? item : null;
    }

    /** Whether a move key is one an offhand gem uses (its ability's or its ultimate's). */
    private static boolean gemSlot(int slot) {
        return slot == ClientSetup.GEM_ABILITY_SLOT || slot == ClientSetup.GEM_ULTIMATE_SLOT;
    }

    /**
     * An offhand gem's move key. The ability goes to the server, which reads the offhand itself. The ultimate takes the
     * same path as right-clicking the gem in the main hand, confirmation screen included.
     */
    private static void gemKey(com.hooman.hypercrown.item.CatastropheGemItem gem, boolean ultimate) {
        if (!ultimate) PacketDistributor.sendToServer(com.hooman.hypercrown.network.GemAbilityPayload.INSTANCE);
        else if (gem.gem().requiresConfirmation()) GemConfirmationScreen.open(gem.gem(), true, gem.isEnhanced());
        else PacketDistributor.sendToServer(new com.hooman.hypercrown.network.GemActivationPayload(gem.gem().ordinal(), true, gem.isEnhanced(), false));
    }

    /** The gem look key: what an enhanced gem in the offhand calls up, in turn: its aura, its stand, both, neither. */
    private static void handleGemLookKey(LocalPlayer p) {
        while (ClientSetup.GEM_LOOK.consumeClick()) {
            boolean auras = com.hooman.hypercrown.config.HypercrownClientConfig.get(com.hooman.hypercrown.config.HypercrownClientConfig.GEM_AURAS, true);
            boolean stands = com.hooman.hypercrown.config.HypercrownClientConfig.get(com.hooman.hypercrown.config.HypercrownClientConfig.GEM_STANDS, false);
            // aura -> stand -> both -> neither -> aura
            boolean nextAuras, nextStands;
            if (auras && !stands) { nextAuras = false; nextStands = true; }
            else if (!auras && stands) { nextAuras = true; nextStands = true; }
            else if (auras) { nextAuras = false; nextStands = false; }
            else { nextAuras = true; nextStands = false; }
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(nextAuras, nextStands);
            String look = nextAuras && nextStands ? "both" : nextAuras ? "aura" : nextStands ? "stand" : "none";
            p.displayClientMessage(Component.translatable("message.hypercrown.gem_look." + look), true);
        }
    }

    /**
     * The keys. The four move keys go to whatever has moves: a worn Hypercrown (it seals offhand gems, so it has all
     * four); otherwise an offhand gem on move 1 (its ability) and move 4 (its ultimate), and a worn Crown of Tactics on
     * the rest (all four without a gem in the offhand).
     */
    private static void handleKeys(LocalPlayer p) {
        handleGemLookKey(p);
        boolean hypercrown = CrownHelper.isHypercrown(p) && CrownHelper.isCrownActive(p);
        while (ClientSetup.FORGE.consumeClick()) {
            if (!hypercrown) continue;
            if (CrownHelper.isAwakened(p) || com.hooman.hypercrown.quest.ForgingQuests.enabled()) PacketDistributor.sendToServer(OpenCrownForgePayload.INSTANCE);
            else p.displayClientMessage(Component.translatable("message.hypercrown.forge.needs_awakening"), true);
        }
        while (ClientSetup.ATELIER.consumeClick()) {
            if (hypercrown) CrownAtelierScreen.open();
            else p.displayClientMessage(Component.translatable("message.hypercrown.atelier.needs_crown"), true);
        }
        while (ClientSetup.CROWN_POWERS.consumeClick()) {
            if (hypercrown) CrownPowersScreen.open();
            else p.displayClientMessage(Component.translatable("message.hypercrown.atelier.needs_crown"), true);
        }
        com.hooman.hypercrown.gem.CatastropheGem gem = hypercrown ? activeGem(p) : null;
        net.minecraft.world.item.ItemStack crown = CrownHelper.wornCrown(p);
        boolean hyperswap = hypercrown && com.hooman.hypercrown.crown.Hyperswap.on(crown);
        while (ClientSetup.BLADES.consumeClick()) if (hypercrown) CrownBar.toggleBlades(p);
        com.hooman.hypercrown.item.CatastropheGemItem offhand = hypercrown ? null : offhandGem(p);
        for (int i = 0; i < com.hooman.hypercrown.crown.CrownMoves.COUNT; i++) {
            KeyMapping key = ClientSetup.MOVE_KEYS.get(i);
            boolean pressed = false;
            while (key.consumeClick()) pressed = true;
            boolean down = key.isDown();
            // A held key repeats its click (the keyboard's own repeat): only a key that wasn't already down counts as a
            // press, or holding one would fire a move again and again (and close a held Black Hole).
            if (SLOT_DOWN[i] && down) pressed = false;
            if (pressed && !hypercrown) {
                Ability tactical = ClientSetup.TACTICAL.get(i);
                if (offhand != null && gemSlot(i)) gemKey(offhand, i == ClientSetup.GEM_ULTIMATE_SLOT);
                else if (CrownHelper.has(p, tactical)) send(tactical, p.isShiftKeyDown(), false);
                else if (gemSlot(i)) p.displayClientMessage(Component.translatable("message.hypercrown.gem.ability_needs_offhand"), true);
            }
            if (pressed && hypercrown) {
                Ability move = gem == null ? null : com.hooman.hypercrown.crown.Hyperswap.moveOn(crown, i);
                CrownBar.pressed(i);
                if (gem == null) p.displayClientMessage(Component.translatable("message.hypercrown.slot_empty"), true);
                else if (hyperswap && move == null) p.displayClientMessage(Component.translatable("message.hypercrown.hyperswap.empty_key", i + 1), true);
                else if (move == null) p.displayClientMessage(Component.translatable("message.hypercrown.move_wip", i + 1,
                        Component.translatable("item.hypercrown." + gem.id())), true);
                else if (!CrownHelper.has(p, move)) p.displayClientMessage(Component.translatable("message.hypercrown.move_unavailable",
                        Component.translatable(move.langKey())), true);
                else if (move == Ability.ENERGY_BEAM || move == Ability.BACKBLAST) {
                    if (ClientCrownState.remaining(move) > 0) send(move, p.isShiftKeyDown(), false); // the server says how long is left
                    else if (beamSlot < 0) { // press starts the charge; letting go fires
                        beamSlot = i;
                        beamChargeTicks = 0;
                        chargeMove = move;
                        send(move, p.isShiftKeyDown(), false);
                    }
                } else if (move == Ability.ZERO_HOOK) { // held: letting go ends a swing (or makes the hook pull, not swing)
                    hookSlot = i;
                    long time = p.level().getGameTime();
                    if (com.hooman.hypercrown.ability.ZeroHook.catchOpen(time))
                        com.hooman.hypercrown.ability.ZeroHook.reelPressedLocally(time); // takes up a creature caught in the air
                    else if (com.hooman.hypercrown.network.ClientCrownState.remaining(Ability.ZERO_HOOK) <= 0
                            && com.hooman.hypercrown.ability.ZeroHook.localMode == com.hooman.hypercrown.ability.ZeroHook.LET_GO)
                        com.hooman.hypercrown.ability.ZeroHook.pressedLocally(time);
                    send(move, p.isShiftKeyDown(), false);
                } else if (move == Ability.BLACK_HOLE) { // held: the press opens it, letting go closes it
                    holeSlot = i;
                    send(move, p.isShiftKeyDown(), false);
                } else send(move, p.isShiftKeyDown(), false);
            }
            SLOT_DOWN[i] = down;
        }
        if (hookSlot >= 0 && !(hypercrown && SLOT_DOWN[hookSlot])) {
            send(Ability.ZERO_HOOK, p.isShiftKeyDown(), true);
            com.hooman.hypercrown.ability.ZeroHook.letGoLocally(p.level().getGameTime());
            hookSlot = -1;
        }
        if (holeSlot >= 0) {
            boolean held = hypercrown && SLOT_DOWN[holeSlot] && gem != null && com.hooman.hypercrown.crown.Hyperswap.moveOn(crown, holeSlot) == Ability.BLACK_HOLE;
            if (!held) {
                send(Ability.BLACK_HOLE, p.isShiftKeyDown(), true);
                holeSlot = -1;
            }
        }
        if (beamSlot >= 0) {
            boolean held = hypercrown && SLOT_DOWN[beamSlot] && gem != null && com.hooman.hypercrown.crown.Hyperswap.moveOn(crown, beamSlot) == chargeMove
                    && CrownHelper.has(p, chargeMove);
            if (held) beamChargeTicks = Math.min(chargeTicks(chargeMove), beamChargeTicks + 1);
            else {
                if (chargeMove == Ability.BACKBLAST) RubyGaugeHud.released(beamChargeProgress(), p.level().getGameTime());
                send(chargeMove, p.isShiftKeyDown(), true);
                beamSlot = -1;
                beamChargeTicks = 0;
            }
        }
    }

    private static void send(Ability a, boolean sneak, boolean released) {
        PacketDistributor.sendToServer(new ActivateAbilityPayload(a.ordinal(), sneak, released));
    }

    /**
     * The sparks a crowned player leaves at their feet as they move: client-only particles, zero network cost. The
     * halo and the aura around the body are drawn by shaders instead (see {@code client.fx.CrownFxPainters}), so
     * nothing floats in front of the wearer's eyes.
     */
    private static void spawnTrails(Minecraft mc) {
        if (mc.level.getGameTime() % 2 != 0) return;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p.isInvisible() || !CrownHelper.isHypercrown(p) || !CrownHelper.isCrownActive(p)) continue;
            if (com.hooman.hypercrown.crown.CrownGems.count(CrownHelper.wornCrown(p)) == 0) continue;
            Vec3 movement = p.getDeltaMovement();
            if (movement.horizontalDistanceSqr() <= 0.01) continue;
            double trailX = p.getX() - movement.x * 1.4;
            double trailZ = p.getZ() - movement.z * 1.4;
            emitVisualParticle(mc, "crown_aura", ParticleTypes.ELECTRIC_SPARK, trailX, p.getY() + 0.18, trailZ, 0, 0.01, 0);
            emitVisualParticle(mc, "crown_aura", VIOLET, trailX, p.getY() + 0.3, trailZ, 0, 0.02, 0);
        }
    }

    private static void emitVisualParticle(Minecraft mc, String effectId, ParticleOptions source,
                                           double x, double y, double z, double vx, double vy, double vz) {
        DeveloperWorkspace.VisualLayer layer = DeveloperToolClient.visualLayer(effectId, source);
        if (layer != null && (!layer.enabled || layer.density <= 0)) return;
        double density = layer == null ? 1 : layer.density;
        int copies = (int) density;
        if (mc.level.random.nextDouble() < density - copies) copies++;
        if (copies == 0) return;
        ParticleOptions output = DeveloperToolClient.visualParticle(layer, source);
        double spread = layer == null ? 1 : layer.spread;
        for (int i = 0; i < Math.min(4, copies); i++)
            mc.level.addParticle(output, x, y, z, vx * spread, vy * spread, vz * spread);
    }

    /** Drawing the Permafrost Bow narrows the view as a bow's draw does, at its own quicker pace. */
    @SubscribeEvent
    public static void onFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) {
        var player = event.getPlayer();
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof com.hooman.hypercrown.item.PermafrostBowItem)) return;
        float f = Math.min(1, player.getTicksUsingItem() / (float) com.hooman.hypercrown.crown.CrownTuning.BOW_DRAW_TICKS);
        event.setNewFovModifier(event.getNewFovModifier() * (1 - f * f * 0.15f));
    }
}
