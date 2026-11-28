package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record LoadoutOverviewPacket(int selectedIndex, List<LoadoutSummary> loadouts) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(selectedIndex);
        buffer.writeVarInt(loadouts.size());
        for (LoadoutSummary loadout : loadouts) {
            loadout.encode(buffer);
        }
    }

    public static LoadoutOverviewPacket decode(FriendlyByteBuf buffer) {
        int selected = buffer.readVarInt();
        int size = Math.min(5, buffer.readVarInt());
        List<LoadoutSummary> loadouts = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            loadouts.add(LoadoutSummary.decode(buffer));
        }
        return new LoadoutOverviewPacket(selected, List.copyOf(loadouts));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientLoadoutHandler.receiveOverview(this)));
        context.setPacketHandled(true);
    }
}
