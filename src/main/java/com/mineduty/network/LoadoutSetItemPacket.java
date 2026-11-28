package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LoadoutSetItemPacket(int loadoutIndex, int slot, int page, int choiceIndex) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(loadoutIndex);
        buffer.writeVarInt(slot);
        buffer.writeVarInt(page);
        buffer.writeVarInt(choiceIndex + 1);
    }

    public static LoadoutSetItemPacket decode(FriendlyByteBuf buffer) {
        return new LoadoutSetItemPacket(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt() - 1);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().loadouts().setItem(context.getSender(), this);
            }
        });
        context.setPacketHandled(true);
    }
}
