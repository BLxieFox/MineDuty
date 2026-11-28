package com.mineduty.api;

import com.mineduty.server.ServerRuntime;
import com.mineduty.data.PlayerWarehouse;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Public integration API for other Forge mods.
 *
 * <p>The synchronous mutation methods must be called on the Minecraft server
 * thread (for example from a gameplay event). Use the async variants from
 * HTTP, worker, or UI threads.</p>
 */
public final class MineDutyAPI {
    private MineDutyAPI() {
    }

    public static long getBalance(ServerPlayer player) {
        return getBalance(player.server, player.getUUID());
    }

    public static long getBalance(MinecraftServer server, UUID playerId) {
        return ServerRuntime.get(server).data().getBalance(playerId);
    }

    /**
     * Adds coins synchronously. Negative amounts are supported for refunds.
     *
     * @return the resulting balance
     * @throws IllegalStateException when called off the server thread
     * @throws IllegalArgumentException when the deduction would make the balance negative
     */
    public static long addCoins(MinecraftServer server, UUID playerId, String playerName,
                                long amount, String reason) {
        requireServerThread(server);
        return ServerRuntime.get(server).addCoins(playerId, playerName, amount, reason, "api");
    }

    /**
     * Sets a player's balance synchronously.
     *
     * @throws IllegalStateException when called off the server thread
     */
    public static long setBalance(MinecraftServer server, UUID playerId, String playerName,
                                  long balance, String reason) {
        requireServerThread(server);
        return ServerRuntime.get(server).setCoins(playerId, playerName, balance, reason, "api");
    }

    public static CompletableFuture<Long> addCoinsAsync(MinecraftServer server, UUID playerId,
                                                        @Nullable String playerName,
                                                        long amount, String reason) {
        return callOnServer(server, () -> ServerRuntime.get(server)
                .addCoins(playerId, playerName == null ? playerId.toString() : playerName,
                        amount, reason, "api"));
    }

    public static CompletableFuture<Long> setBalanceAsync(MinecraftServer server, UUID playerId,
                                                          @Nullable String playerName,
                                                          long balance, String reason) {
        return callOnServer(server, () -> ServerRuntime.get(server)
                .setCoins(playerId, playerName == null ? playerId.toString() : playerName,
                        balance, reason, "api"));
    }

    /**
     * Force-deposits the player's complete inventory, armor and offhand into the
     * virtual warehouse under one tag.
     *
     * @return number of moved items
     * @throws IllegalStateException when called off the Minecraft server thread
     */
    public static long depositInventory(ServerPlayer player, String tag) {
        requireServerThread(player.server);
        return ServerRuntime.get(player.server).warehouses().depositAll(player, tag);
    }

    public static CompletableFuture<Long> depositInventoryAsync(MinecraftServer server,
                                                                ServerPlayer player,
                                                                String tag) {
        return callOnServer(server, () -> ServerRuntime.get(server).warehouses()
                .depositAll(player, tag));
    }

    public static long getWarehouseItemCount(MinecraftServer server, UUID playerId) {
        PlayerWarehouse warehouse = ServerRuntime.get(server).data()
                .playerWarehouseIfPresent(playerId);
        return warehouse == null ? 0L : warehouse.totalItems();
    }

    public static Optional<String> displayName(MinecraftServer server, UUID playerId) {
        return ServerRuntime.get(server).data().findAccountName(playerId);
    }

    private static void requireServerThread(MinecraftServer server) {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Coin mutation must run on the Minecraft server thread");
        }
    }

    private static CompletableFuture<Long> callOnServer(MinecraftServer server,
                                                        java.util.function.Supplier<Long> action) {
        CompletableFuture<Long> future = new CompletableFuture<>();
        server.execute(() -> {
            try {
                future.complete(action.get());
            } catch (Throwable throwable) {
                future.completeExceptionally(new CompletionException(throwable));
            }
        });
        return future;
    }
}
