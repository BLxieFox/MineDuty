package com.mineduty.events;

import com.mineduty.Config;
import com.mineduty.MineDutyMod;
import com.mineduty.data.StoreDefinition;
import com.mineduty.data.WarehouseChestDefinition;
import com.mineduty.server.ServerRuntime;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Optional;

@Mod.EventBusSubscriber(modid = MineDutyMod.MOD_ID)
public final class GameEvents {
    private GameEvents() {
    }

    @SubscribeEvent
    public static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getEntity().isShiftKeyDown()
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ServerRuntime runtime = ServerRuntime.requireActive();
        Optional<StoreDefinition> store = runtime.stores()
                .findStoreAt((net.minecraft.server.level.ServerLevel) event.getLevel(), event.getPos());
        if (store.isPresent()) {
            event.setCanceled(true);
            event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
            event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);
            runtime.stores().openFromChest(player, event.getPos());
            return;
        }
        Optional<WarehouseChestDefinition> warehouseChest = runtime.warehouses()
                .findAt((net.minecraft.server.level.ServerLevel) event.getLevel(), event.getPos());
        if (warehouseChest.isPresent()) {
            event.setCanceled(true);
            event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
            event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);
            runtime.warehouses().openFromChest(player, event.getPos());
        }
    }

    @SubscribeEvent
    public static void breakBoundChest(BlockEvent.BreakEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        ServerRuntime runtime = ServerRuntime.requireActive();
        if (runtime.stores().findStoreAt((net.minecraft.server.level.ServerLevel) event.getLevel(),
                        event.getPos()).isPresent()
                || runtime.warehouses().findAt(
                (net.minecraft.server.level.ServerLevel) event.getLevel(),
                event.getPos()).isPresent()) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("message.mineduty.bound_block")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    @SubscribeEvent
    public static void playerKilled(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) {
            return;
        }
        ServerPlayer killer = findKiller(event.getSource(), victim);
        if (killer == null) {
            return;
        }
        long reward = Config.PLAYER_KILL_REWARD.get();
        if (reward <= 0L) {
            return;
        }
        ServerRuntime runtime = ServerRuntime.get(killer.server);
        runtime.addCoins(killer.getUUID(), killer.getGameProfile().getName(), reward,
                "player.kill", killer.getGameProfile().getName());
        runtime.data().log(killer.getGameProfile().getName(), victim.getGameProfile().getName(),
                reward, "kill_reward", "PvP kill");
        killer.displayClientMessage(Component.translatable("message.mineduty.kill_reward", reward)
                .withStyle(ChatFormatting.GOLD), true);
    }

    @SubscribeEvent
    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerRuntime.requireActive().data().account(player.getUUID(),
                    player.getGameProfile().getName());
            ServerRuntime.requireActive().refreshTabList(player.getUUID());
            ServerRuntime.requireActive().loadouts().applySelectedOnJoin(player);
        }
    }

    @SubscribeEvent
    public static void playerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && ServerRuntime.activeOrNull() != null) {
            ServerRuntime.requireActive().loadouts().applySelectedOnJoin(player);
        }
    }

    @SubscribeEvent
    public static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ServerRuntime runtime = ServerRuntime.activeOrNull();
        if (runtime != null && event.getEntity() instanceof ServerPlayer player) {
            runtime.stores().playerDisconnected(player.getUUID());
            runtime.warehouses().playerDisconnected(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void chunkLoaded(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()
                || !(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        ServerRuntime runtime = ServerRuntime.activeOrNull();
        if (runtime == null) {
            return;
        }
        runtime.stores().ensureDisplaysInChunk(level, event.getChunk().getPos().x,
                event.getChunk().getPos().z);
        runtime.stores().cleanupOrphanDisplays(level, event.getChunk().getPos().x,
                event.getChunk().getPos().z);
        runtime.warehouses().ensureDisplaysInChunk(level, event.getChunk().getPos().x,
                event.getChunk().getPos().z);
        runtime.warehouses().cleanupOrphanDisplays(level, event.getChunk().getPos().x,
                event.getChunk().getPos().z);
    }

    @SubscribeEvent
    public static void tabListName(PlayerEvent.TabListNameFormat event) {
        ServerRuntime runtime = ServerRuntime.activeOrNull();
        if (runtime == null || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Component base = event.getDisplayName() == null ? player.getName() : event.getDisplayName();
        long balance = runtime.data().getBalance(player.getUUID());
        event.setDisplayName(base.copy()
                .append(Component.literal("  ◈ ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(String.format(Locale.ROOT, "%,d", balance))
                        .withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" Coin").withStyle(ChatFormatting.GRAY)));
    }

    @Nullable
    private static ServerPlayer findKiller(DamageSource source, Player victim) {
        Entity direct = source.getDirectEntity();
        Entity causing = source.getEntity();
        if (direct instanceof Projectile projectile && projectile.getOwner() instanceof ServerPlayer owner) {
            return owner == victim ? null : owner;
        }
        if (causing instanceof ServerPlayer player) {
            return player == victim ? null : player;
        }
        if (direct instanceof ServerPlayer player) {
            return player == victim ? null : player;
        }
        return null;
    }
}
