package com.mineduty;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.LongValue PLAYER_KILL_REWARD = BUILDER
            .comment("Coin reward granted to the player who kills another player.")
            .defineInRange("playerKillReward", 100L, 0L, 1_000_000_000_000L);

    public static final ForgeConfigSpec.IntValue ADMIN_PORT = BUILDER
            .comment("Loopback-only admin panel port. Use 0 to select an available port automatically.")
            .defineInRange("adminPort", 8765, 0, 65535);

    public static final ForgeConfigSpec.BooleanValue AUTO_OPEN_ADMIN_PANEL = BUILDER
            .comment("Open the local admin panel in the client's browser when /md_store is run.")
            .define("autoOpenAdminPanel", true);

    public static final ForgeConfigSpec.IntValue SESSION_MINUTES = BUILDER
            .comment("Admin web session lifetime in minutes.")
            .defineInRange("sessionMinutes", 480, 5, 1440);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
