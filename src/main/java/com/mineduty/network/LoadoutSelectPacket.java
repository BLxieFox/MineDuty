package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LoadoutSelectPacket(int loadoutIndex) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(loadoutIndex);
    }

    public static LoadoutSelectPacket decode(FriendlyByteBuf buffer) {
        return new LoadoutSelectPacket(buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().loadouts().select(context.getSender(), loadoutIndex);
            }
        });
        context.setPacketHandled(true);
    }
}
