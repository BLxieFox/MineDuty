package com.mineduty.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.UUID;

public final class ShopBinding {
    private ResourceLocation dimension;
    private BlockPos pos;
    private UUID displayEntity;

    public ShopBinding(ResourceLocation dimension, BlockPos pos) {
        this.dimension = dimension;
        this.pos = pos.immutable();
    }

    public ResourceLocation dimension() {
        return dimension;
    }

    public BlockPos pos() {
        return pos;
    }

    public Optional<UUID> displayEntity() {
        return Optional.ofNullable(displayEntity);
    }

    public void setDisplayEntity(UUID displayEntity) {
        this.displayEntity = displayEntity;
    }

    public void clearDisplayEntity() {
        this.displayEntity = null;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension.toString());
        tag.putLong("pos", pos.asLong());
        if (displayEntity != null) {
            tag.putUUID("display", displayEntity);
        }
        return tag;
    }

    public static ShopBinding load(CompoundTag tag) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        if (dimension == null) {
            dimension = ResourceLocation.withDefaultNamespace("overworld");
        }
        ShopBinding binding = new ShopBinding(dimension, BlockPos.of(tag.getLong("pos")));
        if (tag.hasUUID("display")) {
            binding.displayEntity = tag.getUUID("display");
        }
        return binding;
    }
}
