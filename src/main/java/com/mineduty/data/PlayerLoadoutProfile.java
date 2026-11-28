package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

public final class PlayerLoadoutProfile {
    public static final int MAX_LOADOUTS = 5;

    private final List<LoadoutDefinition> loadouts = new ArrayList<>();
    private int selectedIndex;

    public PlayerLoadoutProfile() {
        ensureSize();
    }

    public LoadoutDefinition loadout(int index) {
        ensureSize();
        return loadouts.get(Math.max(0, Math.min(MAX_LOADOUTS - 1, index)));
    }

    public List<LoadoutDefinition> loadouts() {
        ensureSize();
        return loadouts;
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    public void select(int index) {
        selectedIndex = Math.max(0, Math.min(MAX_LOADOUTS - 1, index));
    }

    public void ensureSize() {
        while (loadouts.size() < MAX_LOADOUTS) {
            loadouts.add(new LoadoutDefinition());
        }
        while (loadouts.size() > MAX_LOADOUTS) {
            loadouts.remove(loadouts.size() - 1);
        }
        selectedIndex = Math.max(0, Math.min(MAX_LOADOUTS - 1, selectedIndex));
    }

    public CompoundTag save() {
        ensureSize();
        CompoundTag data = new CompoundTag();
        data.putInt("selected", selectedIndex);
        ListTag list = new ListTag();
        for (LoadoutDefinition loadout : loadouts) {
            list.add(loadout.save());
        }
        data.put("loadouts", list);
        return data;
    }

    public static PlayerLoadoutProfile load(CompoundTag data) {
        PlayerLoadoutProfile profile = new PlayerLoadoutProfile();
        profile.selectedIndex = Math.max(0, Math.min(MAX_LOADOUTS - 1,
                data.getInt("selected")));
        ListTag list = data.getList("loadouts", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(MAX_LOADOUTS, list.size()); i++) {
            profile.loadouts.set(i, LoadoutDefinition.load(list.getCompound(i)));
        }
        return profile;
    }
}
