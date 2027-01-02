package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** One server-confirmed cast. Clients animate its shape and particles locally. */
public record DivineFx(int caster, int kind, Vec3 start, Vec3 end, int item) implements CustomPacketPayload {
    public static final int SAW=13, SPORE=14, RUSH=15, SPLASH=16, VEIN=17, MOCK=18, AUCTION_WISP=19, STARTER_FLIGHT=20;
    public static final int DRAFT_TICKS=760, GEM_FLIGHT=24;
    public static final int VISION_TICKS=230;
    public static final int OATH_REVEAL=231;
    // Durations shared between the simulation and the client animations, in game ticks.
    public static final int WARD_ACTIVE=30, WARD_TICKS=64, GATE_TRAVEL=22, PIN_TICKS=40, HANG_TICKS=100;
    public static final double WARD_RADIUS=1.5, GATE_RADIUS=.58;
    public static final int CHAIN=0, SLAM=1, WARD=2, COUNTER=3, LINK=4, BIND=5, OATH=6, OATH_LINE=7, RETURN=8, SEAL=9, SKY=10, UNBIND=11, THREAD=12;
    public static final Type<DivineFx> TYPE=new Type<>(WinterSmp.id("divine_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DivineFx> CODEC=StreamCodec.of(
            (buf,p)-> {
                buf.writeVarInt(p.caster);
                buf.writeByte(p.kind);
                buf.writeVec3(p.start);
                buf.writeVec3(p.end);
                buf.writeVarInt(p.item);
            }, buf->new DivineFx(buf.readVarInt(),buf.readUnsignedByte(),buf.readVec3(),buf.readVec3(),buf.readVarInt()));

    public static void send(ServerPlayer p,int kind,Vec3 start,Vec3 end) {
        send(p,kind,start,end,0);
    }

    public static void send(ServerPlayer p,int kind,Vec3 start,Vec3 end,int item) {
        // Remote recipients learn neither the candidate's identity nor their location.
        if(kind==OATH) PacketDistributor.sendToAllPlayers(new DivineFx(0,OATH_LINE,Vec3.ZERO,Vec3.ZERO,0));
        PacketDistributor.sendToPlayersNear(p.serverLevel(),null,start.x,start.y,start.z,96,
                new DivineFx(p.getId(),kind,start,end,item));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
