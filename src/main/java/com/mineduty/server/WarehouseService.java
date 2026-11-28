package com.mineduty.server;

import com.mineduty.data.PlayerWarehouse;
import com.mineduty.data.ShopBinding;
import com.mineduty.data.WarehouseChestDefinition;
import com.mineduty.data.WarehouseItem;
import com.mineduty.data.WarehouseTags;
import com.mineduty.network.NetworkHandler;
import com.mineduty.network.WarehouseItemView;
import com.mineduty.network.WarehousePagePacket;
import com.mineduty.network.WarehouseWithdrawPacket;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class WarehouseService {
    public static final String DISPLAY_TAG = "mineduty_warehouse_display";
    private static final double MAX_OPEN_DISTANCE_SQ = 12.0D * 12.0D;
    private static final int PAGE_SIZE = 48;

    private final ServerRuntime runtime;
    private final Map<UUID, OpenWarehouse> openWarehouses = new HashMap<>();

    public WarehouseService(ServerRuntime runtime) {
        this.runtime = runtime;
    }

    public void openFromChest(ServerPlayer player, BlockPos pos) {
        Optional<WarehouseChestDefinition> chest = findAt(player.serverLevel(), pos);
        if (chest.isEmpty()) {
            return;
        }
        if (!chest.get().enabled()) {
            player.displayClientMessage(Component.literal("该仓库已停用")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        openWarehouses.put(player.getUUID(), new OpenWarehouse(chest.get().id(), 0));
        sendPage(player, chest.get(), 0);
    }

    public void handlePageRequest(ServerPlayer player, String warehouseId, int page) {
        OpenWarehouse open = openWarehouses.get(player.getUUID());
        if (open == null || !open.warehouseId().equals(warehouseId)) {
            return;
        }
        Optional<WarehouseChestDefinition> chest = runtime.data().warehouseChest(warehouseId);
        if (chest.isEmpty() || !chest.get().enabled() || !isNear(player, chest.get())) {
            close(player, warehouseId);
            return;
        }
        openWarehouses.put(player.getUUID(), new OpenWarehouse(warehouseId, Math.max(0, page)));
        sendPage(player, chest.get(), page);
    }

    public void handleWithdraw(ServerPlayer player, WarehouseWithdrawPacket packet) {
        runtime.requireServerThread();
        OpenWarehouse open = openWarehouses.get(player.getUUID());
        if (open == null || !open.warehouseId().equals(packet.warehouseId())) {
            return;
        }
        Optional<WarehouseChestDefinition> chest =
                runtime.data().warehouseChest(packet.warehouseId());
        if (chest.isEmpty() || !chest.get().enabled() || !isNear(player, chest.get())) {
            close(player, packet.warehouseId());
            return;
        }
        PlayerWarehouse warehouse = runtime.data().playerWarehouse(player.getUUID());
        Optional<WarehouseItem> optionalItem = warehouse.item(packet.itemId());
        if (optionalItem.isEmpty() || !chest.get().allows(optionalItem.get().tag())) {
            player.displayClientMessage(Component.literal("该仓库不能取出这件物品")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        WarehouseItem item = optionalItem.get();
        int quantity = Math.max(1, Math.min(64, packet.quantity()));
        if (item.count() < quantity) {
            quantity = (int) Math.min(Integer.MAX_VALUE, item.count());
        }
        long removed = item.remove(quantity);
        if (removed <= 0L) {
            return;
        }
        deliver(player, item.template(), (int) removed);
        warehouse.removeEmpty();
        runtime.data().touch();
        runtime.data().log(player.getGameProfile().getName(),
                item.template().getHoverName().getString(), 0L, "warehouse_out",
                "tag=" + item.tag() + " x" + removed);
        player.displayClientMessage(Component.literal("已从仓库取出 ")
                .append(item.template().getHoverName())
                .append(Component.literal(" ×" + removed))
                .withStyle(ChatFormatting.GREEN), true);
        player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                0.65F, 1.1F);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
                0.5F, 1.3F);
        sendPage(player, chest.get(), open.page());
    }

    public long depositAll(ServerPlayer player, String tag) {
        runtime.requireServerThread();
        String normalizedTag = WarehouseTags.normalize(tag);
        PlayerWarehouse warehouse = runtime.data().playerWarehouse(player.getUUID());
        long moved = 0L;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            moved += warehouse.deposit(normalizedTag, stack);
            player.getInventory().setItem(slot, ItemStack.EMPTY);
        }
        if (moved > 0L) {
            runtime.data().touch();
            runtime.data().log(player.getGameProfile().getName(), "inventory", moved,
                    "warehouse_in", "tag=" + normalizedTag + " forced deposit");
            refreshPlayer(player);
            player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                    0.55F, 0.75F);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS,
                    0.45F, 1.05F);
        }
        return moved;
    }

    public void sendPage(ServerPlayer player, WarehouseChestDefinition chest, int requestedPage) {
        PlayerWarehouse warehouse = runtime.data().playerWarehouse(player.getUUID());
        List<WarehouseItem> visible = warehouse.visible(chest.tags());
        int pageCount = Math.max(1, (visible.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(pageCount - 1, requestedPage));
        int from = page * PAGE_SIZE;
        int to = Math.min(visible.size(), from + PAGE_SIZE);
        List<WarehouseItemView> items = new ArrayList<>();
        long total = 0L;
        for (WarehouseItem item : visible) {
            try {
                total = Math.addExact(total, item.count());
            } catch (ArithmeticException ignored) {
                total = Long.MAX_VALUE;
            }
        }
        for (int i = from; i < to; i++) {
            items.add(WarehouseItemView.from(visible.get(i)));
        }
        NetworkHandler.sendWarehousePage(player, new WarehousePagePacket(chest.id(), chest.name(),
                chest.tags(), page, pageCount, visible.size(), total, items));
        OpenWarehouse current = openWarehouses.get(player.getUUID());
        if (current != null && current.warehouseId().equals(chest.id())) {
            openWarehouses.put(player.getUUID(), new OpenWarehouse(chest.id(), page));
        }
    }

    public void refreshWarehouse(String warehouseId) {
        runtime.requireServerThread();
        runtime.data().warehouseChest(warehouseId).ifPresent(this::updateDisplay);
        for (Map.Entry<UUID, OpenWarehouse> entry : new ArrayList<>(openWarehouses.entrySet())) {
            if (!entry.getValue().warehouseId().equals(warehouseId)) {
                continue;
            }
            ServerPlayer player = runtime.server().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                openWarehouses.remove(entry.getKey());
                continue;
            }
            runtime.data().warehouseChest(warehouseId)
                    .ifPresent(chest -> sendPage(player, chest, entry.getValue().page()));
        }
    }

    public void refreshPlayer(ServerPlayer player) {
        OpenWarehouse open = openWarehouses.get(player.getUUID());
        if (open == null) {
            return;
        }
        runtime.data().warehouseChest(open.warehouseId())
                .ifPresent(chest -> sendPage(player, chest, open.page()));
    }

    public Optional<WarehouseChestDefinition> findAt(ServerLevel level, BlockPos pos) {
        String dimension = level.dimension().location().toString();
        for (WarehouseChestDefinition chest : runtime.data().warehouseChests()) {
            for (ShopBinding binding : chest.bindings()) {
                if (binding.dimension().toString().equals(dimension)
                        && binding.pos().equals(pos)) {
                    return Optional.of(chest);
                }
            }
        }
        return Optional.empty();
    }

    public void bind(WarehouseChestDefinition chest, ServerLevel level, BlockPos pos) {
        runtime.requireServerThread();
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof Container)) {
            throw new IllegalArgumentException("目标必须是箱子或其他容器方块");
        }
        if (runtime.stores().findStoreAt(level, pos).isPresent()) {
            throw new IllegalArgumentException("该容器已绑定为商品商店");
        }
        Optional<WarehouseChestDefinition> conflict = findAt(level, pos);
        if (conflict.isPresent()) {
            throw new IllegalArgumentException(conflict.get().id().equals(chest.id())
                    ? "该箱子已经绑定到此仓库" : "该容器已绑定其他仓库");
        }
        ShopBinding binding = new ShopBinding(level.dimension().location(), pos);
        chest.addBinding(binding);
        runtime.data().touch();
        ensureDisplay(chest, binding);
    }

    public boolean unbind(WarehouseChestDefinition chest, ShopBinding binding) {
        runtime.requireServerThread();
        removeDisplay(binding);
        boolean removed = chest.removeBinding(binding);
        runtime.data().touch();
        return removed;
    }

    public void unbindAll(WarehouseChestDefinition chest) {
        runtime.requireServerThread();
        for (ShopBinding binding : new ArrayList<>(chest.bindings())) {
            removeDisplay(binding);
        }
        chest.clearBindings();
        runtime.data().touch();
    }

    public void chestDeleted(String warehouseId) {
        for (Map.Entry<UUID, OpenWarehouse> entry : new ArrayList<>(openWarehouses.entrySet())) {
            if (!entry.getValue().warehouseId().equals(warehouseId)) {
                continue;
            }
            ServerPlayer player = runtime.server().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                player.displayClientMessage(Component.literal("当前仓库已被服主删除")
                        .withStyle(ChatFormatting.RED), false);
                NetworkHandler.closeWarehouse(player, warehouseId);
            }
            openWarehouses.remove(entry.getKey());
        }
    }

    public void playerDisconnected(UUID playerId) {
        openWarehouses.remove(playerId);
    }

    public void ensureAllDisplays() {
        for (WarehouseChestDefinition chest : runtime.data().warehouseChests()) {
            for (ShopBinding binding : new ArrayList<>(chest.bindings())) {
                removeDisplay(binding);
                binding.clearDisplayEntity();
                ensureDisplay(chest, binding);
            }
        }
    }

    public void ensureDisplaysInChunk(ServerLevel level, int chunkX, int chunkZ) {
        for (WarehouseChestDefinition chest : runtime.data().warehouseChests()) {
            for (ShopBinding binding : chest.bindings()) {
                if (binding.dimension().equals(level.dimension().location())
                        && (binding.pos().getX() >> 4) == chunkX
                        && (binding.pos().getZ() >> 4) == chunkZ) {
                    ensureDisplay(chest, binding);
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
                entity -> entity.getTags().contains(DISPLAY_TAG))) {
            String id = display.getTags().stream()
                    .filter(tag -> tag.startsWith("mineduty_warehouse:"))
                    .map(tag -> tag.substring("mineduty_warehouse:".length()))
                    .findFirst().orElse("");
            Optional<WarehouseChestDefinition> chest = runtime.data().warehouseChest(id);
            boolean valid = chest.isPresent()
                    && chest.get().bindings().stream()
                    .flatMap(binding -> binding.displayEntity().stream())
                    .anyMatch(display.getUUID()::equals);
            if (!valid) {
                display.discard();
            }
        }
        for (ArmorStand display : level.getEntitiesOfClass(ArmorStand.class, bounds,
                entity -> entity.getTags().contains(DISPLAY_TAG))) {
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
            String id = entity.getTags().stream()
                    .filter(tag -> tag.startsWith("mineduty_warehouse:"))
                    .map(tag -> tag.substring("mineduty_warehouse:".length()))
                    .findFirst().orElse("");
            boolean valid = runtime.data().warehouseChest(id)
                    .map(chest -> chest.bindings().stream()
                            .flatMap(binding -> binding.displayEntity().stream())
                            .anyMatch(entity.getUUID()::equals))
                    .orElse(false);
            if (!valid) {
                entity.discard();
            }
        }
    }

    private void ensureDisplay(WarehouseChestDefinition chest, ShopBinding binding) {
        MinecraftServer server = runtime.server();
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION,
                binding.dimension()));
        if (level == null || !level.hasChunkAt(binding.pos())) {
            return;
        }
        TextDisplay display = null;
        if (binding.displayEntity().isPresent()) {
            Entity existing = level.getEntity(binding.displayEntity().get());
            if (existing instanceof TextDisplay textDisplay
                    && existing.getTags().contains("mineduty_warehouse:" + chest.id())) {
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
            CompoundTag data = new CompoundTag();
            data.putString("text", Component.Serializer.toJson(
                    Component.literal("仓库 · " + chest.name())
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
            data.putInt("line_width", 220);
            data.putInt("background", 0x50000000);
            data.putBoolean("see_through", false);
            data.putBoolean("shadow", true);
            data.putString("billboard", "center");
            data.putString("alignment", "center");
            display.load(data);
            display.moveTo(binding.pos().getX() + 0.5D, binding.pos().getY() + 1.12D,
                    binding.pos().getZ() + 0.5D);
            display.setNoGravity(true);
            display.setInvulnerable(true);
            display.addTag(DISPLAY_TAG);
            display.addTag("mineduty_warehouse:" + chest.id());
            level.addFreshEntity(display);
            binding.setDisplayEntity(display.getUUID());
            runtime.data().touch();
        }
        display.moveTo(binding.pos().getX() + 0.5D, binding.pos().getY() + 1.12D,
                binding.pos().getZ() + 0.5D);
    }

    private void updateDisplay(WarehouseChestDefinition chest) {
        for (ShopBinding binding : new ArrayList<>(chest.bindings())) {
            removeDisplay(binding);
            binding.clearDisplayEntity();
            ensureDisplay(chest, binding);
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

    private boolean isNear(ServerPlayer player, WarehouseChestDefinition chest) {
        for (ShopBinding binding : chest.bindings()) {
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

    private void close(ServerPlayer player, String warehouseId) {
        openWarehouses.remove(player.getUUID());
        NetworkHandler.closeWarehouse(player, warehouseId);
    }

    private record OpenWarehouse(String warehouseId, int page) {
    }
}
