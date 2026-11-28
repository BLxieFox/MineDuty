package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record WarehouseWithdrawPacket(String warehouseId, String itemId, int quantity) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(warehouseId, 64);
        buffer.writeUtf(itemId, 64);
        buffer.writeVarInt(quantity);
    }

    public static WarehouseWithdrawPacket decode(FriendlyByteBuf buffer) {
        return new WarehouseWithdrawPacket(buffer.readUtf(64), buffer.readUtf(64),
                buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().warehouses().handleWithdraw(context.getSender(), this);
            }
        });
        context.setPacketHandled(true);
    }
}
