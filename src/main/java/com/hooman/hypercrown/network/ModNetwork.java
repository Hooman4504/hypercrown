package com.hooman.hypercrown.network;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.dev.DeveloperToolService;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.forge.CrownForgeHandler;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/** Payload registration, server-side packet handlers, and cooldown sync. */
public final class ModNetwork {

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("9");
        r.playToClient(com.hooman.hypercrown.ban.BanState.TYPE, com.hooman.hypercrown.ban.BanState.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.BanClient.receive(p)));
        r.playToServer(com.hooman.hypercrown.ban.BanAction.TYPE, com.hooman.hypercrown.ban.BanAction.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.hooman.hypercrown.ban.Bans.handle(player, p);
        }));
        r.playToServer(CrownStylePayload.TYPE, CrownStylePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) CrownStylePayload.apply(player, p.style());
        }));
        r.playToServer(CrownGemPayload.TYPE, CrownGemPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) CrownGemPayload.apply(player, p);
        }));
        r.playToClient(ShadowstalkPayload.TYPE, ShadowstalkPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.ability.Shadowstalk.receive(ctx.player(), p)));
        r.playToClient(ShootingStarPayload.TYPE, ShootingStarPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.ability.ShootingStar.receive(ctx.player(), p)));
        r.playToServer(StarThrustPayload.TYPE, StarThrustPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player)
                com.hooman.hypercrown.ability.CrownHelper.data(player).starThrust = p.held() && com.hooman.hypercrown.ability.ShootingStar.active(player);
        }));
        r.playToClient(CrownIntroPayload.TYPE, CrownIntroPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.CrownIntro.play()));
        r.playToServer(GemAbilityPayload.TYPE, GemAbilityPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.hooman.hypercrown.gem.GemPowers.useAbility(player);
        }));
        r.playToServer(StarterGemChoicePayload.TYPE, StarterGemChoicePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.hooman.hypercrown.gem.StarterGems.choose(player, p.gem());
        }));
        r.playToClient(StandActionPayload.TYPE, StandActionPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.stand.GemStands.act(p.entity(), p.action(), p.ticks())));
        r.playToClient(GemStatePayload.TYPE, GemStatePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.GemHud.receive(p)));
        r.playToClient(StarterGemOfferPayload.TYPE, StarterGemOfferPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.StarterGemScreen.open(p.gems(), p.pick())));
        r.playToClient(StarterGemResultPayload.TYPE, StarterGemResultPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.StarterGemScreen.result(p.gem())));
        r.playToServer(ActivateAbilityPayload.TYPE, ActivateAbilityPayload.STREAM_CODEC, ModNetwork::handleActivate);
        r.playToServer(GemActivationPayload.TYPE, GemActivationPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) GemActivationHandler.activate(player, p);
        }));
        r.playToServer(OpenCrownForgePayload.TYPE, OpenCrownForgePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) CrownForgeHandler.open(player);
        }));
        r.playToServer(DeveloperToolRequestPayload.TYPE, DeveloperToolRequestPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) DeveloperToolService.handle(player, p.action(), p.data());
        }));
        r.playToServer(WeaponInputPayload.TYPE, WeaponInputPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.hooman.hypercrown.item.ForgedWeapon.handleInput(player, p.action());
        }));
        r.playToClient(WeaponStatePayload.TYPE, WeaponStatePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.weapon.WeaponClient.receive(p)));
        r.playToClient(HorizonLockPayload.TYPE, HorizonLockPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.weapon.WeaponClient.receive(p)));
        r.playToClient(SyncCooldownsPayload.TYPE, SyncCooldownsPayload.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> ClientCrownState.update(p.remaining(), p.canonicalHypercrown(), ctx.player().getUUID())));
        r.playToClient(GemScreenShakePayload.TYPE, GemScreenShakePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.GemVisualEvents.shake(p.ticks(), p.strength())));
        r.playToClient(GemVisualPayload.TYPE, GemVisualPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.fx.GemFxClient.receive(p)));
        r.playToClient(DeveloperToolSnapshotPayload.TYPE, DeveloperToolSnapshotPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.DeveloperToolClient.receive(p.json())));
        r.playToClient(VisualEffectsSyncPayload.TYPE, VisualEffectsSyncPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.hypercrown.client.DeveloperToolClient.updateVisualEffects(p.json())));
    }

    private static void handleActivate(ActivateAbilityPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (p.ability() < 0 || p.ability() >= Ability.values().length) return; // reject garbage
            ActiveAbilities.handle(sp, Ability.values()[p.ability()], p.sneaking(), p.released());
        });
    }

    public static void syncTo(ServerPlayer sp) {
        CrownPlayerData d = CrownHelper.data(sp);
        long now = sp.getServer().overworld().getGameTime();
        List<Integer> list = new ArrayList<>();
        for (Ability a : Ability.values()) list.add((int) Math.min(Integer.MAX_VALUE, d.remaining(a, now)));
        PacketDistributor.sendToPlayer(sp, new SyncCooldownsPayload(list, CrownHelper.isCanonicalHypercrown(sp)));
    }
}
