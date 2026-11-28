package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

public final class WarehouseItem {
    private final String id;
    private final String tag;
    private final ItemStack template;
    private long count;

    public WarehouseItem(String id, String tag, ItemStack template, long count) {
        this.id = id;
        this.tag = WarehouseTags.normalize(tag);
        this.template = template.copyWithCount(1);
        this.count = Math.max(0L, count);
    }

    public static WarehouseItem create(String tag, ItemStack stack) {
        return new WarehouseItem(UUID.randomUUID().toString(), tag, stack, stack.getCount());
    }

    public String id() {
        return id;
    }

    public String tag() {
        return tag;
    }

    public ItemStack template() {
        return template.copyWithCount(1);
    }

    public long count() {
        return count;
    }

    public void add(long amount) {
        if (amount > 0L) {
            count = saturatedAdd(count, amount);
        }
    }

    public long remove(long amount) {
        long removed = Math.min(count, Math.max(0L, amount));
        count -= removed;
        return removed;
    }

    public boolean matches(String targetTag, ItemStack stack) {
        return tag.equalsIgnoreCase(WarehouseTags.normalize(targetTag))
                && ItemStack.isSameItemSameTags(template, stack);
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        data.putString("id", id);
        data.putString("tag", tag);
        data.put("item", template.save(new CompoundTag()));
        data.putLong("count", count);
        return data;
    }

    public static WarehouseItem load(CompoundTag data) {
        ItemStack stack = ItemStack.of(data.getCompound("item"));
        String id = data.contains("id", Tag.TAG_STRING)
                ? data.getString("id") : UUID.randomUUID().toString();
        return new WarehouseItem(id, data.getString("tag"), stack,
                Math.max(1L, data.getLong("count")));
    }

    private static long saturatedAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }
}
