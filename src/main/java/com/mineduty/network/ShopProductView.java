package com.mineduty.network;

import com.mineduty.data.ShopProduct;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

public record ShopProductView(String id, String tag, ItemStack stack, long price,
                              long sellPrice, long stock, boolean unlimited, long owned) {
    public static ShopProductView from(ShopProduct product, int recoveryPercent, long owned) {
        return new ShopProductView(product.id(), product.tag(), product.stack(), product.price(),
                product.sellPrice(recoveryPercent), product.stock(), product.unlimited(), owned);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(id, 64);
        buffer.writeUtf(tag, 128);
        buffer.writeItem(stack);
        buffer.writeVarLong(price);
        buffer.writeVarLong(sellPrice);
        buffer.writeVarLong(Math.max(0L, stock));
        buffer.writeBoolean(unlimited);
        buffer.writeVarLong(Math.max(0L, owned));
    }

    public static ShopProductView decode(FriendlyByteBuf buffer) {
        return new ShopProductView(buffer.readUtf(64), buffer.readUtf(128), buffer.readItem(),
                buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                buffer.readBoolean(), buffer.readVarLong());
    }
}
