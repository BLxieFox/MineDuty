package com.mineduty.server;

import com.mineduty.data.LoadoutDefinition;
import com.mineduty.data.LoadoutSlot;
import com.mineduty.data.PlayerLoadoutProfile;
import com.mineduty.data.ShopProduct;
import com.mineduty.data.StoreDefinition;
import com.mineduty.network.LoadoutEditPagePacket;
import com.mineduty.network.LoadoutOverviewPacket;
import com.mineduty.network.LoadoutSelectPacket;
import com.mineduty.network.LoadoutSetItemPacket;
import com.mineduty.network.LoadoutSummary;
import com.mineduty.network.NetworkHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class LoadoutService {
    private static final int PAGE_SIZE = 48;
    private static final String MARKER = "MineDutyLoadout";

    private final ServerRuntime runtime;

    public LoadoutService(ServerRuntime runtime) {
        this.runtime = runtime;
    }

    public void openOverview(ServerPlayer player) {
        runtime.requireServerThread();
        PlayerLoadoutProfile profile = runtime.data().loadoutProfile(player.getUUID());
        List<LoadoutSummary> summaries = new ArrayList<>();
        for (LoadoutDefinition loadout : profile.loadouts()) {
            summaries.add(new LoadoutSummary(loadout.item(LoadoutSlot.PRIMARY),
                    loadout.item(LoadoutSlot.SECONDARY), loadout.item(LoadoutSlot.THROWABLE)));
        }
        NetworkHandler.sendLoadoutOverview(player,
                new LoadoutOverviewPacket(profile.selectedIndex(), summaries));
    }

    public void openEditor(ServerPlayer player, int loadoutIndex, int slotIndex, int page) {
        runtime.requireServerThread();
        LoadoutSlot slot = slot(slotIndex);
        if (slot == null) {
            return;
        }
        PlayerLoadoutProfile profile = runtime.data().loadoutProfile(player.getUUID());
        sendEditPage(player, profile, loadoutIndex, slot, page);
    }

    public void setItem(ServerPlayer player, LoadoutSetItemPacket packet) {
        runtime.requireServerThread();
        LoadoutSlot slot = slot(packet.slot());
        if (slot == null) {
            return;
        }
        PlayerLoadoutProfile profile = runtime.data().loadoutProfile(player.getUUID());
        List<ItemStack> choices = choices(slot);
        ItemStack selected = ItemStack.EMPTY;
        if (packet.choiceIndex() >= 0) {
            int globalIndex = packet.page() * PAGE_SIZE + packet.choiceIndex();
            if (globalIndex < 0 || globalIndex >= choices.size()) {
                return;
            }
            selected = choices.get(globalIndex);
        }
        profile.loadout(packet.loadoutIndex()).setItem(slot, selected);
        runtime.data().touch();
        if (profile.selectedIndex() == packet.loadoutIndex()) {
            apply(player, profile.loadout(packet.loadoutIndex()));
        }
        sendEditPage(player, profile, packet.loadoutIndex(), slot, packet.page());
        if (!selected.isEmpty()) {
            player.displayClientMessage(Component.literal(slot.displayName() + "：")
                    .append(selected.getHoverName()).withStyle(ChatFormatting.AQUA), true);
        }
    }

    public void select(ServerPlayer player, int loadoutIndex) {
        runtime.requireServerThread();
        PlayerLoadoutProfile profile = runtime.data().loadoutProfile(player.getUUID());
        int index = Math.max(0, Math.min(PlayerLoadoutProfile.MAX_LOADOUTS - 1, loadoutIndex));
        profile.select(index);
        runtime.data().touch();
        apply(player, profile.loadout(index));
        player.displayClientMessage(Component.literal("已应用配置 " + (index + 1))
                .withStyle(ChatFormatting.GREEN), true);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
                0.6F, 1.35F);
        openOverview(player);
    }

    public void applySelectedOnJoin(ServerPlayer player) {
        PlayerLoadoutProfile profile = runtime.data().loadoutProfile(player.getUUID());
        apply(player, profile.loadout(profile.selectedIndex()));
    }

    private void apply(ServerPlayer player, LoadoutDefinition loadout) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (isLoadoutItem(existing)) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
        for (LoadoutSlot slot : LoadoutSlot.values()) {
            ItemStack source = loadout.item(slot);
            if (source.isEmpty()) {
                continue;
            }
            ItemStack stack = source.copy();
            stack.getOrCreateTag().putBoolean(MARKER, true);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
        player.inventoryMenu.broadcastChanges();
    }

    private boolean isLoadoutItem(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(MARKER);
    }

    private void sendEditPage(ServerPlayer player, PlayerLoadoutProfile profile,
                              int loadoutIndex, LoadoutSlot slot, int requestedPage) {
        List<ItemStack> allChoices = choices(slot);
        int pageCount = Math.max(1, (allChoices.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(pageCount - 1, requestedPage));
        int from = page * PAGE_SIZE;
        int to = Math.min(allChoices.size(), from + PAGE_SIZE);
        List<ItemStack> pageChoices = allChoices.subList(from, to).stream()
                .map(ItemStack::copy).toList();
        LoadoutDefinition loadout = profile.loadout(loadoutIndex);
        NetworkHandler.sendLoadoutEditPage(player, new LoadoutEditPagePacket(loadoutIndex,
                slot.ordinal(), page, pageCount,
                List.of(loadout.item(LoadoutSlot.PRIMARY),
                        loadout.item(LoadoutSlot.SECONDARY),
                        loadout.item(LoadoutSlot.THROWABLE)),
                pageChoices));
    }

    private List<ItemStack> choices(LoadoutSlot slot) {
        List<ItemStack> choices = new ArrayList<>();
        for (StoreDefinition store : runtime.data().stores()) {
            if (!store.enabled()) {
                continue;
            }
            for (ShopProduct product : store.products()) {
                if (!product.enabled() || !slot.matchesTag(product.tag())) {
                    continue;
                }
                ItemStack stack = product.stack();
                boolean duplicate = choices.stream()
                        .anyMatch(existing -> ItemStack.isSameItemSameTags(existing, stack));
                if (!duplicate) {
                    choices.add(stack);
                }
            }
        }
        choices.sort(Comparator
                .comparing((ItemStack stack) -> stack.getHoverName().getString(),
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(stack -> {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    return id == null ? "" : id.toString();
                }));
        return choices;
    }

    private static LoadoutSlot slot(int index) {
        return index >= 0 && index < LoadoutSlot.values().length
                ? LoadoutSlot.values()[index] : null;
    }
}
