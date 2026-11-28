package com.mineduty.web;

import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

public record AdminSnapshot(int recoveryPercent, long killReward, int accounts,
                            long totalCoins, int stores, int boundChests,
                            List<AccountRow> accountRows, List<StoreRow> storeRows,
                            List<ChestRow> chestRows, List<WarehouseRow> warehouseRows,
                            List<String> knownTags, List<TransactionRow> transactions) {
    public record AccountRow(UUID id, String name, long coins, boolean online,
                             int warehouseKinds, long warehouseItems) {
    }

    public record StoreRow(String id, String name, String type, boolean enabled,
                           Integer recovery, int products, boolean bound) {
    }

    public record ChestRow(String storeId, String storeName, String storeType,
                           String dimension, int x, int y, int z) {
    }

    public record ProductRow(String id, String itemId, String name, ItemStack stack,
                             long price, long stock, boolean unlimited, boolean enabled,
                             long sellPrice, String tag) {
    }

    public record StoreDetail(String id, String name, String type, boolean enabled,
                              Integer recovery, List<ProductRow> products) {
    }

    public record TransactionRow(long timestamp, String actor, String target, long amount,
                                 String action, String detail) {
    }

    public record CatalogItem(String id, String name, ItemStack stack) {
    }

    public record WarehouseRow(String id, String name, boolean enabled, List<String> tags,
                               List<BindingRow> bindings) {
    }

    public record BindingRow(String dimension, int x, int y, int z) {
    }
}
