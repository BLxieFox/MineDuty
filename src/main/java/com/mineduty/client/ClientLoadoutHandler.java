package com.mineduty.client;

import com.mineduty.network.LoadoutEditPagePacket;
import com.mineduty.network.LoadoutOverviewPacket;
import net.minecraft.client.Minecraft;

public final class ClientLoadoutHandler {
    private ClientLoadoutHandler() {
    }

    public static void receiveOverview(LoadoutOverviewPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof LoadoutOverviewScreen screen) {
                screen.apply(packet);
            } else {
                minecraft.setScreen(new LoadoutOverviewScreen(packet));
            }
        });
    }

    public static void receiveEditPage(LoadoutEditPagePacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof LoadoutEditScreen screen
                    && screen.loadoutIndex() == packet.loadoutIndex()
                    && screen.slot() == packet.slot()) {
                screen.apply(packet);
            } else {
                minecraft.setScreen(new LoadoutEditScreen(packet));
            }
        });
    }
}
