package com.mineduty.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class StoreDefinition {
    private final String id;
    private String name;
    private String type;
    private boolean enabled;
    @Nullable
    private Integer recoveryPercent;
    private final List<ShopProduct> products = new ArrayList<>();
    private final List<ShopBinding> bindings = new ArrayList<>();

    public StoreDefinition(String id, String name, String type, boolean enabled,
                           @Nullable Integer recoveryPercent) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.enabled = enabled;
        this.recoveryPercent = recoveryPercent;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String type() {
        return type;
    }

    public boolean enabled() {
        return enabled;
    }

    public Optional<Integer> recoveryPercent() {
        return Optional.ofNullable(recoveryPercent);
    }

    public List<ShopProduct> products() {
        return products;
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

    public void setType(String type) {
        this.type = type;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setRecoveryPercent(@Nullable Integer recoveryPercent) {
        this.recoveryPercent = recoveryPercent;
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

    public Optional<ShopProduct> product(String productId) {
        return products.stream().filter(product -> product.id().equals(productId)).findFirst();
    }

    public void addProduct(ShopProduct product) {
        products.add(product);
    }

    public boolean removeProduct(String productId) {
        return products.removeIf(product -> product.id().equals(productId));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putString("name", name);
        tag.putString("type", type);
        tag.putBoolean("enabled", enabled);
        if (recoveryPercent != null) {
            tag.putInt("recovery", recoveryPercent);
        }
        ListTag bindingList = new ListTag();
        for (ShopBinding binding : bindings) {
            bindingList.add(binding.save());
        }
        tag.put("bindings", bindingList);
        ListTag productList = new ListTag();
        for (ShopProduct product : products) {
            productList.add(product.save());
        }
        tag.put("products", productList);
        return tag;
    }

    public static StoreDefinition load(CompoundTag tag) {
        StoreDefinition store = new StoreDefinition(
                tag.getString("id"),
                tag.getString("name"),
                tag.getString("type"),
                !tag.contains("enabled") || tag.getBoolean("enabled"),
                tag.contains("recovery") ? Integer.valueOf(tag.getInt("recovery")) : null);
        if (tag.contains("bindings", Tag.TAG_LIST)) {
            ListTag bindingList = tag.getList("bindings", Tag.TAG_COMPOUND);
            for (int i = 0; i < bindingList.size(); i++) {
                store.bindings.add(ShopBinding.load(bindingList.getCompound(i)));
            }
        } else if (tag.contains("binding", Tag.TAG_COMPOUND)) {
            store.bindings.add(ShopBinding.load(tag.getCompound("binding")));
        }
        ListTag productList = tag.getList("products", Tag.TAG_COMPOUND);
        for (int i = 0; i < productList.size(); i++) {
            store.products.add(ShopProduct.load(productList.getCompound(i)));
        }
        return store;
    }
}
