package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record WarehousePageRequestPacket(String warehouseId, int page) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(warehouseId, 64);
        buffer.writeVarInt(page);
    }

    public static WarehousePageRequestPacket decode(FriendlyByteBuf buffer) {
        return new WarehousePageRequestPacket(buffer.readUtf(64), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().warehouses()
                        .handlePageRequest(context.getSender(), warehouseId, page);
            }
        });
        context.setPacketHandled(true);
    }
}
