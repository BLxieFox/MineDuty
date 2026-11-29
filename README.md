# MineDuty Shop

MineDuty 是一个 Minecraft 1.20.1 / Forge 经济与箱子商店模组。客户端和服务端都必须安装。

## 功能

- 虚拟货币名为 **Coin**，账户和商店数据保存在世界存档中。
- 击杀另一名玩家默认奖励 `100 Coin`，数量可在 `config/mineduty-common.toml` 中修改。
- 支持多个商店、各自独立的名称、类型、回收比例和商品价格。
- 每件商品都有仓库标签；购买后不会进入背包，而是进入玩家仓库对应标签。
- 玩家 Tab 列表会直接显示当前 Coin 余额。
- 商店绑定到箱子或其他容器方块，箱子上方显示商店名称；同一商店可绑定多个箱子。
- 商店使用原版箱子材质，每页 48 件商品；右侧一列为翻页按钮。
- 可创建多个“标签仓库”，每个仓库支持多个标签和多个箱子，只能取出允许标签的物品。
- 左键购买 1 件、右键按比例回收 1 件；按住 Shift 一次交易 16 件。
- 商店回收会统计背包与仓库中的同 NBT 物品，背包不足时自动从仓库扣除。
- 商品悬浮提示会显示玩家背包、装备栏、副手与仓库中的合计持有数量。
- 购买、出售、取物和仓库转入均有原版音效反馈。
- 商品支持所有已注册物品，包括 TaCZ 等模组物品，并保留注册物品的 NBT。
- Web 面板可管理玩家余额、全局/商店回收比例、商品标签、价格、库存、商店和箱子。
- Web 面板可创建和配置仓库、标签、显示名称、启用状态和绑定坐标。
- 面板修改会实时推送到正在查看商店的玩家。
- Web 面板有独立的“商店箱子”页，以及带模型贴图的全物品清单页。

## 游戏内使用

需要管理员权限（权限等级 2）：

```text
/md_store
/md_store create <商店ID> <显示名称>
/md_store add <商店ID> <价格> [库存]
/md_store update <商店ID> <价格> <库存> <标签>
/md_store bind <商店ID>
/md_store unbind <商店ID>
/md_store unbindall <商店ID>
/md_store wcreate <ID> <标签列表> <显示名称>
/md_store wbind <仓库ID>
/md_store wunbind <仓库ID>
/md_store wunbindall <仓库ID>
/md_store deposit
/md_store deposit <玩家> [标签]
/md_store chests
/md_store help
```

首次配置建议：

1. 执行 `/md_store`，浏览器打开本机管理面板。
2. 在面板中创建商店并设置名称与类型。
3. 将物品拿在主手，执行 `/md_store add <商店ID> <价格> [库存]`；省略库存表示无限。
4. 准星对准箱子，执行 `/md_store bind <商店ID>`。
5. 玩家右键箱子打开商店；潜行右键仍打开原版箱子界面。
6. 在后台“标签仓库”页创建仓库，填写允许标签并绑定另一只箱子。
7. 玩家购买商品后进入对应标签仓库，再到允许该标签的仓库中取回背包。

`bind`、`wbind` 每次都增加一个准星所指箱子，重复执行可给同一商店或仓库绑定多个箱子。`unbind`/`wunbind` 只解绑当前准星所指箱子；`unbindall`/`wunbindall` 会清空该商店或仓库的全部箱子绑定。

## 武器配置

玩家运行 `/md_loadout` 打开武器配置。界面使用原版箱子样式，每位玩家固定保存 5 套配置：

- 配置 1 是默认配置。
- 左键点击配置：立即应用并设为当前配置。
- 右键点击配置：进入编辑器。
- 编辑器右侧依次为“主武器、副武器、投掷物”三个分类按钮。
- 左键分类：显示该分类的物品列表；右键分类：清空该槽位。
- 翻页和选择物品后立即写入存档，不需要额外保存。
- 玩家登录和重生时会应用当前选中的配置。

后台把商品标签设置为 `主武器`、`副武器`、`投掷物`，该商品就会进入对应分类的物品选择列表。也兼容 `primary`、`secondary`、`throwable` 等英文别名。配置发放的武器带有独立 NBT 标记，重复应用只会替换旧配置武器，不会清除玩家其它物品。

数值含义：

- 价格可以为 `0` 或任意非负整数。
- 有限库存可以为 `0`，表示售罄；勾选“无限”则库存不设上限。
- 回收价 = `floor(购买价 × 回收比例 ÷ 100)`。
- 单次交易最多 64 件，避免误操作和网络包滥用。
- 强制回收背包时，快捷栏、主背包、装备栏和副手会全部存入指定标签。

## 本地管理面板安全

面板不是公网后台，服务端代码硬编码绑定到 `127.0.0.1`，无法通过服务器网卡访问。安全措施包括：

- `/md_store` 每次签发一个 3 分钟有效、一次性的随机入口令牌。
- 入口令牌兑换为 HttpOnly、SameSite=Strict 的随机会话 Cookie。
- POST 请求验证会话 CSRF 令牌、Origin、Sec-Fetch-Site 和 `127.0.0.1` Host。
- 严格 CSP、禁止 iframe、`nosniff`、no-referrer 和禁用缓存。
- 后台修改均通过 Minecraft 主线程执行，记录到最多 500 条审计日志。
- 商品购买/回收会在服务端重新验证商店绑定、距离、库存、余额和数量。

不要在反向代理、端口转发或第三方网页中暴露该面板。它按设计只允许运行服务端的那台机器访问，所以 `/md_store` 的链接在远程服务器上只适用于服务器本机浏览器。

## 配置文件

路径：`config/mineduty-common.toml`

```toml
playerKillReward = 100
adminPort = 8765
autoOpenAdminPanel = true
sessionMinutes = 480
```

如果 `8765` 被占用，模组会自动选择本机可用端口，并在服务器日志与 `/md_store` 返回的链接中显示实际端口。

## 给其他模组使用的 API

入口类：

```java
com.mineduty.api.MineDutyAPI
```

服务端线程内：

```java
long balance = MineDutyAPI.getBalance(player);
MineDutyAPI.addCoins(player.server, player.getUUID(),
        player.getGameProfile().getName(), 100L, "quest_reward");
MineDutyAPI.setBalance(player.server, player.getUUID(),
        player.getGameProfile().getName(), 5000L, "admin_correction");
```

强制回收玩家身上的全部物品：

```java
long moved = MineDutyAPI.depositInventory(player, "背包回收");
```

跨线程时使用 `MineDutyAPI.depositInventoryAsync(server, player, tag)`。

异步线程内：

```java
MineDutyAPI.addCoinsAsync(server, playerId, playerName, 100L, "quest_reward")
        .thenAccept(newBalance -> { /* result */ });
```

余额变化后会触发 `com.mineduty.api.CoinChangeEvent`，其他模组可通过 Forge 事件总线监听。余额不可能低于 `0`，余额溢出会抛出 `IllegalArgumentException`。

## 构建

```powershell
.\gradlew.bat build
```

产物：`build/libs/mineduty-1.0.0.jar`。

项目目标版本为 Minecraft `1.20.1`、Forge `47.4.22`、Java 17，并兼容同一 1.20.1 Forge 分支的客户端与服务端。
