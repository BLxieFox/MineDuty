package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record OpenLoadoutRequestPacket() {
    public void encode(FriendlyByteBuf buffer) {
    }

    public static OpenLoadoutRequestPacket decode(FriendlyByteBuf buffer) {
        return new OpenLoadoutRequestPacket();
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().loadouts().openOverview(context.getSender());
            }
        });
        context.setPacketHandled(true);
    }
}
