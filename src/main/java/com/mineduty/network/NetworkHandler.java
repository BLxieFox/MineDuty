package com.mineduty.network;

import com.mineduty.MineDutyMod;
import com.mineduty.server.ServerRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class NetworkHandler {
    private static final String VERSION = "4";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MineDutyMod.MOD_ID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private NetworkHandler() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(ShopActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopActionPacket::encode)
                .decoder(ShopActionPacket::decode)
                .consumerMainThread(ShopActionPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShopPageRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopPageRequestPacket::encode)
                .decoder(ShopPageRequestPacket::decode)
                .consumerMainThread(ShopPageRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShopPagePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShopPagePacket::encode)
                .decoder(ShopPagePacket::decode)
                .consumerMainThread(ShopPagePacket::handle)
                .add();
        CHANNEL.messageBuilder(OpenAdminPanelPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenAdminPanelPacket::encode)
                .decoder(OpenAdminPanelPacket::decode)
                .consumerMainThread(OpenAdminPanelPacket::handle)
                .add();
        CHANNEL.messageBuilder(CloseShopPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CloseShopPacket::encode)
                .decoder(CloseShopPacket::decode)
                .consumerMainThread(CloseShopPacket::handle)
                .add();
        CHANNEL.messageBuilder(WarehousePageRequestPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(WarehousePageRequestPacket::encode)
                .decoder(WarehousePageRequestPacket::decode)
                .consumerMainThread(WarehousePageRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(WarehouseWithdrawPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(WarehouseWithdrawPacket::encode)
                .decoder(WarehouseWithdrawPacket::decode)
                .consumerMainThread(WarehouseWithdrawPacket::handle)
                .add();
        CHANNEL.messageBuilder(WarehousePagePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WarehousePagePacket::encode)
                .decoder(WarehousePagePacket::decode)
                .consumerMainThread(WarehousePagePacket::handle)
                .add();
        CHANNEL.messageBuilder(CloseWarehousePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CloseWarehousePacket::encode)
                .decoder(CloseWarehousePacket::decode)
                .consumerMainThread(CloseWarehousePacket::handle)
                .add();
        CHANNEL.messageBuilder(OpenLoadoutRequestPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenLoadoutRequestPacket::encode)
                .decoder(OpenLoadoutRequestPacket::decode)
                .consumerMainThread(OpenLoadoutRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(LoadoutEditRequestPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(LoadoutEditRequestPacket::encode)
                .decoder(LoadoutEditRequestPacket::decode)
                .consumerMainThread(LoadoutEditRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(LoadoutSetItemPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(LoadoutSetItemPacket::encode)
                .decoder(LoadoutSetItemPacket::decode)
                .consumerMainThread(LoadoutSetItemPacket::handle)
                .add();
        CHANNEL.messageBuilder(LoadoutSelectPacket.class, id++,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(LoadoutSelectPacket::encode)
                .decoder(LoadoutSelectPacket::decode)
                .consumerMainThread(LoadoutSelectPacket::handle)
                .add();
        CHANNEL.messageBuilder(LoadoutOverviewPacket.class, id++,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LoadoutOverviewPacket::encode)
                .decoder(LoadoutOverviewPacket::decode)
                .consumerMainThread(LoadoutOverviewPacket::handle)
                .add();
        CHANNEL.messageBuilder(LoadoutEditPagePacket.class, id++,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LoadoutEditPagePacket::encode)
                .decoder(LoadoutEditPagePacket::decode)
                .consumerMainThread(LoadoutEditPagePacket::handle)
                .add();
    }

    public static void sendOpenPanel(ServerPlayer player, String url) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenAdminPanelPacket(url));
    }

    public static void sendPage(ServerPlayer player, ShopPagePacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void closeShop(ServerPlayer player, String storeId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CloseShopPacket(storeId));
    }

    public static void sendWarehousePage(ServerPlayer player, WarehousePagePacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void closeWarehouse(ServerPlayer player, String warehouseId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CloseWarehousePacket(warehouseId));
    }

    public static void sendLoadoutOverview(ServerPlayer player, LoadoutOverviewPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendLoadoutEditPage(ServerPlayer player, LoadoutEditPagePacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static ServerRuntime runtime() {
        return ServerRuntime.requireActive();
    }
}
