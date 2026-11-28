package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MineDutyData extends net.minecraft.world.level.saveddata.SavedData {
    public static final String DATA_NAME = "mineduty";
    private static final int MAX_TRANSACTIONS = 500;

    private int recoveryPercent = 60;
    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final Map<String, StoreDefinition> stores = new LinkedHashMap<>();
    private final Map<String, WarehouseChestDefinition> warehouseChests = new LinkedHashMap<>();
    private final Map<UUID, PlayerWarehouse> playerWarehouses = new LinkedHashMap<>();
    private final Map<UUID, PlayerLoadoutProfile> loadoutProfiles = new LinkedHashMap<>();
    private final List<TransactionRecord> transactions = new ArrayList<>();

    public static MineDutyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                MineDutyData::load, MineDutyData::new, DATA_NAME);
    }

    public int recoveryPercent() {
        return recoveryPercent;
    }

    public void setRecoveryPercent(int recoveryPercent) {
        this.recoveryPercent = clampPercent(recoveryPercent);
        setDirty();
    }

    public Account account(UUID playerId, String playerName) {
        Account account = accounts.computeIfAbsent(playerId,
                id -> new Account(id, playerName == null ? id.toString() : playerName, 0L));
        if (playerName != null && !playerName.isBlank() && !playerName.equals(account.name)) {
            account.name = playerName;
            setDirty();
        }
        return account;
    }

    public long getBalance(UUID playerId) {
        Account account = accounts.get(playerId);
        return account == null ? 0L : account.coins;
    }

    public Optional<String> findAccountName(UUID playerId) {
        Account account = accounts.get(playerId);
        return account == null ? Optional.empty() : Optional.of(account.name);
    }

    public Collection<Account> accounts() {
        return accounts.values();
    }

    public Collection<StoreDefinition> stores() {
        return stores.values();
    }

    public Optional<StoreDefinition> store(String id) {
        return Optional.ofNullable(stores.get(id));
    }

    public boolean createStore(StoreDefinition store) {
        if (stores.containsKey(store.id())) {
            return false;
        }
        stores.put(store.id(), store);
        setDirty();
        return true;
    }

    public boolean deleteStore(String id) {
        boolean removed = stores.remove(id) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public Collection<WarehouseChestDefinition> warehouseChests() {
        return warehouseChests.values();
    }

    public Optional<WarehouseChestDefinition> warehouseChest(String id) {
        return Optional.ofNullable(warehouseChests.get(id));
    }

    public boolean createWarehouseChest(WarehouseChestDefinition chest) {
        if (warehouseChests.containsKey(chest.id())) {
            return false;
        }
        warehouseChests.put(chest.id(), chest);
        setDirty();
        return true;
    }

    public boolean deleteWarehouseChest(String id) {
        boolean removed = warehouseChests.remove(id) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public PlayerWarehouse playerWarehouse(UUID playerId) {
        return playerWarehouses.computeIfAbsent(playerId, ignored -> new PlayerWarehouse());
    }

    public PlayerWarehouse playerWarehouseIfPresent(UUID playerId) {
        return playerWarehouses.get(playerId);
    }

    public Collection<PlayerWarehouse> playerWarehouses() {
        return playerWarehouses.values();
    }

    public PlayerLoadoutProfile loadoutProfile(UUID playerId) {
        return loadoutProfiles.computeIfAbsent(playerId, ignored -> new PlayerLoadoutProfile());
    }

    public PlayerLoadoutProfile loadoutProfileIfPresent(UUID playerId) {
        return loadoutProfiles.get(playerId);
    }

    public void touch() {
        setDirty();
    }

    public void log(String actor, String target, long amount, String action, String detail) {
        transactions.add(new TransactionRecord(System.currentTimeMillis(), actor, target,
                amount, action, detail));
        while (transactions.size() > MAX_TRANSACTIONS) {
            transactions.remove(0);
        }
        setDirty();
    }

    public List<TransactionRecord> recentTransactions(int limit) {
        int from = Math.max(0, transactions.size() - Math.max(0, limit));
        List<TransactionRecord> copy = new ArrayList<>(transactions.subList(from, transactions.size()));
        copy.sort(Comparator.comparingLong(TransactionRecord::timestamp).reversed());
        return copy;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("recoveryPercent", recoveryPercent);

        ListTag accountList = new ListTag();
        for (Account account : accounts.values()) {
            accountList.add(account.save());
        }
        tag.put("accounts", accountList);

        ListTag storeList = new ListTag();
        for (StoreDefinition store : stores.values()) {
            storeList.add(store.save());
        }
        tag.put("stores", storeList);

        ListTag warehouseChestList = new ListTag();
        for (WarehouseChestDefinition chest : warehouseChests.values()) {
            warehouseChestList.add(chest.save());
        }
        tag.put("warehouseChests", warehouseChestList);

        ListTag playerWarehouseList = new ListTag();
        for (Map.Entry<UUID, PlayerWarehouse> entry : playerWarehouses.entrySet()) {
            CompoundTag warehouseData = new CompoundTag();
            warehouseData.putUUID("player", entry.getKey());
            warehouseData.put("items", entry.getValue().save());
            playerWarehouseList.add(warehouseData);
        }
        tag.put("playerWarehouses", playerWarehouseList);

        ListTag loadoutProfileList = new ListTag();
        for (Map.Entry<UUID, PlayerLoadoutProfile> entry : loadoutProfiles.entrySet()) {
            CompoundTag loadoutData = entry.getValue().save();
            loadoutData.putUUID("player", entry.getKey());
            loadoutProfileList.add(loadoutData);
        }
        tag.put("loadoutProfiles", loadoutProfileList);

        ListTag transactionList = new ListTag();
        for (TransactionRecord transaction : transactions) {
            transactionList.add(transaction.save());
        }
        tag.put("transactions", transactionList);
        return tag;
    }

    public static MineDutyData load(CompoundTag tag) {
        MineDutyData data = new MineDutyData();
        data.recoveryPercent = clampPercent(tag.contains("recoveryPercent")
                ? tag.getInt("recoveryPercent") : 60);

        ListTag accountList = tag.getList("accounts", Tag.TAG_COMPOUND);
        for (int i = 0; i < accountList.size(); i++) {
            Account account = Account.load(accountList.getCompound(i));
            data.accounts.put(account.id, account);
        }

        ListTag storeList = tag.getList("stores", Tag.TAG_COMPOUND);
        for (int i = 0; i < storeList.size(); i++) {
            StoreDefinition store = StoreDefinition.load(storeList.getCompound(i));
            if (!store.id().isBlank()) {
                data.stores.put(store.id(), store);
            }
        }

        ListTag warehouseChestList = tag.getList("warehouseChests", Tag.TAG_COMPOUND);
        for (int i = 0; i < warehouseChestList.size(); i++) {
            WarehouseChestDefinition chest =
                    WarehouseChestDefinition.load(warehouseChestList.getCompound(i));
            if (!chest.id().isBlank()) {
                data.warehouseChests.put(chest.id(), chest);
            }
        }

        ListTag playerWarehouseList = tag.getList("playerWarehouses", Tag.TAG_COMPOUND);
        for (int i = 0; i < playerWarehouseList.size(); i++) {
            CompoundTag warehouseData = playerWarehouseList.getCompound(i);
            if (warehouseData.hasUUID("player")) {
                data.playerWarehouses.put(warehouseData.getUUID("player"),
                        PlayerWarehouse.load(warehouseData.getList("items", Tag.TAG_COMPOUND)));
            }
        }

        ListTag loadoutProfileList = tag.getList("loadoutProfiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < loadoutProfileList.size(); i++) {
            CompoundTag loadoutData = loadoutProfileList.getCompound(i);
            if (loadoutData.hasUUID("player")) {
                data.loadoutProfiles.put(loadoutData.getUUID("player"),
                        PlayerLoadoutProfile.load(loadoutData));
            }
        }

        ListTag transactionList = tag.getList("transactions", Tag.TAG_COMPOUND);
        for (int i = 0; i < transactionList.size(); i++) {
            data.transactions.add(TransactionRecord.load(transactionList.getCompound(i)));
        }
        return data;
    }

    private static int clampPercent(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
