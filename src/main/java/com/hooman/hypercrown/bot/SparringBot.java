package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.stats.Stat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A sparring bot: a real server-side player with no game behind it, played by {@link BotBrain}. Being a player, it moves,
 * hits, crits, blocks, takes knockback and uses items and the crown's moves exactly as a player does, so what works on it
 * works on people.
 *
 * <p>It is in its level (so it is seen, hit and targeted like any player) but not in the server's player list: it isn't
 * online as far as anything that counts players is concerned (votes, the crown's pause, the tab list), it has no
 * connection (what is sent to it goes nowhere), earns no stats or advancements, isn't saved, and doesn't change
 * dimension. When it dies it drops nothing, and is gone a second later ({@link SparringBots}).</p>
 */
public class SparringBot extends ServerPlayer {
    final BotBrain brain;
    final BotSkill skill;
    final BotKit kit;
    final List<CatastropheGem> gems;
    /** What it fights: a player (by profile id) or any creature (by entity id). */
    @Nullable UUID target;
    /** Set once it has been taken out of the world. */
    boolean gone;
    /** For tests: a body with no one playing it. */
    boolean passive;
    private @Nullable PlayerAdvancements noAdvancements;

    SparringBot(ServerLevel level, GameProfile profile, BotSkill skill, BotKit kit, List<CatastropheGem> gems) {
        super(level.getServer(), level, profile, ClientInformation.createDefault());
        new BotNetHandler(level.getServer(), this); // sets this.connection
        this.skill = skill;
        this.kit = kit;
        this.gems = List.copyOf(gems);
        this.entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F); // every skin layer on
        this.brain = new BotBrain(this);
    }

    public BotSkill skill() { return skill; }
    /** For tests and screenshots: stand still, played by no one. */
    public void setPassive(boolean passive) { this.passive = passive; }
    public BotKit kit() { return kit; }
    /** What it is busy with (its current play's name, or "fighting"), for tests and screenshots. */
    public String doing() { return brain.doing(); }
    public List<CatastropheGem> gems() { return gems; }

    /** What it is fighting now, if that is here and alive (a player who has died is fought again once they respawn). */
    public @Nullable LivingEntity target() {
        if (target == null) return null;
        ServerPlayer player = getServer().getPlayerList().getPlayer(target);
        Entity entity = player != null ? player : serverLevel().getEntity(target);
        if (!(entity instanceof LivingEntity living) || living.level() != level() || !living.isAlive() || living.isRemoved()) return null;
        if (living instanceof net.minecraft.world.entity.player.Player p && (p.isCreative() || p.isSpectator())) return null;
        return living;
    }

    public void setTarget(@Nullable Entity entity) {
        this.target = entity == null ? null : entity.getUUID();
        FightTracker.begin(this, entity);
    }

    @Override
    public void tick() {
        if (gone) return;
        // What a client's movement packets would do: keep the chunks about it loaded and its tracking up to date.
        serverLevel().getChunkSource().move(this);
        if (isAlive() && !passive) brain.tick();
        super.tick();
        doTick(); // the player's own tick (moving, using items, attack charge), which a connection's tick runs for a person
        getFoodData().setFoodLevel(20); // it never goes hungry (it still uses up saturation, so healing slows as it does)
        if (isRemoved() || (isDeadOrDying() && deathTime >= 20)) SparringBots.remove(this);
    }

    /** A person's falls are measured by their own game; the bot's here, so it falls, crits and smashes as they do. */
    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        doCheckFallDamage(0, y, 0, onGround);
    }

    @Override
    public void die(DamageSource source) {
        if (dead) return;
        dead = true;
        setPose(Pose.DYING);
        brain.stop();
        Component how = getCombatTracker().getDeathMessage();
        FightTracker.end(this, FightReport.WON, how);
        SparringBots.died(this, how);
    }

    @Override
    public @Nullable Entity changeDimension(DimensionTransition transition) {
        return null;
    }

    @Override
    public void awardStat(Stat<?> stat, int amount) {}

    @Override
    public PlayerAdvancements getAdvancements() {
        if (noAdvancements == null) noAdvancements = new FakePlayer.FakePlayerAdvancements(getServer().getFixerUpper(),
                getServer().getPlayerList(), getServer().getAdvancements(),
                getServer().getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(getUUID() + ".json"), this);
        return noAdvancements;
    }

    @Override
    public void displayClientMessage(Component message, boolean actionBar) {}

    /** A connection to nowhere: the bot has no game to send anything to. */
    static final class BotConnection extends Connection {
        BotConnection() {
            super(PacketFlow.SERVERBOUND);
        }

        @Override
        public void setListenerForServerboundHandshake(PacketListener listener) {}
    }

    /** Its side of that connection: sends nothing; teleports move it at once, as there is no game to wait on. */
    static final class BotNetHandler extends ServerGamePacketListenerImpl {
        BotNetHandler(MinecraftServer server, ServerPlayer player) {
            super(server, new BotConnection(), player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        }

        @Override
        public void tick() {}

        @Override
        public void resetPosition() {}

        @Override
        public void send(Packet<?> packet) {}

        @Override
        public void send(Packet<?> packet, @Nullable PacketSendListener listener) {}

        @Override
        public void disconnect(Component reason) {}

        @Override
        public void disconnect(DisconnectionDetails details) {}

        @Override
        public boolean hasChannel(ResourceLocation payloadId) {
            return false;
        }

        @Override
        public void teleport(double x, double y, double z, float yaw, float pitch, Set<RelativeMovement> relative) {
            player.absMoveTo(x, y, z, yaw, pitch);
            player.setYHeadRot(yaw);
        }
    }
}
