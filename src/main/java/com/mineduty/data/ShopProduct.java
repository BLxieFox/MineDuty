package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

public final class ShopProduct {
    public static final int PAGE_SIZE = 48;
    public static final long UNLIMITED_STOCK = -1L;

    private String id;
    private ItemStack stack;
    private long price;
    private long stock;
    private boolean enabled;
    private String tag;

    public ShopProduct(String id, ItemStack stack, long price, long stock, boolean enabled) {
        this(id, stack, price, stock, enabled, WarehouseTags.DEFAULT_TAG);
    }

    public ShopProduct(String id, ItemStack stack, long price, long stock, boolean enabled,
                       String tag) {
        this.id = id;
        this.stack = stack.copyWithCount(1);
        this.price = Math.max(0L, price);
        this.stock = stock < 0L ? UNLIMITED_STOCK : stock;
        this.enabled = enabled;
        this.tag = WarehouseTags.normalize(tag);
    }

    public static ShopProduct create(ItemStack stack, long price, long stock) {
        return create(stack, price, stock, WarehouseTags.DEFAULT_TAG);
    }

    public static ShopProduct create(ItemStack stack, long price, long stock, String tag) {
        return new ShopProduct(UUID.randomUUID().toString(), stack, price, stock, true, tag);
    }

    public String id() {
        return id;
    }

    public ItemStack stack() {
        return stack.copyWithCount(1);
    }

    public long price() {
        return price;
    }

    public long stock() {
        return stock;
    }

    public boolean unlimited() {
        return stock == UNLIMITED_STOCK;
    }

    public boolean enabled() {
        return enabled;
    }

    public String tag() {
        return tag;
    }

    public void setPrice(long price) {
        this.price = Math.max(0L, price);
    }

    public void setStock(long stock) {
        this.stock = stock < 0L ? UNLIMITED_STOCK : stock;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setTag(String tag) {
        this.tag = WarehouseTags.normalize(tag);
    }

    public long sellPrice(int recoveryPercent) {
        if (recoveryPercent <= 0 || price <= 0L) {
            return 0L;
        }
        double exact = (double) price * recoveryPercent / 100.0D;
        return exact >= Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0L, (long) Math.floor(exact));
    }

    public boolean available() {
        return enabled && (unlimited() || stock > 0L);
    }

    public void decrement(long amount) {
        if (!unlimited()) {
            stock = Math.max(0L, stock - amount);
        }
    }

    public void increment(long amount) {
        if (!unlimited()) {
            stock = Math.max(0L, stock + amount);
        }
    }

    public boolean matches(ItemStack other) {
        return ItemStack.isSameItemSameTags(stack, other);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.put("item", stack.save(new CompoundTag()));
        tag.putLong("price", price);
        tag.putLong("stock", stock);
        tag.putBoolean("enabled", enabled);
        tag.putString("tag", this.tag);
        return tag;
    }

    public static ShopProduct load(CompoundTag tag) {
        String id = tag.contains("id", Tag.TAG_STRING)
                ? tag.getString("id") : UUID.randomUUID().toString();
        ItemStack stack = ItemStack.of(tag.getCompound("item"));
        return new ShopProduct(id, stack, tag.getLong("price"),
                tag.contains("stock") ? tag.getLong("stock") : UNLIMITED_STOCK,
                !tag.contains("enabled") || tag.getBoolean("enabled"),
                tag.contains("tag", Tag.TAG_STRING)
                        ? tag.getString("tag") : WarehouseTags.DEFAULT_TAG);
    }
}
