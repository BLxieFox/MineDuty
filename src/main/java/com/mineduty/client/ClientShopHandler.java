package com.mineduty.client;

import com.mineduty.network.ShopPagePacket;
import com.mineduty.network.WarehousePagePacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.net.URI;

public final class ClientShopHandler {
    private ClientShopHandler() {
    }

    public static void receivePage(ShopPagePacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof ShopScreen shopScreen
                    && shopScreen.storeId().equals(packet.storeId())) {
                shopScreen.apply(packet);
            } else {
                minecraft.setScreen(new ShopScreen(packet));
            }
        });
    }

    public static void openAdminPanel(String url) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            try {
                URI uri = URI.create(url);
                boolean safe = "http".equalsIgnoreCase(uri.getScheme())
                        && ("127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()))
                        && uri.getPath() != null
                        && uri.getPath().startsWith("/auth/");
                if (!safe) {
                    minecraft.player.displayClientMessage(
                            Component.translatable("message.mineduty.unsafe_panel_url"), false);
                    return;
                }
                Util.getPlatform().openUri(uri.toString());
            } catch (RuntimeException exception) {
                if (minecraft.player != null) {
                    minecraft.player.displayClientMessage(
                            Component.translatable("message.mineduty.panel_open_failed"), false);
                }
            }
        });
    }

    public static void closeShop(String storeId) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof ShopScreen shopScreen
                    && shopScreen.storeId().equals(storeId)) {
                minecraft.setScreen(null);
            }
        });
    }

    public static void receiveWarehousePage(WarehousePagePacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof WarehouseScreen warehouseScreen
                    && warehouseScreen.warehouseId().equals(packet.warehouseId())) {
                warehouseScreen.apply(packet);
            } else {
                minecraft.setScreen(new WarehouseScreen(packet));
            }
        });
    }

    public static void closeWarehouse(String warehouseId) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof WarehouseScreen warehouseScreen
                    && warehouseScreen.warehouseId().equals(warehouseId)) {
                minecraft.setScreen(null);
            }
        });
    }
}
