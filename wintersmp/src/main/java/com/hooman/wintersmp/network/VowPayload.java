package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** A gem is held over the shrine, broken, or given back. Clients animate it by the times here, from when each arrives. */
public record VowPayload(int caster, int stage, Vec3 from, Vec3 center, int gem) implements CustomPacketPayload {
    public static final int HELD=0, BROKEN=1, KEPT=2;
    /** From the drop: they ask, and from {@code ASKED} the player can let go. */
    public static final int ASK=46, ASKED=72;
    /** While the player makes up their mind each of the seven says one line, the first at {@code FIRST} and then this far apart. */
    public static final int FIRST=ASKED+70, EACH=120;
    /** Ticks of sneaking to let go, and how long they wait for it: until some time after the last line. */
    public static final int HOLD=60, PATIENCE=1200;
    /**
     * From letting go: the gem's power is drawn out of it, and it grows more unstable, until all goes quiet ({@code HUSH});
     * it goes off ({@code BLAST}) and the seven hold that in; they let it out upwards ({@code RELEASE}); they are one
     * again, and speak.
     */
    public static final int HUSH=126, BLAST=141, RELEASE=173, MERGED=226, SPEECH=242;
    /** Once they have spoken of the trials they drop the book to its owner: as the second line of {@code oath} has been read. */
    public static final int BOOK=SPEECH+236;

    public static final Type<VowPayload> TYPE=new Type<>(WinterSmp.id("vow"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VowPayload> CODEC=StreamCodec.of(
            (buf,p)-> {
                buf.writeVarInt(p.caster);
                buf.writeByte(p.stage);
                buf.writeVec3(p.from);
                buf.writeVec3(p.center);
                buf.writeVarInt(p.gem);
            }, buf->new VowPayload(buf.readVarInt(),buf.readUnsignedByte(),buf.readVec3(),buf.readVec3(),buf.readVarInt()));

    /** Nobody else is told what it means, but the lights can be seen by anyone near. */
    public static void send(ServerPlayer p,int stage,Vec3 from,Vec3 center,int gem) {
        PacketDistributor.sendToPlayersNear(p.serverLevel(),null,center.x,center.y,center.z,96,new VowPayload(p.getId(),stage,from,center,gem));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
