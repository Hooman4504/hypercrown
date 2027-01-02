package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** The court hears the same quip. Later team changes are addressed to the new member. */
public record CrownRemark(String text) implements CustomPacketPayload {
    public CrownRemark { if(text.length()>56) text=text.substring(0,55)+"…"; }
    public static final Type<CrownRemark> TYPE=new Type<>(WinterSmp.id("crown_remark"));
    public static final StreamCodec<RegistryFriendlyByteBuf,CrownRemark> CODEC=StreamCodec.composite(
            ByteBufCodecs.stringUtf8(128),CrownRemark::text,CrownRemark::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void send(ServerPlayer player) { PacketDistributor.sendToPlayer(player,this); }

    public static CrownRemark sale(String name,int price,int turn) {
        String[] choices;
        if(price==0) choices=new String[]{
                "Nobody bid? Remember that, "+name+".",
                name+", make them regret passing.",
                "They let "+name+" go for free?"};
        else if(price==50) choices=new String[]{
                "Just $50 for "+name+"?",
                name+" for $50. A steal.",
                "I’d have paid more for "+name+"."};
        else if(price>=200) choices=new String[]{
                "$"+price+"? You’d better be good, "+name+".",
                name+", that’s quite a price.",
                "I see why they wanted "+name+"."};
        else choices=new String[]{
                "I had my eye on "+name+".",
                "Good pick. Watch "+name+".",
                name+", you’re up. Don’t disappoint me.",
                "I’d have taken "+name+" too."};
        return new CrownRemark(choices[Math.floorMod(turn,choices.length)]);
    }
}
