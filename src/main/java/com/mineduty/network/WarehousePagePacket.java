package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record WarehousePagePacket(String warehouseId, String warehouseName, List<String> tags,
                                  int page, int pageCount, int uniqueItems, long totalItems,
                                  List<WarehouseItemView> items) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(warehouseId, 64);
        buffer.writeUtf(warehouseName, 128);
        buffer.writeVarInt(tags.size());
        for (String tag : tags) {
            buffer.writeUtf(tag, 128);
        }
        buffer.writeVarInt(page);
        buffer.writeVarInt(pageCount);
        buffer.writeVarInt(uniqueItems);
        buffer.writeVarLong(Math.max(0L, totalItems));
        buffer.writeVarInt(items.size());
        for (WarehouseItemView item : items) {
            item.encode(buffer);
        }
    }

    public static WarehousePagePacket decode(FriendlyByteBuf buffer) {
        String id = buffer.readUtf(64);
        String name = buffer.readUtf(128);
        int tagCount = Math.min(64, buffer.readVarInt());
        List<String> tags = new ArrayList<>(tagCount);
        for (int i = 0; i < tagCount; i++) {
            tags.add(buffer.readUtf(128));
        }
        int page = buffer.readVarInt();
        int pageCount = buffer.readVarInt();
        int uniqueItems = buffer.readVarInt();
        long totalItems = buffer.readVarLong();
        int size = Math.min(64, buffer.readVarInt());
        List<WarehouseItemView> items = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            items.add(WarehouseItemView.decode(buffer));
        }
        return new WarehousePagePacket(id, name, List.copyOf(tags), page, pageCount,
                uniqueItems, totalItems, List.copyOf(items));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientShopHandler.receiveWarehousePage(this)));
        context.setPacketHandled(true);
    }
}
