package com.mineduty.commands;

import com.mineduty.Config;
import com.mineduty.data.ShopProduct;
import com.mineduty.data.ShopBinding;
import com.mineduty.data.StoreDefinition;
import com.mineduty.data.WarehouseChestDefinition;
import com.mineduty.data.WarehouseTags;
import com.mineduty.network.NetworkHandler;
import com.mineduty.server.ServerRuntime;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class MineDutyCommands {
    private MineDutyCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("md_loadout")
                .executes(MineDutyCommands::openLoadout));
        dispatcher.register(Commands.literal("md_store")
                .requires(source -> source.hasPermission(2))
                .executes(MineDutyCommands::openPanel)
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MineDutyCommands::createStore))))
                .then(Commands.literal("add")
                        .then(Commands.argument("store", StringArgumentType.word())
                                .then(Commands.argument("price", LongArgumentType.longArg(0L))
                                        .executes(ctx -> addProduct(ctx,
                                                ShopProduct.UNLIMITED_STOCK,
                                                WarehouseTags.DEFAULT_TAG))
                                        .then(Commands.argument("stock", LongArgumentType.longArg(0L))
                                                .executes(ctx -> addProduct(ctx,
                                                        LongArgumentType.getLong(ctx, "stock"),
                                                        WarehouseTags.DEFAULT_TAG))
                                                .then(Commands.argument("tag",
                                                                StringArgumentType.greedyString())
                                                        .executes(ctx -> addProduct(ctx,
                                                                LongArgumentType.getLong(ctx, "stock"),
                                                                StringArgumentType.getString(ctx, "tag"))))))))
                .then(Commands.literal("update")
                        .then(Commands.argument("store", StringArgumentType.word())
                                .then(Commands.argument("price", LongArgumentType.longArg(0L))
                                        .then(Commands.argument("stock",
                                                        StringArgumentType.word())
                                                .executes(ctx -> updateProduct(ctx,
                                                        WarehouseTags.DEFAULT_TAG))
                                                .then(Commands.argument("tag",
                                                                StringArgumentType.greedyString())
                                                        .executes(ctx -> updateProduct(ctx,
                                                                StringArgumentType.getString(
                                                                        ctx, "tag"))))))))
                .then(Commands.literal("bind")
                        .then(Commands.argument("store", StringArgumentType.word())
                                .executes(MineDutyCommands::bindStore)))
                .then(Commands.literal("unbind")
                        .then(Commands.argument("store", StringArgumentType.word())
                                .executes(MineDutyCommands::unbindStore)))
                .then(Commands.literal("unbindall")
                        .then(Commands.argument("store", StringArgumentType.word())
                                .executes(MineDutyCommands::unbindAllStore)))
                .then(Commands.literal("wcreate")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("tags", StringArgumentType.word())
                                        .then(Commands.argument("name",
                                                        StringArgumentType.greedyString())
                                                .executes(MineDutyCommands::createWarehouse)))))
                .then(Commands.literal("wbind")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(MineDutyCommands::bindWarehouse)))
                .then(Commands.literal("wunbind")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(MineDutyCommands::unbindWarehouse)))
                .then(Commands.literal("wunbindall")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(MineDutyCommands::unbindAllWarehouse)))
                .then(Commands.literal("chests").executes(MineDutyCommands::listChests))
                .then(Commands.literal("deposit")
                        .executes(MineDutyCommands::depositSelf)
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> depositInventory(ctx,
                                        EntityArgument.getPlayer(ctx, "target"),
                                        WarehouseTags.DEFAULT_TAG))
                                .then(Commands.argument("tag", StringArgumentType.greedyString())
                                        .executes(ctx -> depositInventory(ctx,
                                                EntityArgument.getPlayer(ctx, "target"),
                                                StringArgumentType.getString(ctx, "tag"))))))
                .then(Commands.literal("help").executes(MineDutyCommands::help)));
    }

    private static int openLoadout(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        ServerRuntime.get(player.server).loadouts().openOverview(player);
        return 1;
    }

    private static int openPanel(CommandContext<CommandSourceStack> context) {
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        String url = runtime.web().createLaunchUrl();
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.panel", url)
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("command.mineduty.open_browser")))), false);
        if (context.getSource().getEntity() instanceof ServerPlayer player
                && Config.AUTO_OPEN_ADMIN_PANEL.get()) {
            NetworkHandler.sendOpenPanel(player, url);
        }
        return 1;
    }

    private static int createStore(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id").toLowerCase(Locale.ROOT);
        String name = StringArgumentType.getString(context, "name");
        if (!id.matches("[a-z0-9_-]{2,32}")) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.invalid_id"));
            return 0;
        }
        StoreDefinition store = new StoreDefinition(id, name, "通用", true, null);
        boolean created = ServerRuntime.get(context.getSource().getServer()).data().createStore(store);
        if (!created) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.exists", id));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.created",
                name, id).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int addProduct(CommandContext<CommandSourceStack> context, long stock,
                                  String tag) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.hold_item"));
            return 0;
        }
        String storeId = StringArgumentType.getString(context, "store");
        Optional<StoreDefinition> store = ServerRuntime.get(player.server).data().store(storeId);
        if (store.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.no_store", storeId));
            return 0;
        }
        long price = LongArgumentType.getLong(context, "price");
        String normalizedTag = WarehouseTags.normalize(tag);
        ShopProduct product = ShopProduct.create(held, price, stock, normalizedTag);
        store.get().addProduct(product);
        ServerRuntime.get(player.server).data().touch();
        ServerRuntime.get(player.server).stores().refreshStore(storeId);
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.product_added",
                held.getHoverName(), store.get().name(), price).withStyle(ChatFormatting.GREEN),
                false);
        context.getSource().sendSuccess(() -> Component.literal("仓库标签：" + normalizedTag)
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int updateProduct(CommandContext<CommandSourceStack> context, String tag) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.hold_item"));
            return 0;
        }
        String storeId = StringArgumentType.getString(context, "store");
        Optional<StoreDefinition> optionalStore =
                ServerRuntime.get(player.server).data().store(storeId);
        if (optionalStore.isEmpty()) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.no_store", storeId));
            return 0;
        }
        long price = LongArgumentType.getLong(context, "price");
        long stock;
        try {
            stock = parseStock(StringArgumentType.getString(context, "stock"));
        } catch (IllegalArgumentException exception) {
            context.getSource().sendFailure(Component.literal(
                    "库存必须是 -1（无限）或 0 以上的整数"));
            return 0;
        }
        String normalizedTag = WarehouseTags.normalize(tag);
        StoreDefinition store = optionalStore.get();
        Optional<ShopProduct> existing = store.products().stream()
                .filter(product -> ItemStack.isSameItemSameTags(product.stack(), held))
                .findFirst();
        boolean created = existing.isEmpty();
        ShopProduct product = existing.orElseGet(() ->
                ShopProduct.create(held, price, stock, normalizedTag));
        product.setPrice(price);
        product.setStock(stock);
        product.setTag(normalizedTag);
        product.setEnabled(true);
        if (created) {
            store.addProduct(product);
        }
        ServerRuntime runtime = ServerRuntime.get(player.server);
        runtime.data().touch();
        runtime.data().log(player.getGameProfile().getName(), held.getHoverName().getString(),
                price, created ? "product_add" : "product_update",
                "store=" + storeId + " price=" + price + " stock="
                        + (stock < 0L ? "unlimited" : stock) + " tag=" + normalizedTag);
        runtime.stores().refreshStore(storeId);
        context.getSource().sendSuccess(() -> Component.translatable(
                        created ? "command.mineduty.product_added"
                                : "command.mineduty.product_updated",
                        held.getHoverName(), store.name(), price)
                .withStyle(ChatFormatting.GREEN), false);
        context.getSource().sendSuccess(() -> Component.literal(
                        "库存：" + (stock < 0L ? "无限" : stock)
                                + "  标签：" + normalizedTag)
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static long parseStock(String value) {
        if ("-1".equals(value) || "unlimited".equalsIgnoreCase(value)
                || "inf".equalsIgnoreCase(value)) {
            return ShopProduct.UNLIMITED_STOCK;
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed < 0L) {
                throw new IllegalArgumentException("negative stock");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("invalid stock", exception);
        }
    }

    private static int bindStore(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        HitResult hit = player.pick(12.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.look_at_chest"));
            return 0;
        }
        String storeId = StringArgumentType.getString(context, "store");
        Optional<StoreDefinition> store = ServerRuntime.get(player.server).data().store(storeId);
        if (store.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.no_store", storeId));
            return 0;
        }
        BlockPos pos = blockHit.getBlockPos();
        try {
            ServerRuntime.get(player.server).stores().bind(store.get(), player.serverLevel(), pos);
        } catch (IllegalArgumentException exception) {
            context.getSource().sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.bound",
                store.get().name(), pos.getX(), pos.getY(), pos.getZ())
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int unbindStore(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        String storeId = StringArgumentType.getString(context, "store");
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        Optional<StoreDefinition> store = runtime.data().store(storeId);
        if (store.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.no_store", storeId));
            return 0;
        }
        BlockPos pos = targetedBlock(player);
        if (pos == null) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.look_at_chest"));
            return 0;
        }
        Optional<ShopBinding> binding = findBinding(store.get().bindings(), pos,
                player.serverLevel().dimension().location());
        if (binding.isEmpty()) {
            context.getSource().sendFailure(Component.literal("准星所指箱子没有绑定此商店"));
            return 0;
        }
        runtime.stores().unbind(store.get(), binding.get());
        runtime.stores().refreshStore(storeId);
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.unbound",
                store.get().name()).withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int unbindAllStore(CommandContext<CommandSourceStack> context) {
        String storeId = StringArgumentType.getString(context, "store");
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        Optional<StoreDefinition> store = runtime.data().store(storeId);
        if (store.isEmpty()) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.no_store", storeId));
            return 0;
        }
        runtime.stores().unbindAll(store.get());
        runtime.stores().refreshStore(storeId);
        context.getSource().sendSuccess(() -> Component.literal("已解除该商店的全部箱子绑定")
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int createWarehouse(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id").toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{2,32}")) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.invalid_id"));
            return 0;
        }
        String name = StringArgumentType.getString(context, "name");
        List<String> tags = WarehouseTags.parse(StringArgumentType.getString(context, "tags"));
        WarehouseChestDefinition chest = new WarehouseChestDefinition(id, name, tags, true);
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        if (!runtime.data().createWarehouseChest(chest)) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.exists", id));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("已创建仓库 ")
                .append(Component.literal(name).withStyle(ChatFormatting.AQUA))
                .append(Component.literal("，标签：" + String.join("、", tags))), true);
        return 1;
    }

    private static int bindWarehouse(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        String id = StringArgumentType.getString(context, "id");
        ServerRuntime runtime = ServerRuntime.get(player.server);
        Optional<WarehouseChestDefinition> chest = runtime.data().warehouseChest(id);
        if (chest.isEmpty()) {
            context.getSource().sendFailure(Component.literal("仓库不存在：" + id));
            return 0;
        }
        BlockPos pos = targetedBlock(player);
        if (pos == null) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.look_at_chest"));
            return 0;
        }
        try {
            runtime.warehouses().bind(chest.get(), player.serverLevel(), pos);
        } catch (IllegalArgumentException exception) {
            context.getSource().sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("已将箱子绑定到仓库 ")
                .append(Component.literal(chest.get().name()).withStyle(ChatFormatting.AQUA)), true);
        return 1;
    }

    private static int unbindWarehouse(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        String id = StringArgumentType.getString(context, "id");
        ServerRuntime runtime = ServerRuntime.get(player.server);
        Optional<WarehouseChestDefinition> chest = runtime.data().warehouseChest(id);
        if (chest.isEmpty()) {
            context.getSource().sendFailure(Component.literal("仓库不存在：" + id));
            return 0;
        }
        BlockPos pos = targetedBlock(player);
        if (pos == null) {
            context.getSource().sendFailure(Component.translatable(
                    "command.mineduty.look_at_chest"));
            return 0;
        }
        Optional<ShopBinding> binding = findBinding(chest.get().bindings(), pos,
                player.serverLevel().dimension().location());
        if (binding.isEmpty()) {
            context.getSource().sendFailure(Component.literal("准星所指箱子没有绑定此仓库"));
            return 0;
        }
        runtime.warehouses().unbind(chest.get(), binding.get());
        runtime.warehouses().refreshWarehouse(id);
        context.getSource().sendSuccess(() -> Component.literal("已解绑该仓库箱子")
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int unbindAllWarehouse(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id");
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        Optional<WarehouseChestDefinition> chest = runtime.data().warehouseChest(id);
        if (chest.isEmpty()) {
            context.getSource().sendFailure(Component.literal("仓库不存在：" + id));
            return 0;
        }
        runtime.warehouses().unbindAll(chest.get());
        runtime.warehouses().refreshWarehouse(id);
        context.getSource().sendSuccess(() -> Component.literal("已解除该仓库的全部箱子绑定")
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int listChests(CommandContext<CommandSourceStack> context) {
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        List<StoreDefinition> bound = runtime.data().stores().stream()
                .filter(store -> !store.bindings().isEmpty()).toList();
        List<WarehouseChestDefinition> warehouseBound =
                runtime.data().warehouseChests().stream()
                        .filter(chest -> !chest.bindings().isEmpty()).toList();
        if (bound.isEmpty() && warehouseBound.isEmpty()) {
            context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.no_chests")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.chest_header",
                bound.size() + warehouseBound.size()).withStyle(ChatFormatting.GOLD), false);
        for (StoreDefinition store : bound) {
            for (ShopBinding binding : store.bindings()) {
                BlockPos pos = binding.pos();
                context.getSource().sendSuccess(() -> Component.literal("• ")
                        .append(Component.literal(store.name()).withStyle(ChatFormatting.GOLD))
                        .append(Component.literal(" [" + store.type() + "] ")
                                .withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(binding.dimension() + " " + pos.getX() + " " +
                                pos.getY() + " " + pos.getZ())
                                .withStyle(ChatFormatting.AQUA)), false);
            }
        }
        for (WarehouseChestDefinition chest : warehouseBound) {
            for (ShopBinding binding : chest.bindings()) {
                BlockPos pos = binding.pos();
                context.getSource().sendSuccess(() -> Component.literal("• ")
                        .append(Component.literal("仓库 " + chest.name())
                                .withStyle(ChatFormatting.AQUA))
                        .append(Component.literal(" [" + String.join("、", chest.tags()) + "] ")
                                .withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(binding.dimension() + " " + pos.getX() + " " +
                                pos.getY() + " " + pos.getZ())
                                .withStyle(ChatFormatting.LIGHT_PURPLE)), false);
            }
        }
        return bound.stream().mapToInt(store -> store.bindings().size()).sum()
                + warehouseBound.stream().mapToInt(chest -> chest.bindings().size()).sum();
    }

    private static int depositInventory(CommandContext<CommandSourceStack> context,
                                        ServerPlayer target, String tag) {
        ServerRuntime runtime = ServerRuntime.get(context.getSource().getServer());
        String normalizedTag = WarehouseTags.normalize(tag);
        long moved = runtime.warehouses().depositAll(target, normalizedTag);
        if (moved <= 0L) {
            context.getSource().sendFailure(Component.literal("目标玩家背包为空"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable(
                "command.mineduty.deposited", moved, normalizedTag)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int depositSelf(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("command.mineduty.player_only"));
            return 0;
        }
        return depositInventory(context, player, WarehouseTags.DEFAULT_TAG);
    }

    @javax.annotation.Nullable
    private static BlockPos targetedBlock(ServerPlayer player) {
        HitResult hit = player.pick(12.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return blockHit.getBlockPos();
    }

    private static Optional<ShopBinding> findBinding(List<ShopBinding> bindings, BlockPos pos,
                                                      net.minecraft.resources.ResourceLocation dimension) {
        return bindings.stream().filter(binding -> binding.pos().equals(pos)
                && binding.dimension().equals(dimension)).findFirst();
    }

    private static int help(CommandContext<CommandSourceStack> context) {
        context.getSource().sendSuccess(() -> Component.translatable("command.mineduty.help")
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }
}
