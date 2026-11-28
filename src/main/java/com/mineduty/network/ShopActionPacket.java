package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record ShopActionPacket(String storeId, String productId, int quantity, boolean sell) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(storeId, 64);
        buffer.writeUtf(productId, 64);
        buffer.writeVarInt(quantity);
        buffer.writeBoolean(sell);
    }

    public static ShopActionPacket decode(FriendlyByteBuf buffer) {
        return new ShopActionPacket(buffer.readUtf(64), buffer.readUtf(64),
                buffer.readVarInt(), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().stores().handleAction(context.getSender(), this);
            }
        });
        context.setPacketHandled(true);
    }
}
