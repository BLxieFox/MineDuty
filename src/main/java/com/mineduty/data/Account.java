package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public final class Account {
    public final UUID id;
    public String name;
    public long coins;

    public Account(UUID id, String name, long coins) {
        this.id = id;
        this.name = name;
        this.coins = Math.max(0L, coins);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("name", name);
        tag.putLong("coins", coins);
        return tag;
    }

    public static Account load(CompoundTag tag) {
        return new Account(tag.getUUID("id"), tag.getString("name"), tag.getLong("coins"));
    }
}
