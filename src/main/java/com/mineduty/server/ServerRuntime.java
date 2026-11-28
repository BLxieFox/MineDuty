package com.mineduty.server;

import com.mineduty.MineDutyMod;
import com.mineduty.api.CoinChangeEvent;
import com.mineduty.data.Account;
import com.mineduty.data.MineDutyData;
import com.mineduty.data.StoreDefinition;
import com.mineduty.web.AdminWebServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.UUID;

public final class ServerRuntime {
    @Nullable
    private static ServerRuntime active;

    private final MinecraftServer server;
    private final MineDutyData data;
    private final StoreService stores;
    private final WarehouseService warehouses;
    private final LoadoutService loadouts;
    private final AdminWebServer web;

    private ServerRuntime(MinecraftServer server) {
        this.server = server;
        this.data = MineDutyData.get(server);
        this.stores = new StoreService(this);
        this.warehouses = new WarehouseService(this);
        this.loadouts = new LoadoutService(this);
        seedDefaultStore();
        this.web = new AdminWebServer(this);
    }

    public static void start(MinecraftServer server) {
        stop();
        active = new ServerRuntime(server);
        active.web.start();
        active.stores.ensureAllDisplays();
        active.warehouses.ensureAllDisplays();
        for (var level : server.getAllLevels()) {
            active.stores.cleanupAllOrphans(level);
            active.warehouses.cleanupAllOrphans(level);
        }
        MineDutyMod.LOGGER.info("MineDuty economy ready. Admin panel is loopback-only at {}",
                active.web.baseUrl());
    }

    public static void stop() {
        if (active != null) {
            active.web.stop();
            active = null;
        }
    }

    public static ServerRuntime get(MinecraftServer server) {
        ServerRuntime runtime = active;
        if (runtime == null || runtime.server != server) {
            throw new IllegalStateException("MineDuty runtime is not active for this server");
        }
        return runtime;
    }

    public static ServerRuntime requireActive() {
        if (active == null) {
            throw new IllegalStateException("MineDuty runtime is not active");
        }
        return active;
    }

    @Nullable
    public static ServerRuntime activeOrNull() {
        return active;
    }

    public MinecraftServer server() {
        return server;
    }

    public MineDutyData data() {
        return data;
    }

    public StoreService stores() {
        return stores;
    }

    public WarehouseService warehouses() {
        return warehouses;
    }

    public LoadoutService loadouts() {
        return loadouts;
    }

    public AdminWebServer web() {
        return web;
    }

    public long addCoins(UUID playerId, String playerName, long amount,
                         String reason, String actor) {
        requireServerThread();
        if (amount == 0L) {
            return data.getBalance(playerId);
        }
        Account account = data.account(playerId, playerName);
        long oldBalance = account.coins;
        long newBalance;
        try {
            newBalance = Math.addExact(oldBalance, amount);
        } catch (ArithmeticException ignored) {
            throw new IllegalArgumentException("Coin balance overflow");
        }
        if (newBalance < 0L) {
            throw new IllegalArgumentException("Insufficient coin balance");
        }
        account.coins = newBalance;
        data.touch();
        refreshTabList(playerId);
        MinecraftForge.EVENT_BUS.post(new CoinChangeEvent(server, playerId, account.name,
                oldBalance, newBalance, amount, reason));
        MineDutyMod.LOGGER.debug("[{}] balance {} {} -> {} ({})", actor, account.name,
                oldBalance, newBalance, reason);
        return newBalance;
    }

    public long setCoins(UUID playerId, String playerName, long balance,
                         String reason, String actor) {
        requireServerThread();
        if (balance < 0L) {
            throw new IllegalArgumentException("Coin balance cannot be negative");
        }
        Account account = data.account(playerId, playerName);
        long oldBalance = account.coins;
        account.coins = balance;
        data.touch();
        refreshTabList(playerId);
        if (oldBalance != balance) {
            MinecraftForge.EVENT_BUS.post(new CoinChangeEvent(server, playerId, account.name,
                    oldBalance, balance, balance - oldBalance, reason));
        }
        MineDutyMod.LOGGER.debug("[{}] set {} balance {} -> {} ({})", actor,
                account.name, oldBalance, balance, reason);
        return balance;
    }

    public void requireServerThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("MineDuty data mutation attempted off the server thread");
        }
    }

    public void refreshTabList(UUID playerId) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player != null) {
            player.refreshTabListName();
        }
    }

    private void seedDefaultStore() {
        if (data.stores().isEmpty()) {
            data.createStore(new StoreDefinition("general", "主城商店", "通用", true, null));
        }
    }
}
