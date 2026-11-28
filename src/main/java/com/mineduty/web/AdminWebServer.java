package com.mineduty.web;

import com.mineduty.Config;
import com.mineduty.MineDutyMod;
import com.mineduty.data.Account;
import com.mineduty.data.ShopBinding;
import com.mineduty.data.ShopProduct;
import com.mineduty.data.StoreDefinition;
import com.mineduty.data.TransactionRecord;
import com.mineduty.data.WarehouseChestDefinition;
import com.mineduty.data.WarehouseTags;
import com.mineduty.data.LoadoutSlot;
import com.mineduty.server.ServerRuntime;
import com.mineduty.web.AdminSnapshot.AccountRow;
import com.mineduty.web.AdminSnapshot.CatalogItem;
import com.mineduty.web.AdminSnapshot.ChestRow;
import com.mineduty.web.AdminSnapshot.ProductRow;
import com.mineduty.web.AdminSnapshot.StoreDetail;
import com.mineduty.web.AdminSnapshot.StoreRow;
import com.mineduty.web.AdminSnapshot.TransactionRow;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

public final class AdminWebServer {
    private static final int MAX_FORM_BYTES = 64 * 1024;
    private static final int ITEM_PAGE_SIZE = 120;
    private static final Duration LAUNCH_TOKEN_LIFETIME = Duration.ofMinutes(3);

    private final ServerRuntime runtime;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> launchTokens = new ConcurrentHashMap<>();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final ItemIconProvider icons;

    @Nullable
    private HttpServer httpServer;
    @Nullable
    private ExecutorService executor;
    private int actualPort;

    public AdminWebServer(ServerRuntime runtime) {
        this.runtime = runtime;
        this.icons = new ItemIconProvider(runtime.server());
    }

