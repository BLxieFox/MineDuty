package com.mineduty.api;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Fired on the Forge event bus after a MineDuty coin balance changes.
 * This event is informational and cannot be used to veto a completed transaction.
 */
public final class CoinChangeEvent extends Event {
    private final MinecraftServer server;
    private final UUID playerId;
    private final String playerName;
    private final long oldBalance;
    private final long newBalance;
    private final long delta;
    private final String reason;

    public CoinChangeEvent(MinecraftServer server, UUID playerId, String playerName,
                           long oldBalance, long newBalance, long delta, String reason) {
        this.server = server;
        this.playerId = playerId;
        this.playerName = playerName;
        this.oldBalance = oldBalance;
        this.newBalance = newBalance;
        this.delta = delta;
        this.reason = reason;
    }

    public MinecraftServer getServer() {
        return server;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public long getOldBalance() {
        return oldBalance;
    }

    public long getNewBalance() {
        return newBalance;
    }

    public long getDelta() {
        return delta;
    }

    public String getReason() {
        return reason;
    }
}
