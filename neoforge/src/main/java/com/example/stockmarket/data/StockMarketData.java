package com.example.stockmarket.data;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.item.ModItems;
import com.example.stockmarket.network.Network;
import com.example.stockmarket.network.SyncPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 服务器端全局数据：所有股票价格 + 所有玩家的积分/存款/持仓。
 * 数据保存到世界存档目录下的 stockmarket.json。
 */
public class StockMarketData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public long lastDay = 0;
    /** 存档数据版本，用于一次性升级迁移（老存档没有这个字段，默认 0）。 */
    public int version = 0;
    public List<Stock> stocks = new ArrayList<>();
    public Map<String, PlayerData> players = new HashMap<>();

    /** 当前数据版本：v3 起上市价 2000 并分档位；v4 起加涨跌停与 K 线历史；v5 起存款全部搬进猫山王卡账户。 */
    public static final int CURRENT_VERSION = 5;

    /** 股票上市价 / 均值回归基准价。 */
    public static final double BASE_PRICE = 2000.0;

    private transient Random random = new Random();
    private transient Path savePath;

    /** 兑换列表按单价从低到高：铜、铁、金、钻石、绿宝石、下界合金。 */
    public static final Item[] EXCHANGE_ITEMS = {Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT,
            Items.DIAMOND, Items.EMERALD, Items.NETHERITE_INGOT};
    public static final long[] SELL_RATES = {200, 500, 500, 2000, 2000, 10000};   // 物品 -> 积分
    /** 积分 -> 物品：按“物品换积分”的 130% 定价（多收 30% 手续费）。 */
    public static final long[] BUY_RATES = {260, 650, 650, 2600, 2600, 13000};
    public static final int[] QTY = {10, 100, 1000, 10000};
    public static final String[] QTY_LABELS = {"10", "100", "1000", "10000"};

    /** 持股成就门槛：单只股票一万股。买入本身不设上限，钱够就买。 */
    public static final long SHAREHOLDER_SHARES = 10000L;

    /** 全服持股排行只放前几名，详情页正好三行。 */
    public static final int TOP_HOLDERS = 3;

    /** 总榜五类：股票市值、积分、存款、昨日盈利、昨日亏损。 */
    public static final String[] BOARD_KEYS = {"stock", "points", "savings", "profit", "loss"};
    /** 总榜每榜显示前几名。 */
    public static final int TOP_BOARD = 10;

    /** “富豪”成就门槛：一亿积分。 */
    public static final long TYCOON_POINTS = 100_000_000L;

    /** 买入最低股价：股价低于这个数就禁止买入，只能卖出（防止蹲最低价白赚）。 */
    public static final double MIN_BUY_PRICE = 100.0;

    /** 猫山王卡存取档位：1,000 / 10,000 / 100,000 / 全部。 */
    public static final long[] CARD_QTY = {1000, 10000, 100000, -1};
    public static final String[] CARD_QTY_LABELS = {"stockmarket.bankqty.1k", "stockmarket.bankqty.10k",
            "stockmarket.bankqty.100k", "stockmarket.qty.all"};

    /** 办一张猫山王卡的工本费：在 ATM 上付积分、自己输密码，拿到随机卡号和实体卡。 */
    public static final long CARD_FEE = 2000L;

    /** 一个玩家最多能办几张猫山王卡（界面上一排卡签正好放得下）。 */
    public static final int MAX_CARDS = 6;

    /** 每日存款利率区间：0.01% ~ 0.1%。 */
    public static final double MIN_RATE = 0.0001;
    public static final double MAX_RATE = 0.001;

    public static StockMarketData loadOrCreate(Path path) {
        StockMarketData data = load(path);
        if (data == null) {
            data = new StockMarketData();
            data.initDefaults();
        }
        data.savePath = path;
        data.random = new Random();
        if (data.stocks == null) data.stocks = new ArrayList<>();
        if (data.players == null) data.players = new HashMap<>();
        for (PlayerData pd : data.players.values()) {
            if (pd.holdings == null) pd.holdings = new HashMap<>();
            if (pd.cards == null) pd.cards = new ArrayList<>();
        }
        for (Stock s : data.stocks) {
            if (s.closes == null || s.closes.isEmpty()) {
                s.closes = new ArrayList<>();
                s.closes.add(s.price);
            }
        }
        // 老存档自动升级：第一次加载时把股票重置成新版上市价，避免继续沿用被砸到几分钱的旧价格
        if (data.version < CURRENT_VERSION) {
            data.migrate();
            data.save();
        }
        return data;
    }

    /** 一次性数据迁移：老版本存档加载时自动跑一遍，之后靠 version 字段不再重复。 */
    private void migrate() {
        if (version < 2) {
            for (Stock s : stocks) {
                s.price = 1000.0;
                s.prevPrice = 1000.0;
            }
        }
        if (version < 3) {
            // v3：重置为 2000 上市价，并给每只股票配上波动档位（按原来的顺序分配）
            StockProfile[] profiles = {StockProfile.STABLE, StockProfile.STABLE, StockProfile.BALANCED,
                    StockProfile.BALANCED, StockProfile.AGGRESSIVE, StockProfile.AGGRESSIVE};
            for (int i = 0; i < stocks.size(); i++) {
                Stock s = stocks.get(i);
                s.price = BASE_PRICE;
                s.prevPrice = BASE_PRICE;
                s.anchor = BASE_PRICE;
                s.profile = profiles[Math.min(i, profiles.length - 1)].name();
            }
        }
        if (version < 4) {
            // v4：引入涨跌停，价格统一回到基准，K 线历史用当前价起个头
            for (Stock s : stocks) {
                s.price = BASE_PRICE;
                s.prevPrice = BASE_PRICE;
                s.anchor = BASE_PRICE;
                s.closes = new ArrayList<>();
                s.closes.add(BASE_PRICE);
                // 顺手清掉可能残留的情绪延续，别一升级就莫名其妙封一个板
                s.moodDays = 0;
                s.moodDir = 0;
            }
        }
        if (version < 5) {
            // v5：存款从“在线银行”整体搬进猫山王卡，旧余额一次性开一张卡装进去，别让人凭空丢钱
            for (PlayerData pd : players.values()) {
                if (pd.cards == null) pd.cards = new ArrayList<>();
                if (pd.savings > 0 && pd.cards.isEmpty()) {
                    pd.cards.add(newCardAccount(pd, pd.savings));
                }
                pd.savings = 0;
                pd.lastInterest = 0;
                pd.lastPayout = 0;
            }
        }
        if (version < CURRENT_VERSION) {
            version = CURRENT_VERSION;
        }
    }

    private static StockMarketData load(Path path) {
        if (!Files.exists(path)) return null;
        try (Reader reader = Files.newBufferedReader(path)) {
            StockMarketData data = GSON.fromJson(reader, StockMarketData.class);
            return data == null ? null : data;
        } catch (Exception e) {
            // 存档损坏时退回默认数据，不要让服务器直接起不来；
            // 但先把坏档改名留一份，否则下次 save() 会直接把它覆盖掉，玩家积分就真没了
            StockMarketMod.LOGGER.error("股市存档解析失败，已备份为 .corrupt 文件并使用默认数据", e);
            try {
                Files.move(path, path.resolveSibling(path.getFileName() + ".corrupt-" + System.currentTimeMillis()));
            } catch (IOException ignored) {
            }
            return null;
        }
    }

    /** 先写临时文件再原子替换：写到一半崩服也不会把好档写成半截 JSON。 */
    public void save() {
        if (savePath == null) return;
        Path tmp = savePath.resolveSibling(savePath.getFileName() + ".tmp");
        try {
            Files.createDirectories(savePath.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(this, writer);
            }
            try {
                Files.move(tmp, savePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, savePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            StockMarketMod.LOGGER.error("保存股市数据失败", e);
        }
    }

    private void initDefaults() {
        version = CURRENT_VERSION;
        addStock("redstone", "红石科技", StockProfile.STABLE);
        addStock("emerald", "绿宝石矿业", StockProfile.STABLE);
        addStock("nether", "下界旅运", StockProfile.BALANCED);
        addStock("end", "末地能源", StockProfile.BALANCED);
        addStock("villager", "村民贸易", StockProfile.AGGRESSIVE);
        addStock("dragon", "龙蛋生物", StockProfile.AGGRESSIVE);
    }

    private void addStock(String id, String name, StockProfile profile) {
        stocks.add(new Stock(id, name, BASE_PRICE, profile, BASE_PRICE));
    }

    public PlayerData getOrCreate(UUID uuid) {
        return players.computeIfAbsent(uuid.toString(), k -> new PlayerData());
    }

    /** 随机开一个卡账户：8 位卡号保证同名下不重复，密码 4 位。 */
    private CardAccount newCardAccount(PlayerData pd, long balance) {
        String number;
        do {
            number = String.format(java.util.Locale.ROOT, "%08d", 10_000_000 + random.nextInt(90_000_000));
        } while (numberTaken(pd, number));
        String pin = String.format(java.util.Locale.ROOT, "%04d", random.nextInt(10_000));
        CardAccount c = new CardAccount(number, pin);
        c.balance = balance;
        return c;
    }

    private static boolean numberTaken(PlayerData pd, String number) {
        if (pd.cards == null) return false;
        for (CardAccount c : pd.cards) {
            if (c.number.equals(number)) return true;
        }
        return false;
    }

    /** 每个服务器 tick 调用一次，跨天时结算。 */
    public void onServerTick(MinecraftServer server) {
        long day = Math.floorDiv(server.overworld().getDayTime(), 24000L);
        if (day != lastDay) {
            lastDay = day;
            dailyUpdate(server);
            save();
        }
    }

    private void dailyUpdate(MinecraftServer server) {
        // 0) 结算昨日盈亏：看总资产变化（买股票只是积分换成股票，不算亏损），首次结算只记基准
        for (PlayerData pd : players.values()) {
            long now = totalAssets(pd);
            pd.dayPnl = pd.assetsBase == null ? 0 : now - pd.assetsBase;
            pd.assetsBase = now;
        }
        // 1) 股票随机波动
        for (Stock s : stocks) s.prevPrice = s.price;
        for (Stock s : stocks) randomWalk(s);
        // 2) 卡里的钱吃利息：每张卡各自结算，每天随机 0.01% ~ 0.1%
        for (PlayerData pd : players.values()) {
            if (pd.cards == null) continue;
            for (CardAccount c : pd.cards) {
                if (c.balance > 0) {
                    double rate = MIN_RATE + random.nextDouble() * (MAX_RATE - MIN_RATE);
                    long gain = Math.round(c.balance * rate);
                    c.balance += gain;
                    c.lastInterest = rate;
                    c.lastPayout = gain;
                } else {
                    c.lastInterest = 0;
                    c.lastPayout = 0;
                }
            }
        }
        // 3) 把最新数据推给所有在线玩家（打开界面时可实时刷新）
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Network.sendSyncTo(p, buildPayload(p));
        }
    }

    /** 情绪延续日每天再冲的幅度：按本档位板宽的 0.55 ~ 1.10 倍走，冲过 1.0 倍就自然封板。 */
    private static final double MOOD_LO_MUL = 0.55;
    private static final double MOOD_HI_MUL = 1.10;
    /** 暴涨/暴跌之后有多大概率真走出一段延续行情。 */
    private static final double MOOD_TRIGGER = 0.55;

    /** 每日价格变动：先抽暴涨/暴跌（幅度都在板内），再决定要不要走 1~2 天情绪延续（延续才会封板）。 */
    private void randomWalk(Stock s) {
        StockProfile p = s.profileType();
        double prev = s.prevPrice > 0 ? s.prevPrice : s.price;
        double anchor = s.anchor > 0 ? s.anchor : BASE_PRICE;

        // 1) 情绪延续日：前一两天的暴涨/暴跌还没走完，今天继续同向冲，冲过头就被封在本档位的涨跌停板上
        if (s.moodDays > 0 && s.moodDir != 0) {
            double push = p.limit * (MOOD_LO_MUL + random.nextDouble() * (MOOD_HI_MUL - MOOD_LO_MUL));
            s.price = clampPrice(prev, prev * (1 + s.moodDir * push), p.limit);
            if (--s.moodDays <= 0) {
                s.moodDays = 0;
                s.moodDir = 0;
            }
            s.pushClose(s.price);
            return;
        }

        // 2) 先抽今天的走势
        double r = random.nextDouble();
        double m;
        int event = 0; // 0 普通日，+1 暴涨，-1 暴跌
        if (r < p.crashProb) {
            m = p.crashLo + random.nextDouble() * (p.crashHi - p.crashLo);          // 崩盘
            event = -1;
        } else if (r < p.crashProb + p.boomProb) {
            m = p.boomLo + random.nextDouble() * (p.boomHi - p.boomLo);             // 暴涨
            event = 1;
        } else if (r < p.crashProb + p.boomProb + p.upProb) {
            m = p.upLo + random.nextDouble() * (p.upHi - p.upLo);                   // 小涨
        } else if (r < p.crashProb + p.boomProb + p.upProb + p.downProb) {
            m = p.downLo + random.nextDouble() * (p.downHi - p.downLo);             // 小跌
        } else {
            m = p.flatLo + random.nextDouble() * (p.flatHi - p.flatLo);             // 平稳
        }

        // 3) 暴涨/暴跌当天只走幅度（区间本身就在板内），封板留给之后的情绪延续
        if (event != 0) {
            s.price = clampPrice(prev, prev * m, p.limit);
            if (random.nextDouble() < MOOD_TRIGGER) {
                s.moodDir = event;
                s.moodDays = 1 + random.nextInt(2);
            }
            s.pushClose(s.price);
            return;
        }

        // 4) 普通日：随机走 → 漂移 → 均值回归 → 涨跌停
        double raw = s.price * m;
        double lp = Math.log(Math.max(raw, 1e-6)) + p.drift;
        lp += p.reversion * (Math.log(anchor) - lp);
        // 普通日只到板宽的 99.9%，封板（整板）留给暴涨暴跌之后的情绪延续，免得出现“没暴涨也涨停”
        s.price = clampPrice(prev, Math.exp(lp), p.limit - 0.001);
        s.pushClose(s.price);
    }

    /** 统一压一次涨跌停和全局上下限。 */
    private double clampPrice(double prev, double price, double limit) {
        price = Math.max(prev * (1 - limit), Math.min(prev * (1 + limit), price));
        return Math.max(10.0, Math.min(1_000_000.0, price));
    }

    /** 某只股票的全服持股排行数据，随快照一起发给客户端。 */
    private static final class Rank {
        String[] names = new String[0];
        long[] qty = new long[0];
        int holders;
        int myRank;
        int myPos = -1;
    }

    public SyncPayload buildPayload(ServerPlayer player) {
        PlayerData pd = getOrCreate(player.getUUID());
        // 记下名字：离线玩家没名字时不至于只能显示 uuid
        pd.name = player.getScoreboardName();
        // 档位数组改过长度，老存档/老会话里越界的下标先夹回来
        pd.qtyIdx = clampIdx(pd.qtyIdx, QTY.length);
        pd.cardQtyIdx = clampIdx(pd.cardQtyIdx, CARD_QTY.length);
        if (pd.cards == null) pd.cards = new ArrayList<>();
        pd.cardIdx = clampIdx(pd.cardIdx, Math.max(1, pd.cards.size()));
        // 第一次开界面时先落一个资产基准，这样他第二天的盈亏是从今天算起的
        if (pd.assetsBase == null) pd.assetsBase = totalAssets(pd);
        checkAdvancements(player, pd);
        List<SyncPayload.StockSnapshot> snapshots = new ArrayList<>(stocks.size());
        long[] holdings = new long[stocks.size()];
        for (int i = 0; i < stocks.size(); i++) {
            Stock s = stocks.get(i);
            double[] closes = new double[s.closes.size()];
            for (int c = 0; c < closes.length; c++) closes[c] = s.closes.get(c);
            Rank rk = rankFor(s.id, pd);
            snapshots.add(new SyncPayload.StockSnapshot(s.id, s.name, s.price, s.prevPrice,
                    s.profileType().name(), closes, rk.names, rk.qty, rk.holders, rk.myRank, rk.myPos));
            holdings[i] = pd.shares(s.id);
        }
        int[] cardCounts = new int[CardTier.values().length];
        for (int i = 0; i < cardCounts.length; i++) {
            cardCounts[i] = countItems(player, ModItems.CARD_ITEMS[i].get());
        }
        int[] noteCounts = new int[ModItems.NOTE_ITEMS.length];
        for (int i = 0; i < noteCounts.length; i++) {
            noteCounts[i] = countItems(player, ModItems.NOTE_ITEMS[i].get());
        }
        // 卡账户：余额、密码、昨天的利息，还带一个“实体卡在不在背包里”（不在就走补卡）
        long cardTotal = pd.cardTotal();
        double weightedRate = 0;
        long weight = 0;
        long payout = 0;
        List<SyncPayload.CardInfo> cards = new ArrayList<>(pd.cards.size());
        for (CardAccount c : pd.cards) {
            cards.add(new SyncPayload.CardInfo(c.number, c.pin, c.balance,
                    countCardItems(player, c.number) > 0, c.lastInterest, c.lastPayout));
            payout += c.lastPayout;
            if (c.balance > 0) {
                weightedRate += c.lastInterest * c.balance;
                weight += c.balance;
            }
        }
        double avgRate = weight > 0 ? weightedRate / weight : 0;
        return new SyncPayload(pd.points, cardTotal, avgRate, payout, (int) lastDay, pd.qtyIdx, pd.cardQtyIdx,
                snapshots, holdings, cardCounts, cards, pd.cardIdx, noteCounts, buildBoards(pd));
    }

    /** 五个总榜一起算好发给客户端：股票市值、积分、存款、昨日盈利、昨日亏损。 */
    private List<SyncPayload.Board> buildBoards(PlayerData self) {
        List<SyncPayload.Board> boards = new ArrayList<>(BOARD_KEYS.length);
        for (int type = 0; type < BOARD_KEYS.length; type++) {
            boards.add(board(BOARD_KEYS[type], self, type));
        }
        return boards;
    }

    /** 某一类榜单：只收数值大于 0 的玩家，降序取前 TOP_BOARD 名。 */
    private SyncPayload.Board board(String key, PlayerData self, int type) {
        List<Map.Entry<String, PlayerData>> list = new ArrayList<>();
        for (Map.Entry<String, PlayerData> e : players.entrySet()) {
            if (boardValue(e.getValue(), type) > 0) list.add(e);
        }
        int total = list.size();
        if (total == 0) return new SyncPayload.Board(key, new String[0], new long[0], 0, -1, 0);
        list.sort((a, b) -> {
            int cmp = Long.compare(boardValue(b.getValue(), type), boardValue(a.getValue(), type));
            return cmp != 0 ? cmp : a.getKey().compareTo(b.getKey());
        });
        int myRank = 0;
        int myPos = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getValue() == self) {
                myRank = i + 1;
                if (i < TOP_BOARD) myPos = i;
                break;
            }
        }
        int top = Math.min(TOP_BOARD, list.size());
        String[] names = new String[top];
        long[] values = new long[top];
        for (int i = 0; i < top; i++) {
            Map.Entry<String, PlayerData> e = list.get(i);
            String n = e.getValue().name;
            names[i] = n == null || n.isEmpty() ? "#" + e.getKey().substring(0, 8) : n;
            values[i] = boardValue(e.getValue(), type);
        }
        return new SyncPayload.Board(key, names, values, myRank, myPos, total);
    }

    /** 榜单排序用的数值：亏损榜换成亏损额（正数），其余直接取原值。 */
    private long boardValue(PlayerData pd, int type) {
        switch (type) {
            case 0:
                return stockValue(pd);
            case 1:
                return pd.points;
            case 2:
                return pd.cardTotal();
            case 3:
                return pd.dayPnl > 0 ? pd.dayPnl : 0;
            default:
                return pd.dayPnl < 0 ? -pd.dayPnl : 0;
        }
    }

    /** 手上股票的当前总市值。 */
    private long stockValue(PlayerData pd) {
        long total = 0;
        for (Stock s : stocks) {
            long held = pd.shares(s.id);
            if (held > 0) total += Math.round(s.price * held);
        }
        return total;
    }

    /** 总资产 = 积分 + 卡内余额 + 股票市值，昨日盈亏就按它的变化算。 */
    private long totalAssets(PlayerData pd) {
        return pd.points + pd.cardTotal() + stockValue(pd);
    }

    /** 全服持股排行：数量降序，数量相同按 uuid 排，保证每次顺序一致。 */
    private Rank rankFor(String stockId, PlayerData self) {
        Rank rk = new Rank();
        List<Map.Entry<String, PlayerData>> list = new ArrayList<>();
        for (Map.Entry<String, PlayerData> e : players.entrySet()) {
            if (e.getValue().shares(stockId) > 0) list.add(e);
        }
        rk.holders = list.size();
        if (list.isEmpty()) return rk;
        list.sort((a, b) -> {
            int cmp = Long.compare(b.getValue().shares(stockId), a.getValue().shares(stockId));
            return cmp != 0 ? cmp : a.getKey().compareTo(b.getKey());
        });
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getValue() == self) {
                rk.myRank = i + 1;
                if (i < TOP_HOLDERS) rk.myPos = i;
                break;
            }
        }
        int top = Math.min(TOP_HOLDERS, list.size());
        rk.names = new String[top];
        rk.qty = new long[top];
        for (int i = 0; i < top; i++) {
            Map.Entry<String, PlayerData> e = list.get(i);
            String n = e.getValue().name;
            rk.names[i] = n == null || n.isEmpty() ? "#" + e.getKey().substring(0, 8) : n;
            rk.qty[i] = e.getValue().shares(stockId);
        }
        return rk;
    }

    // ---------------- UI 按钮动作 ----------------

    public void handleButton(ServerPlayer player, int id) {
        PlayerData pd = getOrCreate(player.getUUID());
        if (id >= 10 && id < 10 + QTY.length) {
            pd.qtyIdx = id - 10;
        } else if (id >= 30 && id < 30 + CARD_QTY.length) {
            pd.cardQtyIdx = id - 30;
        } else if (id >= 100 && id < 100 + stocks.size()) {
            buyStock(player, pd, id - 100);
        } else if (id >= 200 && id < 200 + stocks.size()) {
            sellStock(player, pd, id - 200);
        } else if (id >= 300 && id < 300 + EXCHANGE_ITEMS.length) {
            exchangeItemToPoints(player, pd, id - 300, false);
        } else if (id >= 320 && id < 320 + EXCHANGE_ITEMS.length) {
            exchangeItemToPoints(player, pd, id - 320, true);
        } else if (id >= 400 && id < 400 + EXCHANGE_ITEMS.length) {
            exchangePointsToItem(player, pd, id - 400, false);
        } else if (id >= 420 && id < 420 + EXCHANGE_ITEMS.length) {
            exchangePointsToItem(player, pd, id - 420, true);
        } else if (id >= 600 && id < 600 + CardTier.values().length) {
            claimCard(player, pd, id - 600);
        } else if (id >= 710 && id < 710 + MAX_CARDS) {
            pd.cardIdx = id - 710;
            selected(pd);
        } else if (id >= 720 && id < 720 + MAX_CARDS) {
            reissueCard(player, pd, id - 720);
        } else if (id == 670) {
            deposit(player, pd);
        } else if (id == 671) {
            withdraw(player, pd);
        } else if (id == 680) {
            depositNotes(player, pd);
        } else if (id >= 681 && id < 681 + ModItems.NOTE_ITEMS.length) {
            withdrawNote(player, pd, id - 681);
        } else if (id == 690) {
            notesToPoints(player, pd);
        } else if (id >= 20000 && id < 30000) {
            // 办卡：id = 20000 + 四位密码，密码是玩家在 ATM 上自己输的
            openCard(player, pd, String.format(java.util.Locale.ROOT, "%04d", id - 20000));
        }
    }

    public void buyStock(ServerPlayer player, PlayerData pd, int stockIdx) {
        Stock s = stocks.get(stockIdx);
        Component name = stockName(s);
        // 股价跌到买入线下就不许买了，只能卖：否则蹲最低价等于白捡上涨空间
        if (s.price < MIN_BUY_PRICE) {
            msg(player, Component.translatable("stockmarket.msg.stock.floor", name,
                    String.format(java.util.Locale.ROOT, "%.2f", s.price), String.valueOf((int) MIN_BUY_PRICE)));
            return;
        }
        long max = s.price > 0 ? (long) Math.floor(pd.points / s.price) : 0;
        long qty = resolveQty(pd.qtyIdx, max);
        if (qty <= 0) {
            msg(player, Component.translatable("stockmarket.msg.no_points"));
            return;
        }
        // 用 floor，保证浮点误差下也不会扣出负积分
        long cost = (long) Math.floor(s.price * qty);
        cost = Math.min(cost, pd.points);
        pd.points -= cost;
        pd.holdings.merge(s.id, qty, Long::sum);
        msg(player, Component.translatable("stockmarket.msg.stock.buy", name, n(qty), n(cost)));
        checkAdvancements(player, pd);
    }

    public void sellStock(ServerPlayer player, PlayerData pd, int stockIdx) {
        Stock s = stocks.get(stockIdx);
        long owned = pd.shares(s.id);
        long qty = resolveQty(pd.qtyIdx, owned);
        if (qty <= 0) { msg(player, Component.translatable("stockmarket.msg.stock.none")); return; }
        long proceeds = Math.round(s.price * qty);
        pd.points += proceeds;
        pd.holdings.put(s.id, owned - qty);
        msg(player, Component.translatable("stockmarket.msg.stock.sell", stockName(s), n(qty), n(proceeds)));
        checkAdvancements(player, pd);
    }

    public void exchangeItemToPoints(ServerPlayer player, PlayerData pd, int itemIdx, boolean all) {
        Item item = EXCHANGE_ITEMS[itemIdx];
        int available = countItems(player, item);
        Component itemName = itemName(item);
        if (available <= 0) { msg(player, Component.translatable("stockmarket.msg.items.none", itemName)); return; }
        int wanted = all ? available : 1;
        // 以实际移除的数量结算，避免背包核对不上时白给积分
        int removed = removeItems(player, item, wanted);
        if (removed <= 0) { msg(player, Component.translatable("stockmarket.msg.items.none", itemName)); return; }
        long gained = SELL_RATES[itemIdx] * removed;
        pd.points += gained;
        msg(player, Component.translatable("stockmarket.msg.items.sell", n(removed), itemName, n(gained)));
        checkAdvancements(player, pd);
    }

    public void exchangePointsToItem(ServerPlayer player, PlayerData pd, int itemIdx, boolean all) {
        Item item = EXCHANGE_ITEMS[itemIdx];
        long price = BUY_RATES[itemIdx];
        long affordable = pd.points / price;
        long room = capacityFor(player, item);
        long buyable = Math.min(affordable, Math.max(0, room));
        long maxBuy = Math.max(0, buyable);
        // 单次购买也必须受积分与背包空间约束，不能硬买 1 个
        long count = all ? maxBuy : Math.min(1, maxBuy);
        if (count <= 0) { msg(player, Component.translatable("stockmarket.msg.items.no_room")); return; }
        pd.points -= price * count;
        giveItems(player, item, (int) count);
        msg(player, Component.translatable("stockmarket.msg.items.buy", n(count), itemName(item), n(price * count)));
    }

    /** 当前选中的卡，下标越界时夹回来；没有卡就返回 null。 */
    private CardAccount selected(PlayerData pd) {
        if (pd.cards == null || pd.cards.isEmpty()) return null;
        pd.cardIdx = Math.max(0, Math.min(pd.cardIdx, pd.cards.size() - 1));
        return pd.cards.get(pd.cardIdx);
    }

    /** 背包里这个卡号的实体卡有几张。 */
    static int countCardItems(Player player, String number) {
        if (number == null) return 0;
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (isCardOf(stack, number)) count += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isCardOf(stack, number)) count += stack.getCount();
        }
        return count;
    }

    static boolean isCardOf(ItemStack stack, String number) {
        return !stack.isEmpty() && stack.is(ModItems.MUSANG_CARD.get())
                && number.equals(stack.get(ModDataComponents.CARD_NUMBER.get()));
    }

    /** 操作卡之前必须手里有这张实体卡，不然只能先补卡。 */
    private static boolean requireCard(ServerPlayer player, CardAccount c) {
        if (c == null) {
            msg(player, Component.translatable("stockmarket.msg.card.none_open"));
            return false;
        }
        if (countCardItems(player, c.number) <= 0) {
            msg(player, Component.translatable("stockmarket.msg.card.lost", c.pretty()));
            return false;
        }
        return true;
    }

    /** 办卡：付 2000 积分 + 自己输的四位密码 -> 随机 8 位卡号 + 一张实体卡。 */
    public void openCard(ServerPlayer player, PlayerData pd, String pin) {
        if (pd.cards.size() >= MAX_CARDS) {
            msg(player, Component.translatable("stockmarket.msg.card.max", n(MAX_CARDS)));
            return;
        }
        if (pd.points < CARD_FEE) {
            msg(player, Component.translatable("stockmarket.msg.card.fee", n(CARD_FEE)));
            return;
        }
        if (capacityFor(player, ModItems.MUSANG_CARD.get()) < 1) {
            msg(player, Component.translatable("stockmarket.msg.card.room", "1",
                    Component.translatable("item.stockmarket.musang_card")));
            return;
        }
        pd.points -= CARD_FEE;
        CardAccount c = newCardAccount(pd, 0);
        c.pin = pin;
        pd.cards.add(c);
        pd.cardIdx = pd.cards.size() - 1;
        giveCard(player, c);
        msg(player, Component.translatable("stockmarket.msg.card.opened", c.pretty(), pin, n(CARD_FEE)));
        checkAdvancements(player, pd);
    }

    /** 补卡：实体卡掉了（死亡掉落之类）可以免费补一张，卡里的钱还在账户上。 */
    public void reissueCard(ServerPlayer player, PlayerData pd, int idx) {
        if (idx < 0 || idx >= pd.cards.size()) return;
        CardAccount c = pd.cards.get(idx);
        if (countCardItems(player, c.number) > 0) {
            msg(player, Component.translatable("stockmarket.msg.card.still_held", c.pretty()));
            return;
        }
        if (capacityFor(player, ModItems.MUSANG_CARD.get()) < 1) {
            msg(player, Component.translatable("stockmarket.msg.card.room", "1",
                    Component.translatable("item.stockmarket.musang_card")));
            return;
        }
        giveCard(player, c);
        msg(player, Component.translatable("stockmarket.msg.card.reissued", c.pretty()));
    }

    private static void giveCard(ServerPlayer player, CardAccount c) {
        ItemStack stack = new ItemStack(ModItems.MUSANG_CARD.get());
        stack.set(ModDataComponents.CARD_NUMBER.get(), c.number);
        stack.set(ModDataComponents.CARD_PIN.get(), c.pin);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        syncInventory(player);
    }

    /** 装饰卡：卡内余额达到门槛就能在 ATM 上免费领，领多少张都行，纯装饰。 */
    public void claimCard(ServerPlayer player, PlayerData pd, int tierIdx) {
        CardTier tier = CardTier.values()[tierIdx];
        Component cardName = Component.translatable("item.stockmarket." + tier.id);
        if (pd.cardTotal() < tier.cost) {
            msg(player, Component.translatable("stockmarket.msg.card.threshold", cardName, n(tier.cost)));
            return;
        }
        Item card = ModItems.CARD_ITEMS[tierIdx].get();
        if (capacityFor(player, card) < 1) {
            msg(player, Component.translatable("stockmarket.msg.card.room", "1", cardName));
            return;
        }
        giveItems(player, card, 1);
        msg(player, Component.translatable("stockmarket.msg.card.claimed", cardName));
        checkAdvancements(player, pd);
    }

    public void deposit(ServerPlayer player, PlayerData pd) {
        CardAccount c = selected(pd);
        if (!requireCard(player, c)) return;
        long qty = resolveCardQty(pd.cardQtyIdx, pd.points);
        if (qty <= 0) {
            msg(player, pd.points <= 0 ? Component.translatable("stockmarket.msg.bank.no_points")
                    : Component.translatable("stockmarket.msg.bank.deposit_need",
                    label(CARD_QTY_LABELS[clampIdx(pd.cardQtyIdx, CARD_QTY.length)]), n(pd.points)));
            return;
        }
        pd.points -= qty;
        c.balance += qty;
        msg(player, Component.translatable("stockmarket.msg.card.deposited", n(qty), c.pretty()));
        checkAdvancements(player, pd);
    }

    public void withdraw(ServerPlayer player, PlayerData pd) {
        CardAccount c = selected(pd);
        if (!requireCard(player, c)) return;
        long qty = resolveCardQty(pd.cardQtyIdx, c.balance);
        if (qty <= 0) {
            msg(player, c.balance <= 0 ? Component.translatable("stockmarket.msg.bank.no_savings")
                    : Component.translatable("stockmarket.msg.bank.withdraw_need",
                    label(CARD_QTY_LABELS[clampIdx(pd.cardQtyIdx, CARD_QTY.length)]), n(c.balance)));
            return;
        }
        c.balance -= qty;
        pd.points += qty;
        msg(player, Component.translatable("stockmarket.msg.card.withdrawn", n(qty), c.pretty()));
        checkAdvancements(player, pd);
    }

    /** 背包里的积分票全部存进当前选中的卡里。 */
    public void depositNotes(ServerPlayer player, PlayerData pd) {
        CardAccount c = selected(pd);
        if (!requireCard(player, c)) return;
        long total = 0;
        int count = 0;
        for (int i = 0; i < ModItems.NOTE_ITEMS.length; i++) {
            Item note = ModItems.NOTE_ITEMS[i].get();
            int owned = countItems(player, note);
            if (owned <= 0) continue;
            int removed = removeItems(player, note, owned);
            total += ModItems.NOTE_VALUES[i] * removed;
            count += removed;
        }
        if (count <= 0) {
            msg(player, Component.translatable("stockmarket.msg.note.none"));
            return;
        }
        c.balance += total;
        msg(player, Component.translatable("stockmarket.msg.note.deposited", n(count), n(total), c.pretty()));
    }

    /** 从卡里换出一张指定面额的积分票（当钞票用，能拿着交易）。 */
    public void withdrawNote(ServerPlayer player, PlayerData pd, int idx) {
        if (idx < 0 || idx >= ModItems.NOTE_ITEMS.length) return;
        CardAccount c = selected(pd);
        if (!requireCard(player, c)) return;
        long value = ModItems.NOTE_VALUES[idx];
        if (c.balance < value) {
            msg(player, Component.translatable("stockmarket.msg.note.need", n(value), n(c.balance)));
            return;
        }
        Item note = ModItems.NOTE_ITEMS[idx].get();
        if (capacityFor(player, note) < 1) {
            msg(player, Component.translatable("stockmarket.msg.note.room", n(value)));
            return;
        }
        c.balance -= value;
        giveItems(player, note, 1);
        msg(player, Component.translatable("stockmarket.msg.note.withdrawn", n(value), c.pretty()));
    }

    /** 把身上的积分票全部换回账户积分（不进卡，直接能花）。 */
    public void notesToPoints(ServerPlayer player, PlayerData pd) {
        long total = 0;
        int count = 0;
        for (int i = 0; i < ModItems.NOTE_ITEMS.length; i++) {
            Item note = ModItems.NOTE_ITEMS[i].get();
            int owned = countItems(player, note);
            if (owned <= 0) continue;
            int removed = removeItems(player, note, owned);
            total += ModItems.NOTE_VALUES[i] * removed;
            count += removed;
        }
        if (count <= 0) {
            msg(player, Component.translatable("stockmarket.msg.note.none"));
            return;
        }
        pd.points += total;
        msg(player, Component.translatable("stockmarket.msg.note.cashed", n(count), n(total)));
        checkAdvancements(player, pd);
    }

    private static long resolveQty(int qtyIdx, long max) {
        int idx = Math.max(0, Math.min(qtyIdx, QTY.length - 1));
        long q = QTY[idx];
        if (q < 0) return max;
        return Math.min(q, max);
    }

    private static int clampIdx(int idx, int len) {
        return Math.max(0, Math.min(idx, len - 1));
    }

    /** 存取档位：整数金额不够这一档就返回 0（提示余额不足），选“全部”时返回全部余额。 */
    private static long resolveCardQty(int qtyIdx, long available) {
        long q = CARD_QTY[clampIdx(qtyIdx, CARD_QTY.length)];
        if (q < 0) return available;
        return available >= q ? q : 0;
    }

    private static void msg(ServerPlayer player, Component text) {
        player.sendSystemMessage(text.copy().withStyle(ChatFormatting.YELLOW));
    }

    /** 档位标签：'全部' 是语言键，数字档位直接当文本用。 */
    private static Component label(String raw) {
        return raw.startsWith("stockmarket.") ? Component.translatable(raw) : Component.literal(raw);
    }

    private static String n(long v) {
        return String.format(java.util.Locale.ROOT, "%,d", v);
    }

    private static Component stockName(Stock s) {
        return Component.translatable("stockmarket.stock." + s.id);
    }

    private static Component itemName(Item item) {
        return Component.translatable(item.getDescriptionId());
    }

    private void checkAdvancements(ServerPlayer player, PlayerData pd) {
        long assets = pd.points + pd.cardTotal();
        for (Stock s : stocks) assets += Math.round(s.price * pd.shares(s.id));
        if (assets >= TYCOON_POINTS) award(player, "tycoon");
        for (Stock s : stocks) {
            long held = pd.shares(s.id);
            if (held > 0) award(player, "first_trade");
            if (held >= SHAREHOLDER_SHARES) award(player, "shareholder");
        }
        for (int i = 0; i < ModItems.CARD_ITEMS.length; i++) {
            if (countItems(player, ModItems.CARD_ITEMS[i].get()) > 0) {
                award(player, "card_" + CardTier.values()[i].name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        if (pd.cardTotal() > 0) award(player, "banker");
    }

    /** 幂等发放成就：重复调用、成就已拿过都不会出问题。 */
    private void award(ServerPlayer player, String id) {
        try {
            var server = player.getServer();
            if (server == null) return;
            var holder = server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(StockMarketMod.MODID, id));
            if (holder != null) player.getAdvancements().award(holder, "granted");
        } catch (Exception ignored) {
        }
    }

    /** 背包还能塞下多少个指定物品：空格按整组算，已有半组按剩余空位算。 */
    private static int capacityFor(Player player, Item item) {
        int max = new ItemStack(item).getMaxStackSize();
        int cap = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.isEmpty()) cap += max;
            else if (stack.is(item)) cap += Math.max(0, max - stack.getCount());
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.isEmpty()) cap += max;
            else if (stack.is(item)) cap += Math.max(0, max - stack.getCount());
        }
        return cap;
    }

    private static int countItems(Player player, Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) count += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static int removeItems(Player player, Item item, int count) {
        int removed = removeFrom(player.getInventory().items, item, count);
        if (removed < count) {
            removed += removeFrom(player.getInventory().offhand, item, count - removed);
        }
        syncInventory(player);
        return removed;
    }

    /** 从列表里移除指定数量，返回实际移除的数量。 */
    private static int removeFrom(List<ItemStack> list, Item item, int count) {
        int remaining = count;
        for (int i = 0; i < list.size() && remaining > 0; i++) {
            ItemStack stack = list.get(i);
            if (stack.is(item)) {
                int take = Math.min(stack.getCount(), remaining);
                stack.shrink(take);
                remaining -= take;
                if (stack.isEmpty()) list.set(i, ItemStack.EMPTY);
            }
        }
        return count - remaining;
    }

    /** 背包改动后必须同步，否则客户端看不到物品增减。 */
    private static void syncInventory(Player player) {
        player.getInventory().setChanged();
        if (player instanceof ServerPlayer sp) {
            sp.inventoryMenu.broadcastChanges();
        }
    }

    private static void giveItems(ServerPlayer player, Item item, int count) {
        int max = new ItemStack(item).getMaxStackSize();
        while (count > 0) {
            int n = Math.min(count, max);
            ItemStack stack = new ItemStack(item, n);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            count -= n;
        }
        syncInventory(player);
    }
}
