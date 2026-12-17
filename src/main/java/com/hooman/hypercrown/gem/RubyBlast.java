package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The Apocalyptic Ruby's blast, for its moves to set off: only the look and the sound (drawn by
 * {@code client/fx/RubyBlastPainters}), no damage or block breaking, which each move does its own way. A deep boom with
 * a crack on top, from vanilla's explosion and firework sounds pitched down, and for the bigger ones thunder rolling
 * after. For operators, {@code /hypercrown fx rubyblast [small|medium|large]} sets one off where they look, to see it.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class RubyBlast {
    private RubyBlast() {}

    /** How long the effect lasts on screen, in ticks (the scorch mark is the last of it). */
    public static final int DURATION = 80;
    /** Blasts this big or bigger leave a mushroom cloud, so last longer: about twelve seconds. */
    public static final float MUSHROOM_RADIUS = 7;
    public static final int MUSHROOM_DURATION = 250;

    public enum Size {
        SMALL(3), MEDIUM(5), LARGE(8);
        public final float radius;
        Size(float radius) { this.radius = radius; }
    }

    /**
     * Sets off the blast's look and sound at a place, {@code radius} blocks across in each direction (3 to 8 or so).
     * {@code direction}, if given, throws its sparks and smoke that way (a blast behind a player that launches them).
     */
    public static void play(ServerLevel level, Vec3 at, float radius, @Nullable Vec3 direction) {
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, at, direction, radius, 0,
                radius >= MUSHROOM_RADIUS ? MUSHROOM_DURATION : DURATION,
                level.getRandom().nextLong(), GemVisuals.FLAG_BLAST, null);
        float size = Math.max(0.5f, radius / 5f);
        float jitter = (level.getRandom().nextFloat() - 0.5f) * 0.08f;
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.5f * size, 0.55f + jitter);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.0f * size, 0.8f + jitter);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 2.5f * size, 0.6f + jitter);
        if (radius >= 5) level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.5f * size, 0.65f + jitter);
    }

    /**
     * The directional blast, for the moves that launch (Z) or redirect (X): from {@code at}, a jet of fire along
     * {@code direction}, {@code radius} setting its size (it reaches about 2.4 times that, or the first block in its way).
     */
    public static void jet(ServerLevel level, Vec3 at, float radius, Vec3 direction) {
        jet(level, at, radius, direction, 0);
    }

    /**
     * As above, the cone starting {@code base} wide: 0 from a point (Third Law), 1 from a broad base, for a blast that is
     * more a direction than a point (the blast behind you that launches you).
     */
    public static void jet(ServerLevel level, Vec3 at, float radius, Vec3 direction, float base) {
        jet(level, at, radius, direction, base, -1, 0);
    }

    /** As above, telling clients who fired it ({@code shooter}, an entity id) and how strong it was (0 to 1): Third Law's gauge. */
    public static void jet(ServerLevel level, Vec3 at, float radius, Vec3 direction, float base, int shooter, float power) {
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, at, direction.normalize(), radius, 0, DURATION,
                level.getRandom().nextLong(), GemVisuals.FLAG_BLAST, new float[]{1, Math.max(0, Math.min(1, base)), shooter, power});
        float size = Math.max(0.5f, radius / 5f);
        float jitter = (level.getRandom().nextFloat() - 0.5f) * 0.08f;
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.5f * size, 0.7f + jitter);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 2.5f * size, 0.75f + jitter);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.5f * size, 0.55f + jitter);
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("fx").then(Commands.literal("rubyjet")
                        .executes(ctx -> previewJet(ctx.getSource().getPlayerOrException(), Size.MEDIUM, 0))
                        .then(Commands.argument("size", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[]{"small", "medium", "large"}, b))
                                .executes(ctx -> {
                                    Size size = size(ctx.getSource(), StringArgumentType.getString(ctx, "size"));
                                    return size == null ? 0 : previewJet(ctx.getSource().getPlayerOrException(), size, 0);
                                })
                                .then(Commands.literal("narrow").executes(ctx -> {
                                    Size size = size(ctx.getSource(), StringArgumentType.getString(ctx, "size"));
                                    return size == null ? 0 : previewJet(ctx.getSource().getPlayerOrException(), size, 0);
                                }))
                                .then(Commands.literal("wide").executes(ctx -> {
                                    Size size = size(ctx.getSource(), StringArgumentType.getString(ctx, "size"));
                                    return size == null ? 0 : previewJet(ctx.getSource().getPlayerOrException(), size, 1);
                                }))))
                        .then(Commands.literal("rubyblast")
                        .executes(ctx -> preview(ctx.getSource().getPlayerOrException(), Size.MEDIUM))
                        .then(Commands.argument("size", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[]{"small", "medium", "large"}, b))
                                .executes(ctx -> {
                                    Size size = size(ctx.getSource(), StringArgumentType.getString(ctx, "size"));
                                    return size == null ? 0 : preview(ctx.getSource().getPlayerOrException(), size);
                                })))));
    }

    private static @Nullable Size size(net.minecraft.commands.CommandSourceStack source, String name) {
        try {
            return Size.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.translatable("command.hypercrown.fx.no_such_size", name.toLowerCase(Locale.ROOT)));
            return null;
        }
    }

    /** A jet fired from three blocks in front of the player, the way they look. */
    public static int previewJet(ServerPlayer player, Size size, float base) {
        Vec3 look = player.getLookAngle();
        jet(player.serverLevel(), player.getEyePosition().add(look.scale(3)), size.radius, look, base);
        return 1;
    }

    /** Where the player looks (up to 64 blocks, else 16 ahead): sets one off there. */
    static int preview(ServerPlayer player, Size size) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(64)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 at = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : eye.add(look.scale(16));
        play(player.serverLevel(), at, size.radius, null);
        return 1;
    }
}
