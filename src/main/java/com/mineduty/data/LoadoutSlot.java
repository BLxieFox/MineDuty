package com.mineduty.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

public enum LoadoutSlot {
    PRIMARY("主武器", List.of("主武器", "Primary", "primary", "main")),
    SECONDARY("副武器", List.of("副武器", "Secondary", "secondary", "sidearm")),
    THROWABLE("投掷物", List.of("投掷物", "Throwable", "throwable", "grenade"));

    private final String displayName;
    private final List<String> tags;

    LoadoutSlot(String displayName, List<String> tags) {
        this.displayName = displayName;
        this.tags = tags;
    }

    public String displayName() {
        return displayName;
    }

    public Component component() {
        return Component.literal(displayName).withStyle(ChatFormatting.GOLD);
    }

    public boolean matchesTag(String tag) {
        String normalized = tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
        return tags.stream().anyMatch(candidate ->
                candidate.toLowerCase(Locale.ROOT).equals(normalized));
    }
}
