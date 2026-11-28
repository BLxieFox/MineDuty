package com.mineduty;

import com.mineduty.commands.MineDutyCommands;
import com.mineduty.network.NetworkHandler;
import com.mineduty.server.ServerRuntime;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(MineDutyMod.MOD_ID)
public final class MineDutyMod {
    public static final String MOD_ID = "mineduty";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MineDutyMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::commonSetup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkHandler::register);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        MineDutyCommands.register(event.getDispatcher());
    }

    private void onServerStarted(ServerStartedEvent event) {
        ServerRuntime.start(event.getServer());
    }

    private void onServerStopping(ServerStoppingEvent event) {
        ServerRuntime.stop();
    }
}
