package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record OpenAdminPanelPacket(String url) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(url, 512);
    }

    public static OpenAdminPanelPacket decode(FriendlyByteBuf buffer) {
        return new OpenAdminPanelPacket(buffer.readUtf(512));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientShopHandler.openAdminPanel(url)));
        context.setPacketHandled(true);
    }
}
