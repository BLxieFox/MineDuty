package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record ShopPageRequestPacket(String storeId, int page) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(storeId, 64);
        buffer.writeVarInt(page);
    }

    public static ShopPageRequestPacket decode(FriendlyByteBuf buffer) {
        return new ShopPageRequestPacket(buffer.readUtf(64), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().stores().handlePageRequest(context.getSender(), storeId, page);
            }
        });
        context.setPacketHandled(true);
    }
}
