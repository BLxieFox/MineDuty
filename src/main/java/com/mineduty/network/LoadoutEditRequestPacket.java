package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LoadoutEditRequestPacket(int loadoutIndex, int slot, int page) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(loadoutIndex);
        buffer.writeVarInt(slot);
        buffer.writeVarInt(page);
    }

    public static LoadoutEditRequestPacket decode(FriendlyByteBuf buffer) {
        return new LoadoutEditRequestPacket(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (context.getSender() != null) {
                NetworkHandler.runtime().loadouts().openEditor(context.getSender(),
                        loadoutIndex, slot, page);
            }
        });
        context.setPacketHandled(true);
    }
}
