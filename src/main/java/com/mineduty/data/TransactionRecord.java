package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;

public record TransactionRecord(long timestamp, String actor, String target,
                                long amount, String action, String detail) {
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("time", timestamp);
        tag.putString("actor", actor);
        tag.putString("target", target);
        tag.putLong("amount", amount);
        tag.putString("action", action);
        tag.putString("detail", detail);
        return tag;
    }

    public static TransactionRecord load(CompoundTag tag) {
        return new TransactionRecord(tag.getLong("time"), tag.getString("actor"),
                tag.getString("target"), tag.getLong("amount"), tag.getString("action"),
                tag.getString("detail"));
    }
}
