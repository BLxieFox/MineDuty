package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record ShopPagePacket(String storeId, String storeName, String storeType,
                             int page, int pageCount, int productCount, long balance,
                             int recoveryPercent, List<ShopProductView> products) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(storeId, 64);
        buffer.writeUtf(storeName, 128);
        buffer.writeUtf(storeType, 64);
        buffer.writeVarInt(page);
        buffer.writeVarInt(pageCount);
        buffer.writeVarInt(productCount);
        buffer.writeVarLong(Math.max(0L, balance));
        buffer.writeByte(recoveryPercent);
        buffer.writeVarInt(products.size());
        for (ShopProductView product : products) {
            product.encode(buffer);
        }
    }

    public static ShopPagePacket decode(FriendlyByteBuf buffer) {
        String storeId = buffer.readUtf(64);
        String storeName = buffer.readUtf(128);
        String storeType = buffer.readUtf(64);
        int page = buffer.readVarInt();
        int pageCount = buffer.readVarInt();
        int productCount = buffer.readVarInt();
        long balance = buffer.readVarLong();
        int recoveryPercent = buffer.readUnsignedByte();
        int size = Math.min(64, buffer.readVarInt());
        List<ShopProductView> products = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            products.add(ShopProductView.decode(buffer));
        }
        return new ShopPagePacket(storeId, storeName, storeType, page, pageCount,
                productCount, balance, recoveryPercent, products);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientShopHandler.receivePage(this)));
        context.setPacketHandled(true);
    }
}
