package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CloseShopPacket(String storeId) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(storeId, 64);
    }

    public static CloseShopPacket decode(FriendlyByteBuf buffer) {
        return new CloseShopPacket(buffer.readUtf(64));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientShopHandler.closeShop(storeId)));
        context.setPacketHandled(true);
    }
}
