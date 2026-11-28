package com.mineduty.server;

import com.mineduty.data.ShopBinding;
import com.mineduty.data.ShopProduct;
import com.mineduty.data.StoreDefinition;
import com.mineduty.network.NetworkHandler;
import com.mineduty.network.ShopActionPacket;
import com.mineduty.network.ShopPagePacket;
import com.mineduty.network.ShopProductView;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class StoreService {
    public static final String DISPLAY_TAG = "mineduty_store_display";
    private static final double MAX_OPEN_DISTANCE_SQ = 12.0D * 12.0D;

    private final ServerRuntime runtime;
    private final Map<UUID, String> openStores = new HashMap<>();

    public StoreService(ServerRuntime runtime) {
        this.runtime = runtime;
    }

    public void openFromChest(ServerPlayer player, BlockPos pos) {
        Optional<StoreDefinition> store = findStoreAt(player.serverLevel(), pos);
        if (store.isEmpty()) {
            return;
        }
        if (!store.get().enabled()) {
            player.displayClientMessage(Component.translatable("message.mineduty.store_disabled")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        openStores.put(player.getUUID(), store.get().id());
        sendPage(player, store.get(), 0);
    }

    public void handlePageRequest(ServerPlayer player, String storeId, int page) {
        if (!storeId.equals(openStores.get(player.getUUID()))) {
            return;
        }
        Optional<StoreDefinition> store = runtime.data().store(storeId);
        if (store.isEmpty() || !isNearShop(player, store.get())) {
            openStores.remove(player.getUUID());
            return;
        }
        sendPage(player, store.get(), page);
    }

    public void handleAction(ServerPlayer player, ShopActionPacket action) {
        runtime.requireServerThread();
        String openStoreId = openStores.get(player.getUUID());
        if (!action.storeId().equals(openStoreId)) {
            return;
        }
        Optional<StoreDefinition> optionalStore = runtime.data().store(action.storeId());
        if (optionalStore.isEmpty() || !optionalStore.get().enabled()
                || !isNearShop(player, optionalStore.get())) {
            openStores.remove(player.getUUID());
            return;
        }

        StoreDefinition store = optionalStore.get();
        Optional<ShopProduct> optionalProduct = store.product(action.productId());
        if (optionalProduct.isEmpty()) {
            return;
        }
        ShopProduct product = optionalProduct.get();
        int quantity = Math.max(1, Math.min(64, action.quantity()));
        if (action.sell()) {
            sell(player, store, product, quantity);
        } else {
            buy(player, store, product, quantity);
        }
        sendPage(player, store, 0);
    }

    public void sendPage(ServerPlayer player, StoreDefinition store, int requestedPage) {
        int recovery = store.recoveryPercent().orElse(runtime.data().recoveryPercent());
        List<ShopProduct> visible = store.products().stream()
                .filter(ShopProduct::enabled)
                .toList();
        int pageCount = Math.max(1, (visible.size() + ShopProduct.PAGE_SIZE - 1) / ShopProduct.PAGE_SIZE);
        int page = Math.max(0, Math.min(pageCount - 1, requestedPage));
        int from = page * ShopProduct.PAGE_SIZE;
        int to = Math.min(visible.size(), from + ShopProduct.PAGE_SIZE);
        List<ShopProductView> views = new ArrayList<>();
        for (int i = from; i < to; i++) {
            ShopProduct product = visible.get(i);
            views.add(ShopProductView.from(product, recovery,
                    countOwned(player, product)));
        }
        NetworkHandler.sendPage(player, new ShopPagePacket(store.id(), store.name(),
                store.type(), page, pageCount, visible.size(),
                runtime.data().getBalance(player.getUUID()), recovery, views));
    }

    public void refreshStore(String storeId) {
        runtime.requireServerThread();
        runtime.data().store(storeId).ifPresent(this::updateDisplay);
        for (Map.Entry<UUID, String> entry : new ArrayList<>(openStores.entrySet())) {
            if (!entry.getValue().equals(storeId)) {
                continue;
            }
            ServerPlayer player = runtime.server().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                openStores.remove(entry.getKey());
                continue;
            }
            sendPage(player, runtime.data().store(storeId).orElseThrow(), 0);
        }
    }

    public void refreshBalances() {
        runtime.requireServerThread();
        for (Map.Entry<UUID, String> entry : new ArrayList<>(openStores.entrySet())) {
            ServerPlayer player = runtime.server().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                runtime.data().store(entry.getValue()).ifPresent(store -> sendPage(player, store, 0));
            }
        }
    }

    public void storeDeleted(String storeId) {
        runtime.requireServerThread();
        for (Map.Entry<UUID, String> entry : new ArrayList<>(openStores.entrySet())) {
            if (!entry.getValue().equals(storeId)) {
                continue;
            }
            ServerPlayer player = runtime.server().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.mineduty.store_deleted")
                        .withStyle(ChatFormatting.RED), false);
                NetworkHandler.closeShop(player, storeId);
            }
            openStores.remove(entry.getKey());
        }
    }

    public void playerDisconnected(UUID playerId) {
        openStores.remove(playerId);
    }

    public Optional<StoreDefinition> findStoreAt(ServerLevel level, BlockPos pos) {
        String dimension = level.dimension().location().toString();
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopBinding binding : store.bindings()) {
                if (binding.dimension().toString().equals(dimension)
                        && binding.pos().equals(pos)) {
                    return Optional.of(store);
                }
            }
        }
        return Optional.empty();
    }

    public Optional<StoreDefinition> findStoreByBinding(ResourceLocation dimension, BlockPos pos) {
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopBinding binding : store.bindings()) {
                if (binding.dimension().equals(dimension) && binding.pos().equals(pos)) {
                    return Optional.of(store);
                }
            }
        }
        return Optional.empty();
    }

    public void bind(StoreDefinition store, ServerLevel level, BlockPos pos) {
        runtime.requireServerThread();
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof Container)) {
            throw new IllegalArgumentException("The target must be a chest or another container block");
        }
        Optional<StoreDefinition> conflict = findStoreAt(level, pos);
        if (conflict.isPresent()) {
            throw new IllegalArgumentException(conflict.get().id().equals(store.id())
                    ? "该箱子已经绑定到此商店" : "该容器已经绑定到 " + conflict.get().name());
        }
        if (runtime.warehouses().findAt(level, pos).isPresent()) {
            throw new IllegalArgumentException("该容器已绑定为仓库");
        }
        ShopBinding binding = new ShopBinding(level.dimension().location(), pos);
        store.addBinding(binding);
        runtime.data().touch();
        ensureDisplay(store, binding);
    }

    public boolean unbind(StoreDefinition store, ShopBinding binding) {
        runtime.requireServerThread();
        removeDisplay(binding);
        boolean removed = store.removeBinding(binding);
        runtime.data().touch();
        return removed;
    }

    public void unbindAll(StoreDefinition store) {
        runtime.requireServerThread();
        for (ShopBinding binding : new ArrayList<>(store.bindings())) {
            removeDisplay(binding);
        }
        store.clearBindings();
        runtime.data().touch();
    }

    public void ensureAllDisplays() {
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopBinding binding : new ArrayList<>(store.bindings())) {
                removeDisplay(binding);
                binding.clearDisplayEntity();
                ensureDisplay(store, binding);
            }
        }
    }

    public void ensureDisplaysInChunk(ServerLevel level, int chunkX, int chunkZ) {
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopBinding binding : store.bindings()) {
                if (binding.dimension().equals(level.dimension().location())
                        && (binding.pos().getX() >> 4) == chunkX
                        && (binding.pos().getZ() >> 4) == chunkZ) {
                    ensureDisplay(store, binding);
                }
            }
        }
    }

    public void cleanupOrphanDisplays(ServerLevel level, int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        AABB bounds = new AABB(minX, level.getMinBuildHeight() - 16, minZ,
                minX + 16, level.getMaxBuildHeight() + 32, minZ + 16);
        for (TextDisplay display : level.getEntitiesOfClass(TextDisplay.class, bounds,
                stand -> stand.getTags().contains(DISPLAY_TAG))) {
            String storeId = display.getTags().stream()
                    .filter(tag -> tag.startsWith("mineduty_store:"))
                    .map(tag -> tag.substring("mineduty_store:".length()))
                    .findFirst().orElse("");
            Optional<StoreDefinition> store = runtime.data().store(storeId);
            boolean valid = store.isPresent()
                    && store.get().bindings().stream()
                    .flatMap(binding -> binding.displayEntity().stream())
                    .anyMatch(display.getUUID()::equals);
            if (!valid) {
                display.discard();
            }
        }
        for (ArmorStand display : level.getEntitiesOfClass(ArmorStand.class, bounds,
                stand -> stand.getTags().contains(DISPLAY_TAG))) {
            display.discard();
        }
    }

    public void cleanupAllOrphans(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof TextDisplay) && !(entity instanceof ArmorStand)) {
                continue;
            }
            if (!entity.getTags().contains(DISPLAY_TAG)) {
                continue;
            }
            String storeId = entity.getTags().stream()
                    .filter(tag -> tag.startsWith("mineduty_store:"))
                    .map(tag -> tag.substring("mineduty_store:".length()))
                    .findFirst().orElse("");
            boolean valid = runtime.data().store(storeId)
                    .map(store -> store.bindings().stream()
                            .flatMap(binding -> binding.displayEntity().stream())
                            .anyMatch(entity.getUUID()::equals))
                    .orElse(false);
            if (!valid) {
                entity.discard();
            }
        }
    }

    public void ensureDisplay(StoreDefinition store, ShopBinding binding) {
        MinecraftServer server = runtime.server();
        ResourceLocation dimensionId = binding.dimension();
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null || !level.hasChunkAt(binding.pos())) {
            return;
        }

        TextDisplay display = null;
        Optional<UUID> displayId = binding.displayEntity();
        if (displayId.isPresent()) {
            Entity existing = level.getEntity(displayId.get());
            if (existing instanceof TextDisplay textDisplay && !existing.isRemoved()
                    && existing.getTags().contains("mineduty_store:" + store.id())) {
                display = textDisplay;
            } else if (existing != null && existing.getTags().contains(DISPLAY_TAG)) {
                existing.discard();
            }
        }
        if (display == null) {
            display = EntityType.TEXT_DISPLAY.create(level);
            if (display == null) {
                return;
            }
            CompoundTag displayTag = new CompoundTag();
            displayTag.putString("text", Component.Serializer.toJson(
                    Component.literal(store.name()).withStyle(ChatFormatting.GOLD,
                            ChatFormatting.BOLD)));
            displayTag.putInt("line_width", 180);
            displayTag.putInt("background", 0x50000000);
            displayTag.putBoolean("see_through", false);
            displayTag.putBoolean("shadow", true);
            displayTag.putString("billboard", "center");
            displayTag.putString("alignment", "center");
            display.load(displayTag);
            display.moveTo(binding.pos().getX() + 0.5D, binding.pos().getY() + 1.12D,
                    binding.pos().getZ() + 0.5D);
            display.setNoGravity(true);
            display.setInvulnerable(true);
            display.addTag(DISPLAY_TAG);
            display.addTag("mineduty_store:" + store.id());
            level.addFreshEntity(display);
            binding.setDisplayEntity(display.getUUID());
            runtime.data().touch();
        }
        display.moveTo(binding.pos().getX() + 0.5D, binding.pos().getY() + 1.12D,
                binding.pos().getZ() + 0.5D);
    }

    public void updateDisplay(StoreDefinition store) {
        for (ShopBinding binding : new ArrayList<>(store.bindings())) {
            removeDisplay(binding);
            binding.clearDisplayEntity();
            ensureDisplay(store, binding);
        }
    }

    public void removeDisplay(ShopBinding binding) {
        if (binding.displayEntity().isEmpty()) {
            return;
        }
        ServerLevel level = runtime.server().getLevel(ResourceKey.create(Registries.DIMENSION,
                binding.dimension()));
        if (level != null) {
            Entity entity = level.getEntity(binding.displayEntity().get());
            if (entity != null && entity.getTags().contains(DISPLAY_TAG)) {
                entity.discard();
            }
        }
    }

    private void buy(ServerPlayer player, StoreDefinition store, ShopProduct product, int quantity) {
        if (!product.available()) {
            message(player, "message.mineduty.out_of_stock", ChatFormatting.RED);
            return;
        }
        long unitPrice = product.price();
        long total;
        try {
            total = Math.multiplyExact(unitPrice, (long) quantity);
        } catch (ArithmeticException ignored) {
            message(player, "message.mineduty.price_too_large", ChatFormatting.RED);
            return;
        }
        long balance = runtime.data().getBalance(player.getUUID());
        if (balance < total) {
            player.displayClientMessage(Component.translatable("message.mineduty.insufficient",
                    total, balance).withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!product.unlimited() && product.stock() < quantity) {
            message(player, "message.mineduty.out_of_stock", ChatFormatting.RED);
            return;
        }

        runtime.addCoins(player.getUUID(), player.getGameProfile().getName(), -total,
                "shop.buy:" + store.id(), player.getGameProfile().getName());
        product.decrement(quantity);
        ItemStack stored = product.stack().copyWithCount(quantity);
        runtime.data().playerWarehouse(player.getUUID()).deposit(product.tag(), stored);
        runtime.data().touch();
        runtime.warehouses().refreshPlayer(player);
        runtime.data().log(player.getGameProfile().getName(), product.stack().getHoverName().getString(),
                -total, "buy", store.name() + " tag=" + product.tag() + " x" + quantity);
        playSuccessSound(player, true);
        player.displayClientMessage(Component.translatable("message.mineduty.bought_warehouse",
                product.stack().getHoverName(), quantity, total, product.tag())
                .withStyle(ChatFormatting.GREEN), true);
    }

    private void sell(ServerPlayer player, StoreDefinition store, ShopProduct product, int quantity) {
        long owned = countOwned(player, product);
        if (owned < quantity) {
            player.displayClientMessage(Component.translatable("message.mineduty.not_enough_items",
                    product.stack().getHoverName(), owned).withStyle(ChatFormatting.RED), true);
            return;
        }
        int recovery = store.recoveryPercent().orElse(runtime.data().recoveryPercent());
        long unit = product.sellPrice(recovery);
        long total;
        try {
            total = Math.multiplyExact(unit, (long) quantity);
        } catch (ArithmeticException ignored) {
            message(player, "message.mineduty.price_too_large", ChatFormatting.RED);
            return;
        }
        int fromInventory = removeMatching(player, product, quantity);
        if (fromInventory < quantity) {
            removeWarehouseMatching(player, product, quantity - fromInventory);
        }
        if (total > 0L) {
            runtime.addCoins(player.getUUID(), player.getGameProfile().getName(), total,
                    "shop.sell:" + store.id(), player.getGameProfile().getName());
        }
        product.increment(quantity);
        runtime.data().log(player.getGameProfile().getName(), product.stack().getHoverName().getString(),
                total, "sell", store.name() + " x" + quantity);
        runtime.warehouses().refreshPlayer(player);
        playSuccessSound(player, false);
        player.displayClientMessage(Component.translatable("message.mineduty.sold",
                product.stack().getHoverName(), quantity, total).withStyle(ChatFormatting.GREEN), true);
    }

    private boolean isNearShop(ServerPlayer player, StoreDefinition store) {
        for (ShopBinding binding : store.bindings()) {
            if (player.level().dimension().location().equals(binding.dimension())
                    && player.distanceToSqr(binding.pos().getX() + 0.5D,
                    binding.pos().getY() + 1.0D,
                    binding.pos().getZ() + 0.5D) <= MAX_OPEN_DISTANCE_SQ) {
                return true;
            }
        }
        return false;
    }

    private void deliver(ServerPlayer player, ItemStack template, int quantity) {
        int remaining = quantity;
        int max = Math.max(1, template.getMaxStackSize());
        while (remaining > 0) {
            int count = Math.min(max, remaining);
            ItemStack stack = template.copyWithCount(count);
            if (!player.getInventory().add(stack)) {
                ItemEntity drop = player.drop(stack, false);
                if (drop != null) {
                    drop.setNoPickUpDelay();
                }
            }
            remaining -= count;
        }
    }

    private long countOwned(ServerPlayer player, ShopProduct product) {
        long count = countInventoryMatching(player, product);
        for (var warehouseItem : runtime.data().playerWarehouse(player.getUUID()).items()) {
            if (warehouseItem.count() > 0L
                    && ItemStack.isSameItemSameTags(product.stack(), warehouseItem.template())) {
                try {
                    count = Math.addExact(count, warehouseItem.count());
                } catch (ArithmeticException ignored) {
                    return Long.MAX_VALUE;
                }
            }
        }
        return count;
    }

    private int countInventoryMatching(ServerPlayer player, ShopProduct product) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && product.matches(stack)) {
                count = (int) Math.min(Integer.MAX_VALUE, (long) count + stack.getCount());
            }
        }
        return count;
    }

    private int removeMatching(ServerPlayer player, ShopProduct product, int quantity) {
        int remaining = quantity;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && remaining > 0; slot++) {
            remaining = removeFromSlot(player, product, slot, remaining);
        }
        return quantity - remaining;
    }

    private void removeWarehouseMatching(ServerPlayer player, ShopProduct product, int quantity) {
        int remaining = quantity;
        var warehouse = runtime.data().playerWarehouse(player.getUUID());
        for (var warehouseItem : new ArrayList<>(warehouse.items())) {
            if (remaining <= 0) {
                break;
            }
            if (warehouseItem.count() <= 0L
                    || !ItemStack.isSameItemSameTags(product.stack(), warehouseItem.template())) {
                continue;
            }
            remaining -= (int) warehouseItem.remove(remaining);
        }
        warehouse.removeEmpty();
        runtime.data().touch();
    }

    private int removeFromSlot(ServerPlayer player, ShopProduct product, int slot, int remaining) {
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack.isEmpty() || !product.matches(stack)) {
            return remaining;
        }
        int removed = Math.min(remaining, stack.getCount());
        ItemStack updated = stack.copy();
        updated.shrink(removed);
        player.getInventory().setItem(slot, updated.isEmpty() ? ItemStack.EMPTY : updated);
        return remaining - removed;
    }

    private void message(ServerPlayer player, String key, ChatFormatting color) {
        player.displayClientMessage(Component.translatable(key).withStyle(color), true);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS,
                0.55F, 0.7F);
    }

    private void playSuccessSound(ServerPlayer player, boolean purchase) {
        player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                purchase ? 0.7F : 0.55F, purchase ? 1.15F : 0.85F);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
                purchase ? 0.65F : 0.5F, purchase ? 1.45F : 1.0F);
    }
}
