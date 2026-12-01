package com.example.stockmarket.data;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.item.BankCardItem;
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
    /** 新闻已经结算到哪一天；新闻内容按天号确定生成，不必存文本。 */
    public int newsAppliedDay = 0;
    /** 存档数据版本，用于一次性升级迁移（老存档没有这个字段，默认 0）。 */
    public int version = 0;
    public List<Stock> stocks = new ArrayList<>();
    public Map<String, PlayerData> players = new HashMap<>();

    /**
     * 当前数据版本：v3 起上市价 2000 并分档位；v4 起加涨跌停与 K 线历史；v5 起存款全部搬进猫山王卡账户；
     * v6 起加 MSW 银行 / MSW 有限公司两只股票，并把装饰卡改成卡面；v7 起加信用分与贷款；
     * v8 起加新闻（老存档从升级当天开始结算，不补算之前的新闻）。
     */
    public static final int CURRENT_VERSION = 8;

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

    /** 换卡面的工本费：存款到门槛后，把身上的卡换成对应卡面，卡号密码余额都不变。 */
    public static final long SKIN_FEE = 1000L;

    /** 实体卡丢了补办的费用：卡号密码余额原样保留。 */
    public static final long REISSUE_FEE = 10_000L;

    /** 每日存款利率区间：0.01% ~ 0.1%。 */
    public static final double MIN_RATE = 0.0001;
    public static final double MAX_RATE = 0.001;

    /** 贷款：谁都能借，最低一万（身上什么都没有也批），最高一百万。 */
    public static final long LOAN_MIN = 10_000L;
    public static final long LOAN_MAX = 1_000_000L;
    /** 借出来多少天必须还清，超了算逾期，信用分掉档。 */
    public static final int LOAN_TERM_DAYS = 14;
    /** 日息区间：0.1% ~ 2%，按信用分在区间里定价，信用越好越便宜。 */
    public static final double LOAN_MIN_RATE = 0.001;
    public static final double LOAN_MAX_RATE = 0.02;
    /** 借款按钮的 id 偏移：真实 id = LOAN_ID_BASE + 金额，金额上限一百万。 */
    public static final int LOAN_ID_BASE = 1_000_000;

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
        if (version < 6) {
            // v6：老存档补上 MSW 银行 / MSW 有限公司两只股票，价格照基准价开盘
            boolean hasBank = false, hasLtd = false;
            for (Stock s : stocks) {
                if ("msw_bank".equals(s.id)) hasBank = true;
                if ("msw_ltd".equals(s.id)) hasLtd = true;
            }
            if (!hasBank) addStock("msw_bank", "MSW银行", StockProfile.STABLE);
            if (!hasLtd) addStock("msw_ltd", "MSW有限公司", StockProfile.BALANCED);
        }
        if (version < 7) {
            // v7：加信用分与贷款。老玩家没有“首次进服”记录，按已有资产认一个资历，
            // 免得一上线资历是 0、额度只剩最低档；真的空手号就从今天算起。
            int day = (int) lastDay;
            for (PlayerData pd : players.values()) {
                if (pd.firstDay > 0) continue;
                boolean established = pd.points > 0 || pd.cardTotal() > 0 || !pd.holdings.isEmpty();
                pd.firstDay = established ? Math.max(0, day - 30) : day;
            }
        }
        if (version < 8) {
            // v8：加新闻。老存档不补算升级前的新闻，直接从今天开始，
            // 免得一进服就看到一只票莫名其妙跳了十几个点。
            newsAppliedDay = (int) lastDay;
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
        addStock("msw_bank", "MSW银行", StockProfile.STABLE);
        addStock("msw_ltd", "MSW有限公司", StockProfile.BALANCED);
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
        // 1) 股票随机波动；但当天有新闻砸中的票只走新闻，不再叠加随机游走
        for (Stock s : stocks) s.prevPrice = s.price;
        java.util.Set<String> shocked = applyNews((int) lastDay);
        for (Stock s : stocks) {
            if (!shocked.contains(s.id)) randomWalk(s);
        }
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
        // 3) 贷款：每天按日息记一次复利；过了还款日还没还清就标逾期（只记一次，信用分跟着掉）
        int today = (int) lastDay;
        for (PlayerData pd : players.values()) {
            if (pd.firstDay <= 0) pd.firstDay = today;
            if (pd.loanOwed <= 0) continue;
            long interest = Math.round(pd.loanOwed * pd.loanRate);
            pd.loanOwed = Math.max(pd.loanOwed + 1, pd.loanOwed + interest);
            if (today > pd.loanDueDay && !pd.loanOverdue) {
                pd.loanOverdue = true;
                pd.loansOverdue++;
            }
        }
        // 4) 把最新数据推给所有在线玩家（打开界面时可实时刷新）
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

    /**
     * 新闻兑现：前一天的两条新闻，今天开盘直接体现在股价上。
     * 新闻只按天号确定性生成，所以不存内容，只记 newsAppliedDay（结算到哪天了）；
     * 新闻影响的票当天跳过随机游走，免得 ±16% 的新闻被随机波动冲淡。
     * 返回被新闻影响过的股票 id，调用方据此跳过随机游走。
     */
    private java.util.Set<String> applyNews(int today) {
        java.util.Set<String> shocked = new java.util.HashSet<>();
        if (newsAppliedDay >= today) return shocked;
        int newsDay = today - 1;
        if (newsDay >= 0) {
            for (int idx : NewsPool.forDay(newsDay)) {
                NewsPool.Item it = NewsPool.get(idx);
                if (it.stock() < 0 || it.pct() == 0.0) continue;
                Stock s = stockById(NewsPool.IDS[it.stock()]);
                if (s == null) continue;
                double p = s.price * (1.0 + it.pct());
                // 新闻可以越过当天的随机涨跌停，但仍受全局价格上下限约束，不能把价格打到负数
                s.price = Math.max(10.0, Math.min(1_000_000.0, p));
                // 新闻日不再继承前几天的情绪延续，免得旧行情叠加在新闻涨跌上
                s.moodDays = 0;
                s.moodDir = 0;
                s.pushClose(s.price);
                shocked.add(s.id);
            }
        }
        newsAppliedDay = today;
        return shocked;
    }

    private Stock stockById(String id) {
        for (Stock s : stocks) {
            if (s.id.equals(id)) return s;
        }
        return null;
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
        if (pd.firstDay <= 0) pd.firstDay = (int) lastDay;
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
        Credit cr = credit(pd);
        int daysLeft = pd.loanOwed > 0 ? Math.max(0, (int) (pd.loanDueDay - lastDay)) : 0;
        return new SyncPayload(pd.points, cardTotal, avgRate, payout, (int) lastDay, pd.qtyIdx, pd.cardQtyIdx,
                snapshots, holdings, cardCounts, cards, pd.cardIdx, noteCounts, buildBoards(pd),
                cr.score(), cr.limit(), cr.wealth(), cr.banking(), cr.activity(), cr.repayment(), cr.tenure(),
                pd.loanOwed, pd.loanRate, daysLeft, pd.loanOverdue);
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

    // ---------------- 信用分与贷款 ----------------

    /**
     * 信用评估：五个维度各自 0~100，再加权成一个 1~100 的总分。
     * 资产 30%、存款与卡面 20%、交易活跃 15%、还款记录 25%、资历 10%。
     * 空手新号也有底分（还款记录给中性 55），所以谁都能借到最低额度一万。
     */
    public record Credit(int score, int wealth, int banking, int activity, int repayment, int tenure, long limit) {
    }

    public Credit credit(PlayerData pd) {
        // 资产要把欠款扣掉：借到钱不等于变富，不然借一笔额度就能自己涨上去
        long net = Math.max(0L, totalAssets(pd) - pd.loanOwed);
        int wealth = scaleScore(net, 1_000_000_000L);
        int banking = bankingScore(pd);
        int activity = (int) Math.min(100L, Math.round(Math.sqrt(Math.max(0L, pd.trades)) * 10.0));
        int repayment = repaymentScore(pd);
        int tenure = tenureScore(pd);
        int raw = (int) Math.round(wealth * 0.30 + banking * 0.20 + activity * 0.15
                + repayment * 0.25 + tenure * 0.10);
        int score = Math.max(1, Math.min(100, raw));
        return new Credit(score, wealth, banking, activity, repayment, tenure, limitFor(score));
    }

    /** 数量型维度按对数放大：1e9 封顶 100 分，一万资产大概 44 分。 */
    private static int scaleScore(long value, long cap) {
        if (value <= 0) return 0;
        double t = Math.log10(value + 1) / Math.log10(cap + 1);
        return (int) Math.round(Math.min(1.0, t) * 100);
    }

    /** 存款维度：最高卡面档位占一半，卡内余额占一半。没卡就是 0 分。 */
    private int bankingScore(PlayerData pd) {
        if (pd.cards == null || pd.cards.isEmpty()) return 0;
        int best = -1;
        for (CardAccount c : pd.cards) best = Math.max(best, c.skin);
        int tierPart = Math.min(100, (best + 1) * 12);
        int cashPart = scaleScore(pd.cardTotal(), 1_000_000_000L);
        return Math.min(100, (int) Math.round(tierPart * 0.5 + cashPart * 0.5));
    }

    /** 还款记录：没借过给中性 55，借过就按按时还清的比例算。 */
    private static int repaymentScore(PlayerData pd) {
        int repaid = pd.loansRepaid;
        int overdue = pd.loansOverdue;
        if (repaid + overdue <= 0) return 55;
        int score = (int) Math.round(repaid * 100.0 / (repaid + overdue));
        // 眼下正逾期的这笔还没记进 loansOverdue，先扣一截，别让信用看起来还很干净
        if (pd.loanOverdue) score = Math.max(10, score - 25);
        return Math.max(0, Math.min(100, score));
    }

    /** 资历：在本服满 30 天算满分。 */
    private int tenureScore(PlayerData pd) {
        if (pd.firstDay <= 0) return 0;
        long days = Math.max(0L, lastDay - pd.firstDay);
        return (int) Math.min(100L, days * 100L / 30L);
    }

    /**
     * 额度按信用分指数增长：1 分 = 1 万，50 分 ≈ 10 万，100 分 = 100 万，
     * 取整到 1000 的整数倍，永远不低于一万、不超过一百万。
     */
    public static long limitFor(int score) {
        double limit = LOAN_MIN * Math.pow(100.0, (score - 1) / 99.0);
        long rounded = Math.round(limit / 1000.0) * 1000L;
        return Math.max(LOAN_MIN, Math.min(LOAN_MAX, rounded));
    }

    /** 按信用分定价的日息：满分 0.1%，一分 2%，中间线性，再上下浮动 3%。 */
    private double rateFor(int score) {
        double base = LOAN_MAX_RATE - (LOAN_MAX_RATE - LOAN_MIN_RATE) * (score - 1) / 99.0;
        double jitter = 1.0 + (random.nextDouble() - 0.5) * 0.06;
        return Math.max(LOAN_MIN_RATE, Math.min(LOAN_MAX_RATE, base * jitter));
    }

    /** 放款：金额不填（0）就按当前额度顶格借。钱直接进积分，当天开始计息。 */
    public void takeLoan(ServerPlayer player, PlayerData pd, long amount) {
        Credit cr = credit(pd);
        if (pd.loanOwed > 0) {
            msg(player, Component.translatable("stockmarket.msg.loan.have", n(pd.loanOwed)));
            return;
        }
        long want = amount <= 0 ? cr.limit() : amount;
        if (want < LOAN_MIN) {
            msg(player, Component.translatable("stockmarket.msg.loan.min", n(LOAN_MIN)));
            return;
        }
        if (want > cr.limit()) {
            msg(player, Component.translatable("stockmarket.msg.loan.over", n(cr.limit()), cr.score()));
            return;
        }
        pd.loanOwed = want;
        pd.loanStartDay = lastDay;
        pd.loanDueDay = lastDay + LOAN_TERM_DAYS;
        pd.loanRate = rateFor(cr.score());
        pd.loanOverdue = false;
        pd.points += want;
        msg(player, Component.translatable("stockmarket.msg.loan.ok", n(want),
                String.format(java.util.Locale.ROOT, "%.2f%%", pd.loanRate * 100), LOAN_TERM_DAYS));
        checkAdvancements(player, pd);
    }

    /** 还款：有多少先还多少，还清这笔就算一次按时履约（逾期过的照旧记账）。 */
    public void repayLoan(ServerPlayer player, PlayerData pd) {
        if (pd.loanOwed <= 0) {
            msg(player, Component.translatable("stockmarket.msg.loan.none"));
            return;
        }
        long pay = Math.min(pd.points, pd.loanOwed);
        if (pay <= 0) {
            msg(player, Component.translatable("stockmarket.msg.loan.poor", n(pd.loanOwed)));
            return;
        }
        pd.points -= pay;
        pd.loanOwed -= pay;
        if (pd.loanOwed <= 0) {
            pd.loanOwed = 0;
            pd.loanRate = 0;
            pd.loanDueDay = 0;
            pd.loanStartDay = 0;
            if (!pd.loanOverdue) pd.loansRepaid++;
            else pd.loanOverdue = false;
            msg(player, Component.translatable("stockmarket.msg.loan.clear", n(pay)));
            checkAdvancements(player, pd);
        } else {
            msg(player, Component.translatable("stockmarket.msg.loan.part", n(pay), n(pd.loanOwed)));
        }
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
            changeSkin(player, pd, id - 600);
        } else if (id == 607) {
            changeSkin(player, pd, -1);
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
        } else if (id == 9801) {
            repayLoan(player, pd);
        } else if (id >= LOAN_ID_BASE && id < LOAN_ID_BASE + LOAN_MAX + 1) {
            // 借钱：金额直接编进按钮 id（LOAN_ID_BASE + 金额），省得再开一个输入包
            takeLoan(player, pd, id - LOAN_ID_BASE);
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
        pd.trades++;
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
        pd.trades++;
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
        if (stack.isEmpty() || number == null) return false;
        // 卡面换过之后实体卡就是对应档位的物品，所以七种卡面物品都算“真卡”，认卡号不认物品
        boolean isCard = stack.is(ModItems.MUSANG_CARD.get()) || stack.getItem() instanceof BankCardItem;
        return isCard && number.equals(stack.get(ModDataComponents.CARD_NUMBER.get()));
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

    /** 补卡：实体卡掉了（死亡掉落之类）花 10000 积分补一张，卡号密码余额全都还在，卡面照旧。 */
    public void reissueCard(ServerPlayer player, PlayerData pd, int idx) {
        if (idx < 0 || idx >= pd.cards.size()) return;
        CardAccount c = pd.cards.get(idx);
        if (countCardItems(player, c.number) > 0) {
            msg(player, Component.translatable("stockmarket.msg.card.still_held", c.pretty()));
            return;
        }
        Item card = cardItemFor(c.skin);
        if (capacityFor(player, card) < 1) {
            msg(player, Component.translatable("stockmarket.msg.card.room", "1", itemName(card)));
            return;
        }
        if (pd.points < REISSUE_FEE) {
            msg(player, Component.translatable("stockmarket.msg.card.reissue_fee", n(REISSUE_FEE), c.pretty()));
            return;
        }
        pd.points -= REISSUE_FEE;
        giveCard(player, c);
        msg(player, Component.translatable("stockmarket.msg.card.reissued", c.pretty(), n(REISSUE_FEE)));
    }

    /** 卡面对应的物品：-1 是默认猫山王卡，0..6 是七档卡面。 */
    public static Item cardItemFor(int skin) {
        if (skin >= 0 && skin < ModItems.CARD_ITEMS.length) return ModItems.CARD_ITEMS[skin].get();
        return ModItems.MUSANG_CARD.get();
    }

    private static void giveCard(ServerPlayer player, CardAccount c) {
        ItemStack stack = new ItemStack(cardItemFor(c.skin));
        stack.set(ModDataComponents.CARD_NUMBER.get(), c.number);
        stack.set(ModDataComponents.CARD_PIN.get(), c.pin);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        syncInventory(player);
    }

    /**
     * 把身上这张实体卡换成另一档卡面：找卡号一致的卡，同一个格子换成新物品，
     * 卡号密码组件原样写回去，钱一分不动。
     */
    private static boolean swapCardSkin(ServerPlayer player, CardAccount c, int newSkin) {
        Item target = cardItemFor(newSkin);
        boolean swapped = false;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack old = player.getInventory().items.get(i);
            if (!isCardOf(old, c.number)) continue;
            ItemStack next = new ItemStack(target);
            next.set(ModDataComponents.CARD_NUMBER.get(), c.number);
            next.set(ModDataComponents.CARD_PIN.get(), c.pin);
            player.getInventory().items.set(i, next);
            swapped = true;
        }
        for (int i = 0; i < player.getInventory().offhand.size(); i++) {
            ItemStack old = player.getInventory().offhand.get(i);
            if (!isCardOf(old, c.number)) continue;
            ItemStack next = new ItemStack(target);
            next.set(ModDataComponents.CARD_NUMBER.get(), c.number);
            next.set(ModDataComponents.CARD_PIN.get(), c.pin);
            player.getInventory().offhand.set(i, next);
            swapped = true;
        }
        if (swapped) syncInventory(player);
        return swapped;
    }

    /**
     * 换卡面：存款达到门槛后花 1000 积分，把选中的这张卡换成对应卡面；
     * 换回默认猫山王卡面免费。卡号、密码、余额、利息记录全部不动。
     */
    public void changeSkin(ServerPlayer player, PlayerData pd, int tierIdx) {
        CardAccount c = selected(pd);
        if (!requireCard(player, c)) return;
        if (tierIdx < 0) {
            if (c.skin < 0) {
                msg(player, Component.translatable("stockmarket.msg.card.skin_default_already", c.pretty()));
                return;
            }
            if (swapCardSkin(player, c, -1)) {
                c.skin = -1;
                msg(player, Component.translatable("stockmarket.msg.card.skin_default", c.pretty()));
                checkAdvancements(player, pd);
            }
            return;
        }
        if (tierIdx >= CardTier.values().length) return;
        CardTier tier = CardTier.values()[tierIdx];
        Component cardName = Component.translatable("item.stockmarket." + tier.id);
        if (c.skin == tierIdx) {
            msg(player, Component.translatable("stockmarket.msg.card.skin_same", c.pretty(), cardName));
            return;
        }
        if (pd.cardTotal() < tier.cost) {
            msg(player, Component.translatable("stockmarket.msg.card.threshold", cardName, n(tier.cost)));
            return;
        }
        if (pd.points < SKIN_FEE) {
            msg(player, Component.translatable("stockmarket.msg.card.skin_fee", cardName, n(SKIN_FEE)));
            return;
        }
        if (!swapCardSkin(player, c, tierIdx)) return;
        pd.points -= SKIN_FEE;
        c.skin = tierIdx;
        msg(player, Component.translatable("stockmarket.msg.card.skin_changed", c.pretty(), cardName, n(SKIN_FEE)));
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
