package com.mineduty.network;

import com.mineduty.data.WarehouseItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

public record WarehouseItemView(String id, String tag, ItemStack stack, long count) {
    public static WarehouseItemView from(WarehouseItem item) {
        return new WarehouseItemView(item.id(), item.tag(), item.template(), item.count());
    }

    public ItemStack displayStack() {
        ItemStack stack = this.stack.copy();
        stack.setCount((int) Math.max(1L, Math.min(64L, count)));
        return stack;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(id, 64);
        buffer.writeUtf(tag, 128);
        buffer.writeItem(stack);
        buffer.writeVarLong(Math.max(1L, count));
    }

    public static WarehouseItemView decode(FriendlyByteBuf buffer) {
        return new WarehouseItemView(buffer.readUtf(64), buffer.readUtf(128),
                buffer.readItem(), buffer.readVarLong());
    }
}
