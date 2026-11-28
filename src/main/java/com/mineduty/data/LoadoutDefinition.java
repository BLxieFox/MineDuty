package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

public final class LoadoutDefinition {
    private final Map<LoadoutSlot, ItemStack> items = new EnumMap<>(LoadoutSlot.class);

    public ItemStack item(LoadoutSlot slot) {
        ItemStack stack = items.get(slot);
        return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
    }

    public void setItem(LoadoutSlot slot, ItemStack stack) {
        items.put(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
    }

    public ItemStack preview() {
        for (LoadoutSlot slot : LoadoutSlot.values()) {
            ItemStack stack = item(slot);
            if (!stack.isEmpty()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        for (LoadoutSlot slot : LoadoutSlot.values()) {
            ItemStack stack = item(slot);
            if (!stack.isEmpty()) {
                data.put(slot.name().toLowerCase(), stack.save(new CompoundTag()));
            }
        }
        return data;
    }

    public static LoadoutDefinition load(CompoundTag data) {
        LoadoutDefinition loadout = new LoadoutDefinition();
        for (LoadoutSlot slot : LoadoutSlot.values()) {
            String key = slot.name().toLowerCase();
            if (data.contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                loadout.items.put(slot, ItemStack.of(data.getCompound(key)));
            }
        }
        return loadout;
    }
}
