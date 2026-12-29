package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.GemVisualPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client registry of active gem effects. Effects are created from server visual events, expire on their own
 * timeline, and are cleared when the player changes dimension, disconnects or the level unloads.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class GemFxClient {
    private static final int MAX_EFFECTS = 192;
    private static final Map<Integer, FxEffect> EFFECTS = new LinkedHashMap<>();
    private static ClientLevel lastLevel;

    private GemFxClient() {}

    /** Called on the client thread for every gem visual payload. */
    public static void receive(GemVisualPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(payload.dimension())) return;
        if (payload.action() == GemVisuals.END) { EFFECTS.remove(payload.id()); return; }
        if (payload.action() == GemVisuals.UPDATE) {
            FxEffect effect = EFFECTS.get(payload.id());
            if (effect != null) effect.moveTo(new Vec3(payload.x(), payload.y(), payload.z()), level.getGameTime());
            return;
        }
        if (EFFECTS.containsKey(payload.id())) return; // periodic re-announcement of an effect we already have
        GemVisuals.Kind[] kinds = GemVisuals.Kind.values();
        CatastropheGem[] gems = CatastropheGem.values();
        if (payload.kind() < 0 || payload.kind() >= kinds.length || payload.gem() < 0 || payload.gem() >= gems.length) return;
        FxEffect effect = new FxEffect(payload, kinds[payload.kind()], gems[payload.gem()]);
        if (effect.expired(level.getGameTime())) return;
        while (EFFECTS.size() >= MAX_EFFECTS) {
            Iterator<Integer> oldest = EFFECTS.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        EFFECTS.put(effect.id, effect);
        // The Helioscope's flare carries its engine with it: spooling up as it charges, roaring as it burns.
        if (effect.kind == GemVisuals.Kind.WEAPON && effect.gem == CatastropheGem.SOLAR_OPAL) {
            int mode = Math.round(effect.radius2), holder = Math.round(effect.extra(0, -1));
            if (mode == com.hooman.hypercrown.weapon.WeaponTuning.MODE_FLARE_STAR) FlareSound.charge(effect.id, holder);
            else if (mode == com.hooman.hypercrown.weapon.WeaponTuning.MODE_FLARE_RAY) FlareSound.roar(effect.id, holder, effect.duration);
        }
        // Shooting Star's glow carries the sound of the flight with it.
        if (effect.kind == GemVisuals.Kind.CROWN && Math.round(effect.extra(0, -1)) == CrownVisuals.MODE_STAR)
            StarFlightSound.start(effect.id, Math.round(effect.extra(CrownVisuals.HEADER, -1)));
        // Third Law fired by this player: its gauge shows how strong it was.
        if (effect.gem == CatastropheGem.APOCALYPTIC_RUBY && effect.has(GemVisuals.FLAG_BLAST) && effect.extra(0, 0) == 1
                && Minecraft.getInstance().player != null && Math.round(effect.extra(2, -1)) == Minecraft.getInstance().player.getId())
            com.hooman.hypercrown.client.RubyGaugeHud.thirdLaw(effect.extra(3, 0), level.getGameTime());
        ThunderClient.received(effect);
        if (effect.has(GemVisuals.FLAG_IMPACT)) GemFxPost.impactFrame(new Vec3(payload.x(), payload.y(), payload.z()), Fx.color(effect.gem));
    }

    static Collection<FxEffect> effects() { return EFFECTS.values(); }

    static boolean has(int id) { return EFFECTS.containsKey(id); }

    public static void clear() { EFFECTS.clear(); }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != lastLevel) { // joined another dimension or world
            clear();
            lastLevel = level;
        }
        if (level == null) return;
        long now = level.getGameTime();
        EFFECTS.values().removeIf(effect -> effect.expired(now));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        lastLevel = null;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }
}
