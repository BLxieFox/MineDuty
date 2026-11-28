package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record LoadoutEditPagePacket(int loadoutIndex, int slot, int page, int pageCount,
                                    List<ItemStack> selected, List<ItemStack> choices) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(loadoutIndex);
        buffer.writeVarInt(slot);
        buffer.writeVarInt(page);
        buffer.writeVarInt(pageCount);
        buffer.writeVarInt(selected.size());
        for (ItemStack stack : selected) {
            buffer.writeItem(stack);
        }
        buffer.writeVarInt(choices.size());
        for (ItemStack stack : choices) {
            buffer.writeItem(stack);
        }
    }

    public static LoadoutEditPagePacket decode(FriendlyByteBuf buffer) {
        int loadout = buffer.readVarInt();
        int slot = buffer.readVarInt();
        int page = buffer.readVarInt();
        int pageCount = buffer.readVarInt();
        int selectedSize = Math.min(3, buffer.readVarInt());
        List<ItemStack> selected = new ArrayList<>(selectedSize);
        for (int i = 0; i < selectedSize; i++) {
            selected.add(buffer.readItem());
        }
        int choiceSize = Math.min(64, buffer.readVarInt());
        List<ItemStack> choices = new ArrayList<>(choiceSize);
        for (int i = 0; i < choiceSize; i++) {
            choices.add(buffer.readItem());
        }
        return new LoadoutEditPagePacket(loadout, slot, page, pageCount,
                List.copyOf(selected), List.copyOf(choices));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.mineduty.client.ClientLoadoutHandler.receiveEditPage(this)));
        context.setPacketHandled(true);
    }
}
