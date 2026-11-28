package com.mineduty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class ClientResourceAccess {
    private ClientResourceAccess() {
    }

    public static ResourceManager resourceManager() {
        return Minecraft.getInstance().getResourceManager();
    }
}