    public void start() {
        if (httpServer != null) {
            return;
        }
        try {
            httpServer = bind(Config.ADMIN_PORT.get());
            actualPort = httpServer.getAddress().getPort();
            ThreadFactory threadFactory = new ThreadFactory() {
                private final AtomicInteger counter = new AtomicInteger();

                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable,
                            "MineDuty-AdminWeb-" + counter.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }
            };
            executor = Executors.newFixedThreadPool(4, threadFactory);
            httpServer.setExecutor(executor);
            httpServer.createContext("/", this::handle);
            httpServer.start();
        } catch (IOException exception) {
            MineDutyMod.LOGGER.error("Could not start MineDuty local admin panel", exception);
            if (httpServer != null) {
                httpServer.stop(0);
                httpServer = null;
            }
        }
    }

    public void stop() {
        if (httpServer != null) {
            httpServer.stop(1);
            httpServer = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        sessions.clear();
        launchTokens.clear();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + actualPort;
    }

    public String createLaunchUrl() {
        long now = System.currentTimeMillis();
        launchTokens.entrySet().removeIf(entry ->
                now - entry.getValue() > LAUNCH_TOKEN_LIFETIME.toMillis());
        String token = randomToken(32);
        launchTokens.put(token, now);
        return baseUrl() + "/auth/" + token;
    }

    private HttpServer bind(int configuredPort) throws IOException {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        try {
            return HttpServer.create(new InetSocketAddress(loopback, configuredPort), 32);
        } catch (IOException firstFailure) {
            if (configuredPort == 0) {
                throw firstFailure;
            }
            MineDutyMod.LOGGER.warn("Admin port {} is unavailable; selecting an ephemeral loopback port",
                    configuredPort);
            return HttpServer.create(new InetSocketAddress(loopback, 0), 32);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            addSecurityHeaders(exchange);
            if (!isLoopbackRequest(exchange)) {
                sendText(exchange, 403, "MineDuty admin panel is loopback-only.");
                return;
            }
            String path = exchange.getRequestURI().getPath();
            if ("/favicon.ico".equals(path)) {
                send(exchange, 204, "image/x-icon", new byte[0]);
                return;
            }
            if (path.startsWith("/auth/")) {
                authenticate(exchange, path.substring("/auth/".length()));
                return;
            }
            if (path.equals("/assets/admin.css") || path.equals("/assets/admin.js")) {
                sendAsset(exchange, path);
                return;
            }

            Session session = sessionFor(exchange);
            if (session == null) {
                sendText(exchange, 401, "Unauthorized. Run /md_store in Minecraft to get a new local link.");
                return;
            }

            if ("GET".equals(exchange.getRequestMethod())) {
                handleGet(exchange, path, session);
                return;
            }
            if ("POST".equals(exchange.getRequestMethod())) {
                handlePost(exchange, path, session);
                return;
            }
            exchange.getResponseHeaders().set("Allow", "GET, POST");
            sendText(exchange, 405, "Method not allowed.");
        } catch (Throwable throwable) {
            MineDutyMod.LOGGER.error("MineDuty admin request failed: {}",
                    exchange.getRequestURI(), throwable);
            sendText(exchange, 500, "Internal MineDuty admin error.");
        } finally {
            exchange.close();
        }
    }

    private void authenticate(HttpExchange exchange, String token) throws IOException {
        Long issued = launchTokens.remove(token);
        if (issued == null
                || System.currentTimeMillis() - issued > LAUNCH_TOKEN_LIFETIME.toMillis()) {
            sendText(exchange, 401, "This admin link is invalid or expired. Run /md_store again.");
            return;
        }
        String sessionId = randomToken(32);
        int minutes = Config.SESSION_MINUTES.get();
        long expiresAt = System.currentTimeMillis() + minutes * 60_000L;
        sessions.put(sessionId, new Session(randomToken(24), expiresAt));
        exchange.getResponseHeaders().add("Set-Cookie", "mineduty_session=" + sessionId
                + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + minutes * 60);
        redirect(exchange, "/");
    }

    private void handleGet(HttpExchange exchange, String path, Session session) {
        Map<String, String> query = parseUrlEncoded(exchange.getRequestURI().getRawQuery());
        String notice = query.get("notice");
        String error = query.get("error");
        switch (path) {
            case "/" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.dashboard(snapshot(), session.csrf(), notice, error)));
            case "/players" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.players(snapshot(), session.csrf(),
                            query.getOrDefault("q", ""), notice, error)));
            case "/stores" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.stores(snapshot(), session.csrf(), notice, error)));
            case "/store" -> {
                String id = query.getOrDefault("id", "");
                sendHtml(exchange, onServer(() -> {
                    StoreDefinition store = runtime.data().store(id).orElseThrow(
                            () -> new IllegalArgumentException("Store not found"));
                    return WebPageRenderer.storeDetail(storeDetail(store),
                            runtime.data().recoveryPercent(), session.csrf(), notice, error);
                }));
            }
            case "/items" -> sendHtml(exchange, onServer(() -> {
                int page = parseInt(query.getOrDefault("page", "0"), 0, Integer.MAX_VALUE);
                String target = query.getOrDefault("store", "");
                return WebPageRenderer.items(catalog(), storeRows(), target,
                        query.getOrDefault("q", ""), page, ITEM_PAGE_SIZE,
                        session.csrf(), notice, error);
            }));
            case "/chests" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.chests(snapshot(), session.csrf(), notice, error)));
            case "/warehouse" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.warehouses(snapshot(), session.csrf(), notice, error)));
            case "/logs" -> sendHtml(exchange, onServer(() ->
                    WebPageRenderer.logs(snapshot(), notice, error)));
            case "/api/icon" -> sendIcon(exchange, query.getOrDefault("item", ""));
            default -> sendText(exchange, 404, "Not found.");
        }
    }

    private void handlePost(HttpExchange exchange, String path, Session session) {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT)
                .startsWith("application/x-www-form-urlencoded")) {
            sendText(exchange, 415, "Expected an HTML form.");
            return;
        }
        String contentTypeLength = exchange.getRequestHeaders().getFirst("Content-Length");
        if (contentTypeLength != null) {
            try {
                if (Long.parseLong(contentTypeLength) > MAX_FORM_BYTES) {
                    sendText(exchange, 413, "Form body too large.");
                    return;
                }
            } catch (NumberFormatException exception) {
                sendText(exchange, 400, "Invalid Content-Length.");
                return;
            }
        }
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (!isSameOrigin(exchange, origin)) {
            MineDutyMod.LOGGER.warn("Rejected admin POST with Origin={} Host={}",
                    origin, exchange.getRequestHeaders().getFirst("Host"));
            sendText(exchange, 403, "Cross-origin request denied.");
            return;
        }
        String fetchSite = exchange.getRequestHeaders().getFirst("Sec-Fetch-Site");
        if (fetchSite != null && !"same-origin".equals(fetchSite) && !"none".equals(fetchSite)) {
            sendText(exchange, 403, "Cross-site request denied.");
            return;
        }

        Map<String, String> form;
        try (InputStream stream = exchange.getRequestBody()) {
            byte[] body = stream.readNBytes(MAX_FORM_BYTES + 1);
            if (body.length > MAX_FORM_BYTES) {
                sendText(exchange, 413, "Form body too large.");
                return;
            }
            form = parseUrlEncoded(new String(body, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            sendText(exchange, 400, "Could not read form.");
            return;
        }
        String csrf = form.getOrDefault("csrf", "");
        if (!MessageDigest.isEqual(csrf.getBytes(StandardCharsets.UTF_8),
                session.csrf().getBytes(StandardCharsets.UTF_8))) {
            sendText(exchange, 403, "Invalid CSRF token.");
            return;
        }

        ActionResult result;
        try {
            result = onServer(() -> dispatchAction(path, form));
        } catch (Throwable throwable) {
            String message = rootMessage(throwable);
            String fallback = fallbackPath(path, form);
            redirectWithMessage(exchange, fallback, null, message);
            return;
        }
        redirectWithMessage(exchange, result.location(),
                result.success() ? result.message() : null,
                result.success() ? null : result.message());
    }

    private ActionResult dispatchAction(String path, Map<String, String> form) {
        String id = form.getOrDefault("id", "").trim();
        StoreDefinition store;
        switch (path) {
            case "/settings" -> {
                int recovery = parseInt(form.get("recovery"), 0, 100);
                runtime.data().setRecoveryPercent(recovery);
                for (StoreDefinition each : runtime.data().stores()) {
                    runtime.stores().refreshStore(each.id());
                }
                audit("global", 0, "settings_update", "recovery=" + recovery + "%");
                return ok("/", "全局回收比例已更新");
            }
            case "/stores/create" -> {
                String newId = requireId(form.get("id"));
                String name = requireText(form.get("name"), 1, 64);
                String type = requireText(form.get("type"), 1, 32);
                StoreDefinition created = new StoreDefinition(newId, name, type, true, null);
                if (!runtime.data().createStore(created)) {
                    throw new IllegalArgumentException("商店 ID 已存在");
                }
                audit(newId, 0, "store_create", name + " [" + type + "]");
                return ok("/store?id=" + encode(newId), "商店已创建，请继续添加商品并绑定箱子");
            }
            case "/stores/update" -> {
                store = requireStore(id);
                String name = requireText(form.get("name"), 1, 64);
                String type = requireText(form.get("type"), 1, 32);
                Integer recovery = optionalInt(form.get("recovery"), 0, 100);
                boolean enabled = has(form, "enabled");
                store.setName(name);
                store.setType(type);
                store.setRecoveryPercent(recovery);
                store.setEnabled(enabled);
                runtime.data().touch();
                runtime.stores().refreshStore(store.id());
                audit(store.id(), 0, "store_update", name + " recovery=" +
                        (recovery == null ? "global" : recovery + "%") + " enabled=" + enabled);
                return ok("/store?id=" + encode(store.id()), "商店设置已保存并推送到游戏");
            }
            case "/stores/delete" -> {
                store = requireStore(id);
                for (ShopBinding binding : store.bindings()) {
                    runtime.stores().removeDisplay(binding);
                }
                runtime.stores().storeDeleted(store.id());
                runtime.data().deleteStore(store.id());
                audit(store.id(), 0, "store_delete", store.name());
                return ok("/stores", "商店已删除");
            }
            case "/players/set" -> {
                UUID playerId;
                try {
                    playerId = UUID.fromString(form.getOrDefault("uuid", "").trim());
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException("玩家 UUID 格式不正确");
                }
                String name = requireText(form.get("name"), 1, 32);
                long balance = parseLong(form.get("balance"), 0L);
                runtime.setCoins(playerId, name, balance, "admin.web", "web-admin");
                runtime.stores().refreshBalances();
                audit(name, balance, "player_balance", "uuid=" + playerId);
                return ok("/players", "玩家余额已实时更新");
            }
            case "/products/add" -> {
                store = requireStore(form.getOrDefault("store", ""));
                String itemId = form.getOrDefault("item", "").trim();
                ResourceLocation itemLocation = ResourceLocation.tryParse(itemId);
                Item item = itemLocation == null ? null : ForgeRegistries.ITEMS.getValue(itemLocation);
                if (item == null || new ItemStack(item).isEmpty()) {
                    throw new IllegalArgumentException("物品 ID 不存在或不是已注册物品");
                }
                ItemStack stack = new ItemStack(item);
                String customName = form.getOrDefault("display_name", "").trim();
                if (!customName.isBlank()) {
                    stack.setHoverName(Component.literal(requireText(customName, 1, 64)));
                }
                long price = parseLong(form.get("price"), 0L);
                long stock = has(form, "unlimited")
                        ? ShopProduct.UNLIMITED_STOCK : parseLong(form.get("stock"), 0L);
                String tag = WarehouseTags.normalize(
                        form.getOrDefault("tag", WarehouseTags.DEFAULT_TAG));
                ShopProduct product = ShopProduct.create(stack, price, stock, tag);
                store.addProduct(product);
                runtime.data().touch();
                runtime.stores().refreshStore(store.id());
                audit(store.id(), 0, "product_add", itemId + " price=" + price + " stock=" +
                        (stock < 0 ? "unlimited" : stock) + " tag=" + tag);
                return ok("/store?id=" + encode(store.id()), "商品已添加到商店");
            }
            case "/products/update" -> {
                store = requireStore(form.getOrDefault("store", ""));
                ShopProduct product = store.product(form.getOrDefault("product", ""))
                        .orElseThrow(() -> new IllegalArgumentException("商品不存在"));
                long price = parseLong(form.get("price"), 0L);
                long stock = has(form, "unlimited")
                        ? ShopProduct.UNLIMITED_STOCK : parseLong(form.get("stock"), 0L);
                product.setPrice(price);
                product.setStock(stock);
                product.setEnabled(has(form, "enabled"));
                product.setTag(WarehouseTags.normalize(
                        form.getOrDefault("tag", product.tag())));
                runtime.data().touch();
                runtime.stores().refreshStore(store.id());
                audit(store.id(), 0, "product_update", product.stack().getHoverName().getString()
                        + " price=" + price + " stock=" + (stock < 0 ? "unlimited" : stock)
                        + " tag=" + product.tag());
                return ok("/store?id=" + encode(store.id()), "商品价格和库存已实时更新");
            }
            case "/products/remove" -> {
                store = requireStore(form.getOrDefault("store", ""));
                if (!store.removeProduct(form.getOrDefault("product", ""))) {
                    throw new IllegalArgumentException("商品不存在");
                }
                runtime.data().touch();
                runtime.stores().refreshStore(store.id());
                audit(store.id(), 0, "product_remove", form.getOrDefault("product", ""));
                return ok("/store?id=" + encode(store.id()), "商品已移除");
            }
            case "/chests/bind" -> {
                store = requireStore(id);
                ResourceLocation dimension = ResourceLocation.tryParse(
                        form.getOrDefault("dimension", ""));
                if (dimension == null) {
                    throw new IllegalArgumentException("维度 ID 格式不正确");
                }
                int x = parseInt(form.get("x"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int y = parseInt(form.get("y"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int z = parseInt(form.get("z"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                ServerLevel level = runtime.server().getLevel(ResourceKey.create(
                        Registries.DIMENSION, dimension));
                if (level == null) {
                    throw new IllegalArgumentException("维度未加载或不存在");
                }
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.hasChunkAt(pos)) {
                    throw new IllegalArgumentException("目标区块尚未加载，请先到附近加载区块");
                }
                if (!(level.getBlockEntity(pos) instanceof Container)) {
                    throw new IllegalArgumentException("目标方块不是箱子或其他容器");
                }
                runtime.stores().bind(store, level, pos);
                audit(id, 0, "chest_bind", dimension + " " + x + " " + y + " " + z);
                return ok("/chests", "箱子已绑定，名称悬浮文本已生成");
            }
            case "/chests/unbind" -> {
                store = requireStore(id);
                ResourceLocation dimension = ResourceLocation.tryParse(
                        form.getOrDefault("dimension", ""));
                int x = parseInt(form.get("x"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int y = parseInt(form.get("y"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int z = parseInt(form.get("z"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                Optional<ShopBinding> binding = dimension == null ? Optional.empty()
                        : store.bindings().stream().filter(candidate ->
                        candidate.dimension().equals(dimension) && candidate.pos().equals(
                                new BlockPos(x, y, z))).findFirst();
                if (binding.isEmpty()) {
                    throw new IllegalArgumentException("该商店没有绑定箱子");
                }
                runtime.stores().unbind(store, binding.get());
                audit(id, 0, "chest_unbind", "web");
                return ok("/chests", "箱子已解绑");
            }
            case "/warehouse/create" -> {
                String newId = requireId(form.get("id"));
                String name = requireText(form.get("name"), 1, 64);
                List<String> tags = WarehouseTags.parse(form.getOrDefault("tags", ""));
                WarehouseChestDefinition chest = new WarehouseChestDefinition(
                        newId, name, tags, true);
                if (!runtime.data().createWarehouseChest(chest)) {
                    throw new IllegalArgumentException("仓库 ID 已存在");
                }
                audit(newId, 0, "warehouse_create", name + " tags=" + tags);
                return ok("/warehouse", "仓库已创建，请绑定箱子");
            }
            case "/warehouse/update" -> {
                WarehouseChestDefinition chest = requireWarehouse(id);
                chest.setName(requireText(form.get("name"), 1, 64));
                chest.setTags(WarehouseTags.parse(form.getOrDefault("tags", "")));
                chest.setEnabled(has(form, "enabled"));
                runtime.data().touch();
                runtime.warehouses().refreshWarehouse(chest.id());
                audit(id, 0, "warehouse_update", chest.name() + " tags=" + chest.tags());
                return ok("/warehouse", "仓库参数已更新");
            }
            case "/warehouse/delete" -> {
                WarehouseChestDefinition chest = requireWarehouse(id);
                for (ShopBinding binding : chest.bindings()) {
                    runtime.warehouses().removeDisplay(binding);
                }
                runtime.warehouses().chestDeleted(id);
                runtime.data().deleteWarehouseChest(id);
                audit(id, 0, "warehouse_delete", chest.name());
                return ok("/warehouse", "仓库已删除");
            }
            case "/warehouse/bind" -> {
                WarehouseChestDefinition chest = requireWarehouse(id);
                ResourceLocation dimension = ResourceLocation.tryParse(
                        form.getOrDefault("dimension", ""));
                if (dimension == null) {
                    throw new IllegalArgumentException("维度 ID 格式不正确");
                }
                int x = parseInt(form.get("x"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int y = parseInt(form.get("y"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int z = parseInt(form.get("z"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                ServerLevel level = runtime.server().getLevel(ResourceKey.create(
                        Registries.DIMENSION, dimension));
                if (level == null) {
                    throw new IllegalArgumentException("维度未加载或不存在");
                }
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.hasChunkAt(pos)) {
                    throw new IllegalArgumentException("目标区块尚未加载");
                }
                runtime.warehouses().bind(chest, level, pos);
                audit(id, 0, "warehouse_bind", dimension + " " + x + " " + y + " " + z);
                return ok("/warehouse", "仓库箱子已绑定");
            }
            case "/warehouse/unbind" -> {
                WarehouseChestDefinition chest = requireWarehouse(id);
                ResourceLocation dimension = ResourceLocation.tryParse(
                        form.getOrDefault("dimension", ""));
                int x = parseInt(form.get("x"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int y = parseInt(form.get("y"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                int z = parseInt(form.get("z"), Integer.MIN_VALUE, Integer.MAX_VALUE);
                Optional<ShopBinding> binding = dimension == null ? Optional.empty()
                        : chest.bindings().stream().filter(candidate ->
                        candidate.dimension().equals(dimension) && candidate.pos().equals(
                                new BlockPos(x, y, z))).findFirst();
                if (binding.isEmpty()) {
                    throw new IllegalArgumentException("该仓库没有绑定这个箱子");
                }
                runtime.warehouses().unbind(chest, binding.get());
                audit(id, 0, "warehouse_unbind", chest.name());
                return ok("/warehouse", "仓库箱子已解绑");
            }
            case "/warehouse/deposit" -> {
                UUID playerId;
                try {
                    playerId = UUID.fromString(form.getOrDefault("uuid", ""));
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException("玩家 UUID 格式不正确");
                }
                ServerPlayer player = runtime.server().getPlayerList().getPlayer(playerId);
                if (player == null) {
                    throw new IllegalArgumentException("该玩家当前不在线");
                }
                String tag = WarehouseTags.normalize(
                        form.getOrDefault("tag", WarehouseTags.DEFAULT_TAG));
                long moved = runtime.warehouses().depositAll(player, tag);
                audit(player.getGameProfile().getName(), moved, "warehouse_in", "tag=" + tag);
                return ok("/warehouse", "已强制存入 " + moved + " 件物品");
            }
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }

    private void sendIcon(HttpExchange exchange, String itemId) {
        ResourceLocation location = ResourceLocation.tryParse(itemId);
        if (location == null || !ForgeRegistries.ITEMS.containsKey(location)) {
            sendText(exchange, 404, "Unknown item.");
            return;
        }
        byte[] image = icons.icon(itemId);
        send(exchange, 200, "image/png", image);
    }

    private AdminSnapshot snapshot() {
        runtime.requireServerThread();
        List<AccountRow> accounts = runtime.data().accounts().stream()
                .sorted(Comparator.comparing(account -> account.name, String.CASE_INSENSITIVE_ORDER))
                .map(account -> {
                    var warehouse = runtime.data().playerWarehouseIfPresent(account.id);
                    return new AccountRow(account.id, account.name, account.coins,
                            runtime.server().getPlayerList().getPlayer(account.id) != null,
                            warehouse == null ? 0 : warehouse.uniqueItems(),
                            warehouse == null ? 0L : warehouse.totalItems());
                })
                .toList();
        long total = 0L;
        for (Account account : runtime.data().accounts()) {
            total = saturatedAdd(total, account.coins);
        }
        List<StoreRow> stores = storeRows();
        List<ChestRow> chests = new ArrayList<>();
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopBinding binding : store.bindings()) {
                BlockPos pos = binding.pos();
                chests.add(new ChestRow(store.id(), store.name(), store.type(),
                        binding.dimension().toString(), pos.getX(), pos.getY(), pos.getZ()));
            }
        }
        chests.sort(Comparator.comparing(ChestRow::storeName, String.CASE_INSENSITIVE_ORDER));
        List<AdminSnapshot.WarehouseRow> warehouseRows = runtime.data().warehouseChests().stream()
                .sorted(Comparator.comparing(WarehouseChestDefinition::name,
                        String.CASE_INSENSITIVE_ORDER))
                .map(chest -> {
                    List<AdminSnapshot.BindingRow> bindings = chest.bindings().stream()
                            .map(binding -> new AdminSnapshot.BindingRow(
                                    binding.dimension().toString(), binding.pos().getX(),
                                    binding.pos().getY(), binding.pos().getZ()))
                            .toList();
                    return new AdminSnapshot.WarehouseRow(chest.id(), chest.name(),
                            chest.enabled(), chest.tags(), bindings);
                }).toList();
        Set<String> knownTags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        knownTags.add(WarehouseTags.DEFAULT_TAG);
        for (LoadoutSlot slot : LoadoutSlot.values()) {
            knownTags.add(slot.displayName());
        }
        for (StoreDefinition store : runtime.data().stores()) {
            for (ShopProduct product : store.products()) {
                knownTags.add(product.tag());
            }
        }
        for (WarehouseChestDefinition chest : runtime.data().warehouseChests()) {
            knownTags.addAll(chest.tags());
        }
        for (var warehouse : runtime.data().playerWarehouses()) {
            for (var item : warehouse.items()) {
                if (item.count() > 0L) {
                    knownTags.add(item.tag());
                }
            }
        }
        List<TransactionRow> transactions = runtime.data().recentTransactions(500).stream()
                .map(this::transactionRow).toList();
        return new AdminSnapshot(runtime.data().recoveryPercent(),
                Config.PLAYER_KILL_REWARD.get(), accounts.size(), total, stores.size(),
                chests.size() + warehouseRows.stream()
                        .mapToInt(row -> row.bindings().size()).sum(),
                accounts, stores, chests, warehouseRows, List.copyOf(knownTags), transactions);
    }

    private List<StoreRow> storeRows() {
        runtime.requireServerThread();
        return runtime.data().stores().stream()
                .sorted(Comparator.comparing(StoreDefinition::name, String.CASE_INSENSITIVE_ORDER))
                .map(store -> new StoreRow(store.id(), store.name(), store.type(), store.enabled(),
                        store.recoveryPercent().orElse(null), store.products().size(),
                        !store.bindings().isEmpty()))
                .toList();
    }

    private StoreDetail storeDetail(StoreDefinition store) {
        runtime.requireServerThread();
        int fallbackRecovery = runtime.data().recoveryPercent();
        int recovery = store.recoveryPercent().orElse(fallbackRecovery);
        List<ProductRow> products = store.products().stream().map(product -> {
            ItemStack stack = product.stack();
            ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
            return new ProductRow(product.id(), itemId == null ? "unknown:air" : itemId.toString(),
                    stack.getHoverName().getString(), stack, product.price(), product.stock(),
                    product.unlimited(), product.enabled(), product.sellPrice(recovery),
                    product.tag());
        }).toList();
        return new StoreDetail(store.id(), store.name(), store.type(), store.enabled(),
                store.recoveryPercent().orElse(null), products);
    }

    private List<CatalogItem> catalog() {
        runtime.requireServerThread();
        List<CatalogItem> result = new ArrayList<>();
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            ItemStack stack = new ItemStack(item);
            if (id == null || stack.isEmpty()) {
                continue;
            }
            result.add(new CatalogItem(id.toString(), stack.getHoverName().getString(), stack));
        }
        result.sort(Comparator.comparing(CatalogItem::id));
        return result;
    }

    private TransactionRow transactionRow(TransactionRecord record) {
        return new TransactionRow(record.timestamp(), record.actor(), record.target(),
                record.amount(), record.action(), record.detail());
    }

    private StoreDefinition requireStore(String id) {
        return runtime.data().store(id).orElseThrow(
                () -> new IllegalArgumentException("商店不存在：" + id));
    }

    private WarehouseChestDefinition requireWarehouse(String id) {
        return runtime.data().warehouseChest(id).orElseThrow(
                () -> new IllegalArgumentException("仓库不存在：" + id));
    }

    private void audit(String target, long amount, String action, String detail) {
        runtime.data().log("web-admin", target, amount, action, detail);
    }

    private static ActionResult ok(String location, String message) {
        return new ActionResult(location, true, message);
    }

    private void sendAsset(HttpExchange exchange, String path) throws IOException {
        String name = path.endsWith(".css") ? "admin.css" : "admin.js";
        String type = name.endsWith(".css") ? "text/css; charset=utf-8"
                : "text/javascript; charset=utf-8";
        try (InputStream stream = AdminWebServer.class.getResourceAsStream(
                "/assets/mineduty/web/" + name)) {
            if (stream == null) {
                sendText(exchange, 404, "Asset missing.");
                return;
            }
            send(exchange, 200, type, stream.readAllBytes());
        }
    }

    private <T> T onServer(ServerTask<T> task) {
        if (runtime.server().isSameThread()) {
            try {
                return task.run();
            } catch (Exception exception) {
                throw new AdminRequestException(exception);
            }
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        runtime.server().execute(() -> {
            try {
                future.complete(task.run());
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        });
        try {
            return future.get(15L, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AdminRequestException(exception);
        } catch (ExecutionException | TimeoutException exception) {
            Throwable cause = exception instanceof ExecutionException
                    ? exception.getCause() : exception;
            throw new AdminRequestException(cause);
        }
    }

    private Session sessionFor(HttpExchange exchange) {
        String cookies = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookies == null) {
            return null;
        }
        for (String cookie : cookies.split(";")) {
            String[] parts = cookie.trim().split("=", 2);
            if (parts.length != 2 || !parts[0].equals("mineduty_session")) {
                continue;
            }
            Session session = sessions.get(parts[1]);
            if (session == null) {
                return null;
            }
            if (session.expiresAt() < System.currentTimeMillis()) {
                sessions.remove(parts[1]);
                return null;
            }
            return session;
        }
        return null;
    }

    private boolean isLoopbackRequest(HttpExchange exchange) {
        InetAddress remote = exchange.getRemoteAddress().getAddress();
        if (remote == null || !remote.isLoopbackAddress()) {
            return false;
        }
        String host = exchange.getRequestHeaders().getFirst("Host");
        return ("127.0.0.1:" + actualPort).equalsIgnoreCase(host);
    }

    private boolean isSameOrigin(HttpExchange exchange, @Nullable String origin) {
        if (origin == null || origin.isBlank() || "null".equalsIgnoreCase(origin)) {
            // CSRF remains mandatory. Privacy-focused browsers sometimes omit Origin
            // for same-origin form submissions.
            return true;
        }
        try {
            URI originUri = URI.create(origin);
            String hostHeader = exchange.getRequestHeaders().getFirst("Host");
            if (originUri.getScheme() == null
                    || !"http".equalsIgnoreCase(originUri.getScheme())
                    || originUri.getHost() == null || hostHeader == null) {
                return false;
            }
            boolean loopback = "127.0.0.1".equals(originUri.getHost())
                    || "localhost".equalsIgnoreCase(originUri.getHost());
            int port = originUri.getPort() == -1 ? 80 : originUri.getPort();
            return loopback && port == actualPort
                    && hostHeader.equalsIgnoreCase("127.0.0.1:" + actualPort);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void addSecurityHeaders(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Security-Policy",
                "default-src 'none'; style-src 'self' 'unsafe-inline'; script-src 'self'; "
                        + "img-src 'self' data:; connect-src 'self'; form-action 'self'; "
                        + "base-uri 'none'; frame-ancestors 'none'");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Cross-Origin-Opener-Policy", "same-origin");
        headers.set("Cross-Origin-Resource-Policy", "same-origin");
        headers.set("Cache-Control", "no-store, max-age=0");
        headers.set("Pragma", "no-cache");
    }

    private static void sendHtml(HttpExchange exchange, String html) {
        send(exchange, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendText(HttpExchange exchange, int status, String text) {
        send(exchange, status, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String contentType, byte[] body) {
        try {
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(status, status == 204 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
        } catch (IOException exception) {
            MineDutyMod.LOGGER.debug("Admin response was closed early", exception);
        }
    }

    private static void redirect(HttpExchange exchange, String location) {
        try {
            exchange.getResponseHeaders().set("Location", location);
            exchange.sendResponseHeaders(303, -1);
        } catch (IOException exception) {
            MineDutyMod.LOGGER.debug("Admin redirect failed", exception);
        }
    }

    private static void redirectWithMessage(HttpExchange exchange, String location,
                                            @Nullable String notice, @Nullable String error) {
        String separator = location.contains("?") ? "&" : "?";
        String target = location;
        if (notice != null && !notice.isBlank()) {
            target += separator + "notice=" + encode(notice);
        }
        if (error != null && !error.isBlank()) {
            target += separator + "error=" + encode(error);
        }
        redirect(exchange, target);
    }

    private static Map<String, String> parseUrlEncoded(@Nullable String encoded) {
        Map<String, String> values = new LinkedHashMap<>();
        if (encoded == null || encoded.isEmpty()) {
            return values;
        }
        for (String pair : encoded.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 2
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
            values.putIfAbsent(key, value);
        }
        return values;
    }

    private static String requireId(@Nullable String raw) {
        String id = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{2,32}")) {
            throw new IllegalArgumentException("商店 ID 只能使用 2-32 位小写字母、数字、下划线或短横线");
        }
        return id;
    }

    private static String requireText(@Nullable String raw, int min, int max) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() < min || value.length() > max) {
            throw new IllegalArgumentException("文本长度必须在 " + min + "-" + max + " 个字符之间");
        }
        return value;
    }

    private static long parseLong(@Nullable String raw, long minimum) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("数字不能为空");
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value < minimum) {
                throw new IllegalArgumentException("数字不能小于 " + minimum);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("数字格式不正确");
        }
    }

    private static int parseInt(@Nullable String raw, int minimum, int maximum) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("数字不能为空");
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < minimum || value > maximum) {
                throw new IllegalArgumentException("数字超出允许范围");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("数字格式不正确");
        }
    }

    private static Integer optionalInt(@Nullable String raw, int minimum, int maximum) {
        return raw == null || raw.isBlank() ? null : parseInt(raw, minimum, maximum);
    }

    private static boolean has(Map<String, String> form, String key) {
        String value = form.get(key);
        return value != null && (value.isEmpty() || Boolean.parseBoolean(value) || "1".equals(value));
    }

    private static String fallbackPath(String path, Map<String, String> form) {
        if (path.startsWith("/products/")) {
            String store = form.getOrDefault("store", "");
            return store.isBlank() ? "/stores" : "/store?id=" + encode(store);
        }
        return switch (path) {
            case "/settings", "/stores/create" -> "/";
            case "/stores/update", "/stores/delete" ->
                    form.containsKey("id") ? "/store?id=" + encode(form.get("id")) : "/stores";
            case "/players/set" -> "/players";
            case "/chests/bind", "/chests/unbind" -> "/chests";
            case "/warehouse/create", "/warehouse/update", "/warehouse/delete",
                    "/warehouse/bind", "/warehouse/unbind", "/warehouse/deposit" -> "/warehouse";
            default -> "/";
        };
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof AdminRequestException && current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        if (message == null || message.isBlank()) {
            return "操作失败";
        }
        return message.length() > 240 ? message.substring(0, 240) : message;
    }

    private String randomToken(int bytes) {
        byte[] data = new byte[bytes];
        random.nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static long saturatedAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    private record Session(String csrf, long expiresAt) {
    }

    private record ActionResult(String location, boolean success, String message) {
        static ActionResult ok(String location, String message) {
            return new ActionResult(location, true, message);
        }
    }

    @FunctionalInterface
    private interface ServerTask<T> {
        T run() throws Exception;
    }

    private static final class AdminRequestException extends RuntimeException {
        private AdminRequestException(Throwable cause) {
            super(cause);
        }
    }
}
