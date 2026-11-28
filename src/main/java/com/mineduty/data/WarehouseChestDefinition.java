package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class WarehouseChestDefinition {
    private final String id;
    private String name;
    private boolean enabled;
    private List<String> tags;
    private final List<ShopBinding> bindings = new ArrayList<>();

    public WarehouseChestDefinition(String id, String name, Collection<String> tags,
                                    boolean enabled) {
        this.id = id;
        this.name = name;
        this.tags = tags == null || tags.isEmpty()
                ? List.of(WarehouseTags.DEFAULT_TAG) : WarehouseTags.unique(tags);
        this.enabled = enabled;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public boolean enabled() {
        return enabled;
    }

    public List<String> tags() {
        return tags;
    }

    public Optional<ShopBinding> binding() {
        return bindings.stream().findFirst();
    }

    public List<ShopBinding> bindings() {
        return bindings;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setTags(Collection<String> tags) {
        this.tags = tags == null || tags.isEmpty()
                ? List.of(WarehouseTags.DEFAULT_TAG) : WarehouseTags.unique(tags);
    }

    public void addBinding(ShopBinding binding) {
        bindings.add(binding);
    }

    public boolean removeBinding(ShopBinding binding) {
        return bindings.removeIf(existing ->
                existing.dimension().equals(binding.dimension())
                        && existing.pos().equals(binding.pos()));
    }

    public void clearBindings() {
        bindings.clear();
    }

    public boolean allows(String tag) {
        return WarehouseTags.allows(tags, tag);
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        data.putString("id", id);
        data.putString("name", name);
        data.putBoolean("enabled", enabled);
        ListTag tagList = new ListTag();
        for (String tag : tags) {
            tagList.add(StringTag.valueOf(tag));
        }
        data.put("tags", tagList);
        ListTag bindingList = new ListTag();
        for (ShopBinding binding : bindings) {
            bindingList.add(binding.save());
        }
        data.put("bindings", bindingList);
        return data;
    }

    public static WarehouseChestDefinition load(CompoundTag data) {
        ListTag tagList = data.getList("tags", Tag.TAG_STRING);
        java.util.ArrayList<String> tags = new java.util.ArrayList<>();
        for (int i = 0; i < tagList.size(); i++) {
            tags.add(tagList.getString(i));
        }
        WarehouseChestDefinition chest = new WarehouseChestDefinition(
                data.getString("id"), data.getString("name"), tags,
                !data.contains("enabled") || data.getBoolean("enabled"));
        if (data.contains("bindings", Tag.TAG_LIST)) {
            ListTag bindingList = data.getList("bindings", Tag.TAG_COMPOUND);
            for (int i = 0; i < bindingList.size(); i++) {
                chest.bindings.add(ShopBinding.load(bindingList.getCompound(i)));
            }
        } else if (data.contains("binding", Tag.TAG_COMPOUND)) {
            chest.bindings.add(ShopBinding.load(data.getCompound("binding")));
        }
        return chest;
    }
}
