# 股票中心模组（NeoForge 1.21.1）

一个**纯随机股票投资 + 积分经济 + 银行储蓄 + 银行卡**的 Minecraft 模组，NeoForge 1.21.1（Mojang 官方映射）版本。

## 功能一览

游戏内图形界面（四页签：股票 / 兑换 / 银行 / 银行卡），数据按世界存档持久化到存档目录的 `stockmarket.json`。

| 模块 | 说明 |
| --- | --- |
| 股票 | 8 只股票，每天（24000 tick）随机波动：崩盘 ≈8%、暴涨 ≈10%、上涨 ≈12%、下跌 ≈15%、平稳 ≈55% |
| 兑换 | 铁锭/金锭/钻石/下界合金锭 与 积分 双向兑换 |
| 银行 | 存积分 / 取积分，存款每天随机 0.1% ~ 1.5% 利息 |
| 银行卡 | 花积分买卡（可多张），六档身份卡 |
| 新闻 | 平板里的新闻应用，每天两条，可往前翻页 |

### 兑换汇率

| 物品 | 卖给系统（物品→积分） | 从系统购买（积分→物品） |
| --- | --- | --- |
| 铁锭 | 50 | 100 |
| 金锭 | 50 | 100 |
| 钻石 | 200 | 400 |
| 下界合金锭 | 1000 | 2000 |

### 银行卡（花积分购买，可重复购买）

| 卡 | 成本 |
| --- | --- |
| 石头卡 | 10,000 |
| 铁卡 | 100,000 |
| 金卡 | 1,000,000 |
| 钻石卡 | 10,000,000 |
| 下界合金卡 | 100,000,000 |
| 黑金至尊卡 | 500,000,000 |

### 8 只股票

红石科技(50)、绿宝石矿业(80)、下界旅运(120)、末地能源(200)、村民贸易(90)、龙蛋生物(300)、MSW银行(400)、MSW有限公司(500)。

## 使用方法

- 输入命令 `/stock` 打开股票中心界面。
- 或用物品「猫王平板」右键打开（`/give @s stockmarket:stock_terminal`）；合成：上排三个原石、中排三个红石粉、下排三个铁锭。
- 首次进入世界会自动获得《MSW的股市》手册；没装 Patchouli（帕秋莉手册）时会在聊天栏提示安装，装好后再进服即可领取。
- 若同时装了猫信与市场（`catmarket`），还会另外发放一本《MSW的消息与市场》；没有这个模组就不会有这一册。
- 银行卡在「银行卡」页签内用积分购买。

## 安装

1. 装好 **NeoForge 21.1.268（或更高的 21.1.x）+ Minecraft 1.21.1**。
2. 把 `stockmarket-1.3.0-neoforge-1.21.1.jar` 放进 `.minecraft/mods`（服务端放 `mods` 同理）。
3. 可选但推荐：装 **Patchouli（帕秋莉手册）**，用于领取自动发放的手册；不装也能正常游戏，只是聊天栏会提示。
4. 单人/联机都行，数据存在世界存档里的 `stockmarket.json`。

## 构建

### 要求

- **JDK 21**
- Gradle 8.8+（工程已附带 wrapper）
- 首次构建需要 `https://maven.neoforged.net` 可达（走代理）

### 命令

```
gradlew.bat build
```

产物在 `build\libs\stockmarket-1.3.0.jar`（部署时改名为 `stockmarket-1.3.0-neoforge-1.21.1.jar`）。**本工程已在 Windows + JDK 21 + Gradle 8.10.1 上实测构建通过**（BUILD SUCCESSFUL）。

### 网络配置要点（已写进工程，照抄即可）

这套构建有两个坑，工程里都已经处理好：

1. **代理必须是 HTTP 类型，不能用 SOCKS。** Gradle 的下载器与 nfrt 内部的 `java.net.http.HttpClient` 都只认 `http.proxyHost/https.proxyHost`，SOCKS 代理对它完全无效（会直接 ConnectException）。`gradle.properties` 里就是这么配的：

   ```
   systemProp.http.proxyHost=127.0.0.1
   systemProp.http.proxyPort=10808
   systemProp.https.proxyHost=127.0.0.1
   systemProp.https.proxyPort=10808
   ```

   端口按你的代理软件改（Clash 常见 7890，v2rayN 常见 10808）。不用代理就整段删掉。

2. **`binarypatcher:2.1.2:fatjar` 必须能解析到。** NeoForge 21.1.268 的 `moddev-config` 指定的是 2.1.2，而 ModDevGradle 只预置了 4.0.12，版本对不上时 nfrt 会自己去官方源下载，代理稍抖就失败。工程用两个机制兜住：`local-maven/` 预置仓库 + 在 `build.gradle` 里显式声明 `neoFormRuntimeExternalTools('net.neoforged.installertools:binarypatcher:2.1.2:fatjar')`。

### 版本组合

- Minecraft：1.21.1
- NeoForge：21.1.268
- 构建插件：`net.neoforged.moddev`（ModDevGradle）2.0.148
- Java：21

如需更换 NeoForge 版本，改 `gradle.properties` 里的 `neo_version` 即可。

