package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.network.GemStatePayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Twice a second, tells each player the state of the gem in their offhand, for the gem HUD. Display only. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemHudSync {
    private GemHudSync() {}

    private static final int INTERVAL = 10;

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || player.tickCount % INTERVAL != 0) return;
        CrownPlayerData data = CrownHelper.data(player);
        GemStatePayload state = state(player);
        if (state.gem() < 0 && !data.gemHudShown) return;
        data.gemHudShown = state.gem() >= 0;
        PacketDistributor.sendToPlayer(player, state);
    }

    /** What the HUD should show for this player's offhand gem. */
    public static GemStatePayload state(ServerPlayer player) {
        GemPowers.Held held = GemPowers.offhand(player);
        if (held == null || com.hooman.hypercrown.ability.CrownHelper.sealsGems(player)) return GemStatePayload.NONE;
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        String refusal = GemActivationHandler.ultimateRefusal(held.stack());
        int ultimate = held.quality().dormant() ? GemStatePayload.ULTIMATE_DORMANT
                : !held.quality().ultimate() ? GemStatePayload.ULTIMATE_CRACKED
                : refusal != null ? GemStatePayload.ULTIMATE_SPENT : GemStatePayload.ULTIMATE_READY;
        int resource = 0, resourceMax = 0;
        if (held.gem() == CatastropheGem.THUNDER_DIAMOND) { resource = data.gemStatic; resourceMax = GemTuning.STATIC_MAX; }
        if (held.gem() == CatastropheGem.SOLAR_OPAL) { resource = data.gemSunlight; resourceMax = GemTuning.SUN_STORE_MAX; }
        if (held.gem() == CatastropheGem.TIME_QUARTZ && data.gemAnchorUntil > now) { resource = (int) (data.gemAnchorUntil - now); resourceMax = GemTuning.ANCHOR_TICKS; }
        return new GemStatePayload(held.gem().ordinal(), held.quality().tier(),
                (int) Math.min(Integer.MAX_VALUE, data.gemRemaining(GemPowers.abilityKey(held.gem()), now)),
                (int) Math.min(Integer.MAX_VALUE, data.gemRemaining(held.gem().id(), now)),
                ultimate, resource, resourceMax, !GemBinding.enabled() || GemBinding.ownedBy(held.stack(), player) ? GemStatePayload.YOURS
                        : GemBinding.owner(held.stack()) == null ? GemStatePayload.UNBOUND : GemStatePayload.OTHERS);
    }
}
