package com.mineduty.web;

import com.mineduty.web.AdminSnapshot.AccountRow;
import com.mineduty.web.AdminSnapshot.CatalogItem;
import com.mineduty.web.AdminSnapshot.ChestRow;
import com.mineduty.web.AdminSnapshot.ProductRow;
import com.mineduty.web.AdminSnapshot.StoreDetail;
import com.mineduty.web.AdminSnapshot.StoreRow;
import com.mineduty.web.AdminSnapshot.TransactionRow;
import com.mineduty.web.AdminSnapshot.WarehouseRow;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class WebPageRenderer {
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private WebPageRenderer() {
    }

    public static String dashboard(AdminSnapshot snapshot, String csrf,
                                   String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("经济总览", "玩家账户、商店和实时交易状态"));
        body.append(notices(notice, error));
        body.append("<section class='grid stats'>");
        body.append(stat("玩家账户", Integer.toString(snapshot.accounts())));
        body.append(stat("流通 Coin", format(snapshot.totalCoins())));
        body.append(stat("商店数量", Integer.toString(snapshot.stores())));
        body.append(stat("仓库", Integer.toString(snapshot.warehouseRows().size())));
        body.append("</section>");
        body.append("<section class='section-grid'>");
        body.append("<div class='card card-pad'>");
        body.append("<h2>商店列表</h2>");
        if (snapshot.storeRows().isEmpty()) {
            body.append("<div class='empty'>还没有商店。右侧创建第一个商店。</div>");
        } else {
            body.append("<div class='store-grid'>");
            for (StoreRow store : snapshot.storeRows()) {
                body.append("<div class='store-card'>");
                body.append("<div class='store-card-head'><div><h3>")
                        .append(h(store.name())).append("</h3><span class='muted'>")
                        .append(h(store.type())).append("</span></div>")
                        .append(store.enabled() ? badge("营业中", "green") : badge("已停用", "red"))
                        .append("</div>");
                body.append("<div class='actions'>")
                        .append(badge(store.products() + " 件商品", "gold"))
                        .append(store.bound() ? badge("已绑定箱子", "green") : badge("未绑定", "red"))
                        .append("<a href='/store?id=").append(enc(store.id())).append("'>管理商品</a></div>");
                body.append("</div>");
            }
            body.append("</div>");
        }
        body.append("</div>");
        body.append("<aside class='grid'>");
        body.append("<section class='card card-pad'><h2>全局回收比例</h2>");
        body.append("<p class='muted'>未为单一商店设置比例时使用此值。商品回收价 = 购买价 × 比例。</p>");
        body.append(formStart("/settings", csrf));
        body.append("<div class='actions'><input class='tiny' type='number' min='0' max='100' name='recovery' value='")
                .append(snapshot.recoveryPercent()).append("' required><span class='muted'>%</span>")
                .append("<button type='submit'>实时保存</button></div>");
        body.append("</form></section>");
        body.append("<section class='card card-pad'><h2>创建商店</h2>");
        body.append(formStart("/stores/create", csrf));
        body.append("<div class='grid'>");
        body.append(field("ID", "<input name='id' pattern='[a-z0-9_-]{2,32}' maxlength='32' placeholder='weapons' required>"));
        body.append(field("显示名称", "<input name='name' maxlength='64' placeholder='武器补给站' required>"));
        body.append(field("类型", "<input name='type' maxlength='32' placeholder='武器 / 药品 / 服务' value='通用' required>"));
        body.append("</div><div class='actions mt-sm'><button type='submit'>创建商店</button></div></form></section>");
        body.append("<section class='card card-pad'><h3>运行说明</h3>")
                .append("<p class='muted'>击杀玩家奖励 <span class='coin'>").append(format(snapshot.killReward()))
                .append(" Coin</span>。商品必须设置仓库标签，购买后进入玩家仓库。</p>")
                .append("<div class='actions'><a href='/warehouse'>配置仓库</a>")
                .append("<a href='/chests'>管理箱子</a></div></section>");
        body.append("</aside></section>");
        body.append("<section class='card card-pad mt'><div class='page-head'><div><h2>最近交易</h2>")
                .append("<p class='muted'>最多保留 500 条交易与后台操作审计记录。</p></div><a href='/logs'>查看全部</a></div>")
                .append(transactionTable(snapshot.transactions(), 12)).append("</section>");
        return layout("总览", "dashboard", body.toString());
    }

    public static String players(AdminSnapshot snapshot, String csrf, String q,
                                 String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("玩家账户", "修改离线或在线玩家的 Coin 余额"));
        body.append(notices(notice, error));
        body.append("<section class='section-grid'>");
        body.append("<div class='card card-pad'><form method='get' action='/players' class='toolbar'>")
                .append("<input class='search' name='q' value='").append(h(q))
                .append("' placeholder='按玩家名或 UUID 搜索'><button class='secondary' type='submit'>搜索</button></form>");
        body.append("<div class='table-wrap'><table><thead><tr><th>玩家</th><th>状态</th><th>余额</th><th>仓库</th><th>设置余额</th></tr></thead><tbody>");
        String needle = q == null ? "" : q.toLowerCase(Locale.ROOT);
        boolean any = false;
        for (AccountRow account : snapshot.accountRows()) {
            if (!needle.isBlank()
                    && !account.name().toLowerCase(Locale.ROOT).contains(needle)
                    && !account.id().toString().contains(needle)) {
                continue;
            }
            any = true;
            body.append("<tr><td><strong>").append(h(account.name())).append("</strong><div class='mono muted' title='")
                    .append(account.id()).append("'>").append(shortUuid(account.id().toString()))
                    .append("</div></td><td>")
                    .append(account.online() ? badge("在线", "green") : badge("离线", ""))
                    .append("</td><td class='coin'>").append(format(account.coins())).append("</td><td>")
                    .append(account.warehouseKinds()).append(" 种 / ")
                    .append(format(account.warehouseItems())).append(" 件");
            if (account.online()) {
                body.append(formStart("/warehouse/deposit", csrf, "actions"));
                body.append("<input type='hidden' name='uuid' value='").append(account.id()).append("'>")
                        .append("<input class='tiny' name='tag' value='背包回收' required>")
                        .append("<button class='secondary' type='submit'>强制回收背包</button></form>");
            }
            body.append("</td><td>");
            body.append(formStart("/players/set", csrf, "actions"));
            body.append("<input type='hidden' name='uuid' value='").append(account.id()).append("'>")
                    .append("<input type='hidden' name='name' value='").append(h(account.name())).append("'>")
                    .append("<input class='tiny' type='number' min='0' name='balance' value='")
                    .append(account.coins()).append("' required><button type='submit'>保存</button>");
            body.append("</form></td></tr>");
        }
        if (!any) {
            body.append("<tr><td colspan='5' class='empty'>没有匹配的账户。</td></tr>");
        }
        body.append("</tbody></table></div></div>");
        body.append("<aside class='grid'><section class='card card-pad'><h2>新增/覆盖账户</h2>");
        body.append("<p class='muted'>已知离线玩家 UUID 时可直接建立账户并设置余额。</p>");
        body.append(formStart("/players/set", csrf));
        body.append("<div class='grid'>")
                .append(field("玩家名", "<input name='name' maxlength='32' placeholder='Steve' required>"))
                .append(field("UUID", "<input name='uuid' placeholder='xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx' required>"))
                .append(field("初始余额", "<input name='balance' type='number' min='0' value='0' required>"))
                .append("</div><div class='actions mt-sm'><button type='submit'>建立账户</button></div></form>")
                .append("</section><section class='card card-pad'><h3>API 提示</h3><p class='muted'>其他模组可在服务端线程调用 ")
                .append("<span class='mono'>MineDutyAPI.addCoins(...)</span>，")
                .append("或调用 <span class='mono'>MineDutyAPI.depositInventory(...)</span> 强制回收背包。</p></section></aside>");
        body.append("</section>");
        return layout("玩家账户", "players", body.toString());
    }

    public static String stores(AdminSnapshot snapshot, String csrf,
                                String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("商店配置", "管理每家商店的名称、类型、回收比例和绑定状态"));
        body.append(notices(notice, error));
        body.append("<section class='card card-pad'><div class='table-wrap'><table><thead><tr>")
                .append("<th>商店</th><th>类型</th><th>商品</th><th>回收</th><th>箱子</th><th>状态</th><th></th>")
                .append("</tr></thead><tbody>");
        if (snapshot.storeRows().isEmpty()) {
            body.append("<tr><td colspan='7' class='empty'>还没有商店。</td></tr>");
        }
        for (StoreRow store : snapshot.storeRows()) {
            body.append("<tr><td><strong>").append(h(store.name())).append("</strong><div class='mono muted'>")
                    .append(h(store.id())).append("</div></td><td>").append(badge(store.type(), ""))
                    .append("</td><td>").append(store.products()).append("</td><td>")
                    .append(store.recovery() == null ? "全局 " + snapshot.recoveryPercent() + "%"
                            : store.recovery() + "%").append("</td><td>")
                    .append(store.bound() ? badge("已绑定", "green") : badge("未绑定", "red"))
                    .append("</td><td>").append(store.enabled() ? badge("营业中", "green") : badge("停用", "red"))
                    .append("</td><td><a href='/store?id=").append(enc(store.id())).append("'>打开 →</a></td></tr>");
        }
        body.append("</tbody></table></div></section>");
        return layout("商店配置", "stores", body.toString());
    }

    public static String storeDetail(StoreDetail store, int globalRecovery, String csrf,
                                     String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead(store.name(), "商店 ID: " + store.id()));
        body.append(notices(notice, error));
        body.append("<section class='section-grid'>");
        body.append("<div class='card card-pad'><div class='page-head'><div><h2>商品</h2>")
                .append("<p class='muted'>").append(store.products().size())
                .append(" 件商品。所有注册物品都可通过下方 ID 或全物品清单添加。</p></div>")
                .append("<a href='/items?store=").append(enc(store.id())).append("'>从全物品清单添加</a></div>");
        if (store.products().isEmpty()) {
            body.append("<div class='empty'>该商店暂无商品。</div>");
        } else {
            body.append("<div class='item-list'>");
            for (ProductRow product : store.products()) {
                body.append(productRow(store.id(), product, csrf));
            }
            body.append("</div>");
        }
        body.append("<details><summary>按物品 ID 添加商品</summary>");
        body.append(formStart("/products/add", csrf));
        body.append("<input type='hidden' name='store' value='").append(h(store.id())).append("'>");
        body.append("<div class='form-grid mt-sm'>")
                .append(field("物品 ID", "<input name='item' placeholder='minecraft:diamond' required>"))
                .append(field("显示名（留空使用物品原名）", "<input name='display_name' maxlength='64' placeholder='钻石'>"))
                .append(field("购买价", "<input name='price' type='number' min='0' value='100' required>"))
                .append(field("初始库存", "<input name='stock' type='number' min='0' value='0' required>"))
                .append(field("仓库标签", "<input name='tag' list='loadout-tags' maxlength='32' value='通用' required>"))
                .append("<label class='wide'><input type='checkbox' name='unlimited' value='1' checked> 无限库存</label>")
                .append("</div><div class='actions mt-sm'><button type='submit'>添加商品</button></div></form></details>");
        body.append("</div>");
        body.append("<aside class='grid'>");
        body.append("<section class='card card-pad'><h2>商店设置</h2>");
        body.append(formStart("/stores/update", csrf));
        body.append("<input type='hidden' name='id' value='").append(h(store.id())).append("'>");
        body.append("<div class='grid'>")
                .append(field("显示名称", "<input name='name' maxlength='64' value='" + h(store.name()) + "' required>"))
                .append(field("类型", "<input name='type' maxlength='32' value='" + h(store.type()) + "' required>"))
                .append(field("回收比例（留空使用全局 " + globalRecovery + "%）",
                        "<input name='recovery' type='number' min='0' max='100' value='"
                                + (store.recovery() == null ? "" : store.recovery()) + "' placeholder='全局'>"))
                .append("<label><input type='checkbox' name='enabled' value='1'")
                .append(store.enabled() ? " checked" : "").append("> 开放商店</label>")
                .append("</div><div class='actions mt-sm'><button type='submit'>保存并实时推送</button></div></form>");
        body.append("<details><summary>删除商店</summary>");
        body.append(formStart("/stores/delete", csrf));
        body.append("<input type='hidden' name='id' value='").append(h(store.id())).append("'>")
                .append("<p class='muted'>会同时解绑箱子、移除名称悬浮文本和所有商品。此操作不可撤销。</p>")
                .append("<button class='danger' type='submit' data-confirm='确认删除商店“")
                .append(h(store.name())).append("”及其全部商品？'>删除商店</button></form></details>");
        body.append("</section>");
        body.append("<section class='card card-pad'><h3>游戏内操作</h3>")
                .append("<p class='muted'>准星对准箱子后执行：</p><div class='code-box mono'>/md_store bind ")
                .append(h(store.id())).append("</div><p class='muted'>未绑定箱子时，也可在“商店箱子”页输入坐标完成绑定。</p>")
                .append("<div class='actions'><a href='/chests'>前往箱子页</a></div></section>");
        body.append("</aside></section>");
        return layout(store.name(), "stores", body.toString());
    }

    public static String items(List<CatalogItem> allItems, List<StoreRow> stores,
                               String targetStore, String q, int page, int pageSize,
                               String csrf, String notice, String error) {
        String needle = q == null ? "" : q.toLowerCase(Locale.ROOT);
        List<CatalogItem> filtered = allItems.stream().filter(item ->
                        needle.isBlank() || item.id().toLowerCase(Locale.ROOT).contains(needle)
                                || item.name().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        int pageCount = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(pageCount - 1, page));
        int from = safePage * pageSize;
        int to = Math.min(filtered.size(), from + pageSize);

        StringBuilder body = new StringBuilder();
        body.append(pageHead("全物品清单", "按物品名称搜索，也可以用注册 ID 精确定位"));
        body.append(notices(notice, error));
        body.append("<div class='info-strip'><span><strong>").append(format(allItems.size()))
                .append("</strong> 件已注册物品</span><span>贴图读取自当前客户端资源包与模组资源</span></div>");
        body.append("<form method='get' action='/items' class='toolbar'>")
                .append("<input type='hidden' name='store' value='").append(h(targetStore == null ? "" : targetStore)).append("'>")
                .append("<input class='search' name='q' value='").append(h(q))
                .append("' placeholder='按物品名称搜索，例如：钻石、步枪、钢铁；也可输入物品 ID'><button class='secondary' type='submit'>搜索</button>")
                .append("<span class='pill'>").append(format(filtered.size())).append(" 件物品</span></form>");
        body.append("<section class='card card-pad'><div class='item-list'>");
        if (filtered.isEmpty()) {
            body.append("<div class='empty'>没有匹配的物品。</div>");
        }
        for (int index = from; index < to; index++) {
            CatalogItem item = filtered.get(index);
            body.append("<div class='item-row'><img class='item-icon' loading='lazy' alt='' src='/api/icon?item=")
                    .append(enc(item.id())).append("'><div><strong>").append(h(item.name()))
                    .append("</strong><div class='item-id'>").append(h(item.id())).append("</div></div>");
            if (stores.isEmpty()) {
                body.append("<span class='muted'>先创建商店</span>");
            } else {
                body.append(formStart("/products/add", csrf, "inline-form"));
                body.append("<select class='small' name='store' required>");
                for (StoreRow store : stores) {
                    body.append("<option value='").append(h(store.id())).append("'")
                            .append(store.id().equals(targetStore) ? " selected" : "").append(">")
                            .append(h(store.name())).append("</option>");
                }
                body.append("</select><input type='hidden' name='item' value='").append(h(item.id())).append("'>")
                        .append("<label>价</label><input class='tiny' name='price' type='number' min='0' value='100' required>")
                        .append("<label><input type='checkbox' name='unlimited' value='1' checked>无限</label>")
                        .append("<input class='tiny' name='stock' type='number' min='0' value='0' required>")
                        .append("<input class='small tag-input' name='tag' list='loadout-tags' maxlength='32' value='通用' required>")
                        .append("<button type='submit'>添加</button></form>");
            }
            body.append("</div>");
        }
        body.append("</div>");
        body.append(pagination("/items", safePage, pageCount, targetStore, q));
        body.append("</section>");
        return layout("全物品清单", "items", body.toString());
    }

    public static String chests(AdminSnapshot snapshot, String csrf,
                                String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("箱子", "商品商店与标签仓库分别配置、分别展示"));
        body.append(notices(notice, error));
        body.append("<section class='card card-pad'><h2>商品商店箱子</h2>");
        if (snapshot.chestRows().isEmpty()) {
            body.append("<div class='empty'>尚未绑定箱子。可在游戏内对准箱子执行 <span class='mono'>/md_store bind &lt;商店ID&gt;</span>，或在下方按坐标绑定。</div>");
        } else {
            body.append("<div class='table-wrap'><table><thead><tr><th>商店</th><th>维度</th><th>坐标</th><th>复制命令</th><th></th></tr></thead><tbody>");
            for (ChestRow chest : snapshot.chestRows()) {
                String tp = "/execute in " + chest.dimension() + " run tp @s " + chest.x() + " " +
                        (chest.y() + 1) + " " + chest.z();
                body.append("<tr><td><a href='/store?id=").append(enc(chest.storeId())).append("'>")
                        .append(h(chest.storeName())).append("</a><div class='muted'>").append(h(chest.storeType()))
                        .append("</div></td><td class='mono'>").append(h(chest.dimension())).append("</td><td class='mono'>")
                        .append(chest.x()).append(" ").append(chest.y()).append(" ").append(chest.z())
                        .append("</td><td><input class='mono coord-input' readonly value='")
                        .append(h(tp)).append("'></td><td>");
                body.append(formStart("/chests/unbind", csrf, "actions"));
                body.append("<input type='hidden' name='id' value='").append(h(chest.storeId())).append("'>")
                        .append("<input type='hidden' name='dimension' value='").append(h(chest.dimension())).append("'>")
                        .append("<input type='hidden' name='x' value='").append(chest.x()).append("'>")
                        .append("<input type='hidden' name='y' value='").append(chest.y()).append("'>")
                        .append("<input type='hidden' name='z' value='").append(chest.z()).append("'>")
                        .append("<button class='danger secondary' type='submit' data-confirm='确认解绑这个箱子？'>解绑</button></form>");
                body.append("</td></tr>");
            }
            body.append("</tbody></table></div>");
        }
        body.append("</section>");
        if (!snapshot.warehouseRows().isEmpty()) {
            body.append("<section class='card card-pad mt'><h2>标签仓库箱子</h2>")
                    .append("<div class='table-wrap'><table><thead><tr><th>仓库</th>")
                    .append("<th>允许标签</th><th>维度</th><th>坐标</th><th>状态</th></tr></thead><tbody>");
            for (WarehouseRow chest : snapshot.warehouseRows()) {
                if (chest.bindings().isEmpty()) {
                    body.append("<tr><td><a href='/warehouse'>").append(h(chest.name()))
                            .append("</a></td><td>").append(chest.tags().stream()
                                    .map(WebPageRenderer::badgeTag).reduce((left, right) ->
                                            left + " " + right).orElse(""))
                            .append("</td><td colspan='2' class='muted'>尚未绑定箱子</td><td>")
                            .append(chest.enabled() ? badge("启用", "green")
                                    : badge("停用", "red")).append("</td></tr>");
                } else {
                    for (AdminSnapshot.BindingRow binding : chest.bindings()) {
                        body.append("<tr><td><a href='/warehouse'>").append(h(chest.name()))
                                .append("</a></td><td>").append(chest.tags().stream()
                                        .map(WebPageRenderer::badgeTag).reduce((left, right) ->
                                                left + " " + right).orElse(""))
                                .append("</td><td class='mono'>").append(h(binding.dimension()))
                                .append("</td><td class='mono'>").append(binding.x()).append(" ")
                                .append(binding.y()).append(" ").append(binding.z())
                                .append("</td><td>").append(chest.enabled()
                                        ? badge("启用", "green") : badge("停用", "red"))
                                .append("</td></tr>");
                    }
                }
            }
            body.append("</tbody></table></div></section>");
        }
        List<StoreRow> allStores = snapshot.storeRows();
        body.append("<section class='card card-pad mt'><h2>为商店追加箱子</h2>")
                .append("<p class='muted'>同一商店可绑定多个箱子。目标区块必须已加载，且方块必须是容器。</p>");
        if (allStores.isEmpty()) {
            body.append("<div class='notice info'>请先创建商店。</div>");
        }
        for (StoreRow store : allStores) {
            body.append("<details><summary>").append(h(store.name())).append(" <span class='muted'>(")
                    .append(h(store.id())).append(")</span></summary>");
            body.append(formStart("/chests/bind", csrf));
            body.append("<input type='hidden' name='id' value='").append(h(store.id())).append("'>");
            body.append("<div class='form-grid mt-sm'>")
                    .append(field("维度", "<input name='dimension' value='minecraft:overworld' required>"))
                    .append(field("X", "<input name='x' type='number' required>"))
                    .append(field("Y", "<input name='y' type='number' required>"))
                    .append(field("Z", "<input name='z' type='number' required>"))
                    .append("</div><div class='actions mt-sm'><button type='submit'>验证并绑定</button></div></form></details>");
        }
        body.append("</section>");
        return layout("箱子管理", "chests", body.toString());
    }

    public static String warehouses(AdminSnapshot snapshot, String csrf,
                                    String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("标签仓库", "购买物品按标签进入仓库；取物箱只能取出允许标签的物品"));
        body.append(notices(notice, error));
        body.append("<section class='section-grid'>");
        body.append("<div class='card card-pad'><h2>仓库列表</h2>");
        if (snapshot.warehouseRows().isEmpty()) {
            body.append("<div class='empty'>还没有仓库。右侧创建第一个。</div>");
        } else {
            body.append("<div class='item-list'>");
            for (WarehouseRow chest : snapshot.warehouseRows()) {
                body.append("<div class='item-row warehouse-row'>");
                body.append("<div class='warehouse-mark'>仓</div><div>")
                        .append("<strong>").append(h(chest.name())).append("</strong>")
                        .append("<div class='actions'>");
                for (String tag : chest.tags()) {
                    body.append(badgeTag(tag));
                }
                body.append("</div><div class='item-id'>出生点 / 商店 / 装备等任意标签</div></div>");
                body.append("<div class='actions'>");
                body.append(formStart("/warehouse/update", csrf, "inline-form"));
                body.append("<input type='hidden' name='id' value='").append(h(chest.id())).append("'>")
                        .append("<input class='small' name='name' maxlength='64' value='")
                        .append(h(chest.name())).append("' required>")
                        .append("<input id='warehouse-tags-").append(h(chest.id()))
                        .append("' class='small tags-input' name='tags' maxlength='160' value='")
                        .append(h(String.join(",", chest.tags()))).append("' required>")
                        .append("<label><input type='checkbox' name='enabled' value='1'")
                        .append(chest.enabled() ? " checked" : "").append(">启用</label>")
                        .append("<button type='submit'>保存</button><div class='tag-cloud tag-cloud-inline'>");
                for (String availableTag : snapshot.knownTags()) {
                    body.append("<button type='button' class='badge tag tag-button' data-tag-input='warehouse-tags-")
                            .append(h(chest.id())).append("' data-tag-value='")
                            .append(h(availableTag)).append("'>")
                            .append(h(availableTag)).append("</button>");
                }
                body.append("</div></form>");
                for (AdminSnapshot.BindingRow binding : chest.bindings()) {
                    body.append(formStart("/warehouse/unbind", csrf, "actions"));
                    body.append("<input type='hidden' name='id' value='").append(h(chest.id())).append("'>")
                            .append("<input type='hidden' name='dimension' value='")
                            .append(h(binding.dimension())).append("'>")
                            .append("<input type='hidden' name='x' value='").append(binding.x()).append("'>")
                            .append("<input type='hidden' name='y' value='").append(binding.y()).append("'>")
                            .append("<input type='hidden' name='z' value='").append(binding.z()).append("'>")
                            .append("<button class='secondary' type='submit'>解绑 ")
                            .append(binding.x()).append(" ").append(binding.y()).append(" ")
                            .append(binding.z()).append("</button></form>");
                }
                body.append("</div></div>");
                body.append(formStart("/warehouse/bind", csrf));
                body.append("<input type='hidden' name='id' value='").append(h(chest.id())).append("'>");
                body.append("<div class='form-grid mt-sm'>")
                        .append(field("追加箱子维度", "<input name='dimension' value='minecraft:overworld' required>"))
                        .append(field("X", "<input name='x' type='number' required>"))
                        .append(field("Y", "<input name='y' type='number' required>"))
                        .append(field("Z", "<input name='z' type='number' required>"))
                        .append("</div><div class='actions mt-sm'><button type='submit'>追加绑定箱子</button>")
                        .append("</div></form>");
                body.append(formStart("/warehouse/delete", csrf, "actions mt-sm"));
                body.append("<input type='hidden' name='id' value='").append(h(chest.id())).append("'>")
                        .append("<button class='danger secondary' type='submit' data-confirm='确认删除此仓库？'>删除</button></form>");
            }
            body.append("</div>");
        }
        body.append("</div>");
        body.append("<aside class='grid'><section class='card card-pad'><h2>创建仓库</h2>");
        body.append(formStart("/warehouse/create", csrf));
        body.append("<div class='grid'>")
                .append(field("ID", "<input name='id' pattern='[a-z0-9_-]{2,32}' placeholder='weapon-storage' required>"))
                .append(field("显示名称", "<input name='name' maxlength='64' placeholder='武器装备仓库' required>"))
                .append(field("允许标签（逗号分隔）",
                        "<input id='warehouse-create-tags' name='tags' maxlength='160' value='武器,弹药' required>"))
                .append("</div><div class='actions mt-sm'><button type='submit'>创建仓库</button></div></form>");
        body.append("</section><section class='card card-pad'><h3>已有标签</h3>")
                .append("<p class='muted'>点击标签可追加到仓库标签输入框。</p><div class='tag-cloud'>");
        for (String tag : snapshot.knownTags()) {
            body.append("<button type='button' class='badge tag tag-button' data-tag-input='warehouse-create-tags' data-tag-value='")
                    .append(h(tag)).append("'>").append(h(tag)).append("</button>");
        }
        body.append("</div></section><section class='card card-pad'><h3>规则</h3>")
                .append("<p class='muted'>商品标签决定购买后进入哪个仓库分区。取物箱只有配置了对应标签，玩家才能取出该分区物品。</p>")
                .append("<div class='code-box mono'>/md_store deposit @s 背包回收</div>")
                .append("<p class='muted mt-sm'>该命令会清空在线玩家全部背包、装备和副手，并存入指定标签。</p>")
                .append("</section></aside></section>");
        return layout("标签仓库", "warehouse", body.toString());
    }

    public static String logs(AdminSnapshot snapshot, String notice, String error) {
        StringBuilder body = new StringBuilder();
        body.append(pageHead("交易与审计", "最近的购买、回收、击杀奖励、余额修改和商店配置操作"));
        body.append(notices(notice, error));
        body.append("<section class='card card-pad'>")
                .append(transactionTable(snapshot.transactions(), 500)).append("</section>");
        return layout("交易与审计", "logs", body.toString());
    }

    private static String productRow(String storeId, ProductRow product, String csrf) {
        StringBuilder row = new StringBuilder();
        row.append("<div class='item-row'><img class='item-icon' loading='lazy' alt='' src='/api/icon?item=")
                .append(enc(product.itemId())).append("'><div><strong>").append(h(product.name()))
                .append("</strong><div class='item-id'>").append(h(product.itemId()))
                .append("</div><div class='muted'>回收 ").append(format(product.sellPrice()))
                .append(" Coin</div><div class='actions'>").append(badgeTag(product.tag()))
                .append("</div></div>");
        row.append(formStart("/products/update", csrf, "inline-form"));
        row.append("<input type='hidden' name='store' value='").append(h(storeId)).append("'>")
                .append("<input type='hidden' name='product' value='").append(h(product.id())).append("'>")
                .append("<label>价</label><input class='tiny' name='price' type='number' min='0' value='")
                .append(product.price()).append("' required><label>库存</label>")
                .append("<input class='tiny' name='stock' type='number' min='0' value='")
                .append(Math.max(0L, product.stock())).append("'")
                .append(product.unlimited() ? " disabled" : "").append(">")
                .append("<label><input type='checkbox' name='unlimited' value='1'")
                .append(product.unlimited() ? " checked" : "").append(">不限</label>")
                .append("<label><input type='checkbox' name='enabled' value='1'")
                .append(product.enabled() ? " checked" : "").append(">上架</label>")
                .append("<input class='small tag-input' name='tag' list='loadout-tags' maxlength='32' value='")
                .append(h(product.tag())).append("' required>")
                .append("<button type='submit'>保存</button></form>");
        row.append(formStart("/products/remove", csrf, "actions"));
        row.append("<input type='hidden' name='store' value='").append(h(storeId)).append("'>")
                .append("<input type='hidden' name='product' value='").append(h(product.id())).append("'>")
                .append("<button class='danger secondary' type='submit' data-confirm='确认移除商品“")
                .append(h(product.name())).append("”？'>移除</button></form>");
        row.append("</div>");
        return row.toString();
    }

    private static String transactionTable(List<TransactionRow> transactions, int limit) {
        if (transactions.isEmpty()) {
            return "<div class='empty'>暂无记录。</div>";
        }
        StringBuilder table = new StringBuilder();
        table.append("<div class='table-wrap'><table><thead><tr><th>时间</th><th>操作者</th><th>对象</th><th>金额</th><th>动作</th><th>详情</th></tr></thead><tbody>");
        transactions.stream().limit(limit).forEach(tx -> {
            table.append("<tr><td class='mono muted'>")
                    .append(TIME_FORMAT.format(Instant.ofEpochMilli(tx.timestamp()))).append("</td><td>")
                    .append(h(tx.actor())).append("</td><td>").append(h(tx.target())).append("</td><td class='coin'>")
                    .append(tx.amount() > 0 ? "+" : "").append(format(tx.amount())).append("</td><td>")
                    .append(badge(h(tx.action()), actionClass(tx.action()))).append("</td><td>")
                    .append(h(tx.detail())).append("</td></tr>");
        });
        table.append("</tbody></table></div>");
        return table.toString();
    }

    private static String actionClass(String action) {
        return switch (action) {
            case "buy", "sell", "kill_reward" -> "gold";
            case "player_balance" -> "green";
            case "store_create", "store_update", "product_add", "product_update" ->
                    "green";
            default -> "";
        };
    }

    private static String pagination(String path, int page, int pageCount,
                                     String store, String q) {
        if (pageCount <= 1) {
            return "";
        }
        StringBuilder html = new StringBuilder("<div class='pagination'>");
        if (page > 0) {
            html.append("<a href='").append(pathQuery(path, page - 1, store, q)).append("'>上一页</a>");
        }
        int start = Math.max(0, page - 4);
        int end = Math.min(pageCount, page + 5);
        for (int index = start; index < end; index++) {
            if (index == page) {
                html.append("<span class='current'>").append(index + 1).append("</span>");
            } else {
                html.append("<a href='").append(pathQuery(path, index, store, q)).append("'>")
                        .append(index + 1).append("</a>");
            }
        }
        if (page + 1 < pageCount) {
            html.append("<a href='").append(pathQuery(path, page + 1, store, q)).append("'>下一页</a>");
        }
        return html.append("</div>").toString();
    }

    private static String pathQuery(String path, int page, String store, String q) {
        return path + "?page=" + page + "&store=" + enc(store == null ? "" : store)
                + "&q=" + enc(q == null ? "" : q);
    }

    private static String pageHead(String title, String subtitle) {
        return "<div class='page-head'><div><h1>" + h(title) + "</h1><p class='subtitle'>"
                + h(subtitle) + "</p></div><span class='pill'>LOCAL · 127.0.0.1</span></div>";
    }

    private static String notices(String notice, String error) {
        StringBuilder html = new StringBuilder();
        if (notice != null && !notice.isBlank()) {
            html.append("<div class='notice'>").append(h(notice)).append("</div>");
        }
        if (error != null && !error.isBlank()) {
            html.append("<div class='notice error'>").append(h(error)).append("</div>");
        }
        return html.toString();
    }

    private static String stat(String label, String value) {
        return "<div class='card stat'><div class='stat-label'>" + h(label)
                + "</div><div class='stat-value'>" + h(value) + "</div></div>";
    }

    private static String field(String label, String control) {
        return "<div class='field'><label>" + h(label) + "</label>" + control + "</div>";
    }

    private static String badge(String text, String style) {
        return "<span class='badge " + style + "'>" + h(text) + "</span>";
    }

    private static String badgeTag(String tag) {
        return "<span class='badge tag'>" + h(tag) + "</span>";
    }

    private static String formStart(String action, String csrf) {
        return formStart(action, csrf, null);
    }

    private static String formStart(String action, String csrf, String className) {
        return "<form method='post' action='" + action + "'"
                + (className == null ? "" : " class='" + className + "'")
                + " data-unlimited-toggle><input type='hidden' name='csrf' value='"
                + h(csrf) + "'>";
    }

    private static String layout(String title, String active, String body) {
        String nav = navLink("/", "总览", "dashboard", active)
                + navLink("/players", "玩家账户", "players", active)
                + navLink("/stores", "商店配置", "stores", active)
                + navLink("/items", "全物品清单", "items", active)
                + navLink("/warehouse", "标签仓库", "warehouse", active)
                + navLink("/chests", "箱子管理", "chests", active)
                + navLink("/logs", "交易与审计", "logs", active);
        return "<!doctype html><html lang='zh-CN'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>" + h(title) + " · MineDuty</title>"
                + "<link rel='stylesheet' href='/assets/admin.css'>"
                + "<script src='/assets/admin.js' defer></script></head><body>"
                + "<datalist id='loadout-tags'><option value='主武器'><option value='副武器'>"
                + "<option value='投掷物'><option value='通用'></datalist>"
                + "<div class='layout'><aside class='sidebar'><div class='brand'>"
                + "<div class='brand-icon'>C</div><div><strong>MineDuty</strong>"
                + "<small>经济管理控制台</small></div></div><nav class='nav'>" + nav + "</nav>"
                + "<div class='sidebar-foot'>仅绑定 127.0.0.1<br>一次性入口 · CSRF 已启用</div>"
                + "</aside><main class='main'>" + body + "</main></div></body></html>";
    }

    private static String navLink(String href, String label, String id, String active) {
        return "<a class='" + (id.equals(active) ? "active" : "") + "' href='" + href + "'>"
                + label + "</a>";
    }

    private static String shortUuid(String uuid) {
        return uuid.length() > 13 ? uuid.substring(0, 8) + "…" + uuid.substring(uuid.length() - 4) : uuid;
    }

    private static String format(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String h(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
