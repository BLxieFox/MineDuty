package com.mineduty.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

public record LoadoutSummary(ItemStack primary, ItemStack secondary, ItemStack throwable) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeItem(primary);
        buffer.writeItem(secondary);
        buffer.writeItem(throwable);
    }

    public static LoadoutSummary decode(FriendlyByteBuf buffer) {
        return new LoadoutSummary(buffer.readItem(), buffer.readItem(), buffer.readItem());
    }
}
