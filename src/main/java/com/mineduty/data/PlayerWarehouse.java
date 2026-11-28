package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class PlayerWarehouse {
    private final List<WarehouseItem> items = new ArrayList<>();

    public long deposit(String tag, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0L;
        }
        String normalizedTag = WarehouseTags.normalize(tag);
        for (WarehouseItem existing : items) {
            if (existing.matches(normalizedTag, stack)) {
                existing.add(stack.getCount());
                return stack.getCount();
            }
        }
        items.add(WarehouseItem.create(normalizedTag, stack.copy()));
        return stack.getCount();
    }

    public Optional<WarehouseItem> item(String id) {
        return items.stream().filter(item -> item.id().equals(id)).findFirst();
    }

    public List<WarehouseItem> items() {
        return items;
    }

    public List<WarehouseItem> visible(Collection<String> allowedTags) {
        return items.stream()
                .filter(item -> item.count() > 0L)
                .filter(item -> WarehouseTags.allows(allowedTags, item.tag()))
                .toList();
    }

    public long totalItems() {
        long total = 0L;
        for (WarehouseItem item : items) {
            try {
                total = Math.addExact(total, item.count());
            } catch (ArithmeticException exception) {
                return Long.MAX_VALUE;
            }
        }
        return total;
    }

    public int uniqueItems() {
        return (int) items.stream().filter(item -> item.count() > 0L).count();
    }

    public void removeEmpty() {
        items.removeIf(item -> item.count() <= 0L);
    }

    public ListTag save() {
        removeEmpty();
        ListTag list = new ListTag();
        for (WarehouseItem item : items) {
            list.add(item.save());
        }
        return list;
    }

    public static PlayerWarehouse load(ListTag list) {
        PlayerWarehouse warehouse = new PlayerWarehouse();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag data = list.getCompound(i);
            if (data.contains("item", Tag.TAG_COMPOUND)) {
                WarehouseItem item = WarehouseItem.load(data);
                if (!item.template().isEmpty() && item.count() > 0L) {
                    warehouse.items.add(item);
                }
            }
        }
        return warehouse;
    }
}
