package com.hooman.wintersmp.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

public record GiftView(String sender, UUID id, ItemStack stack, int ticks) implements CustomPacketPayload {
    public static final Type<GiftView> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("wintersmp","gift_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf,GiftView> CODEC=StreamCodec.of((b,v)->{
        b.writeUtf(v.sender);
        b.writeUUID(v.id);
        ItemStack.STREAM_CODEC.encode(b,v.stack);
        b.writeVarInt(v.ticks);
    },b->new GiftView(b.readUtf(),b.readUUID(),ItemStack.STREAM_CODEC.decode(b),b.readVarInt()));
    @Override public Type<GiftView> type(){return TYPE;}
}
