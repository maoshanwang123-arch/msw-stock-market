package com.example.stockmarket.client;

import com.example.stockmarket.data.CardTier;
import com.example.stockmarket.data.StockMarketData;
import com.example.stockmarket.data.StockProfile;
import com.example.stockmarket.item.ModItems;
import com.example.stockmarket.item.NoteItem;
import com.example.stockmarket.menu.StockMenu;
import com.example.stockmarket.network.SyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 自绘界面：340×260 宽版面板，五页签，暗色玻璃 + 金色描边。
 * 不使用原版 Button，点击靠 hotspot 判定，视觉区域和命中区域严格一致。
 * 全部文案走语言键，中英文自动切换。
 *
 * 性能约定：布局、译文、数字格式都不许每帧重算。
 * 只有「快照变了 / 切页签 / 进出详情 / 改语言 / 窗口尺寸变了」才失效重算，
 * 其余帧只做纯绘制；背景不走原版模糊，改成一层纯色压暗。
 */
public class StockScreen extends AbstractContainerScreen<StockMenu> {
    private static final int PANEL_W = 340;
    private static final int PANEL_H = 260;
    /** 排行行里名字能用的宽度：从 x+30 到 x+322。 */
    private static final int RANK_NAME_W = 292;

    /** 排行榜名字列可用宽度：从 x+34 到 x+322。 */
    private static final int BOARD_NAME_W = 288;

    private static final int GOLD = 0xFFE7BC68;
    private static final int GOLD_TEXT = 0xFFF6DEA9;
    private static final int TEXT = 0xFFEDEFF3;
    private static final int SUB = 0xFF9FA7B3;
    private static final int MUTE = 0xFF6C7480;
    private static final int UP = 0xFF56D98D;
    private static final int DOWN = 0xFFFF6E6E;
    private static final int SOFT_GREEN = 0xFF9FE7A9;

    private static final int PANEL_TOP = 0xF2151A23;
    private static final int PANEL_BOT = 0xF206090E;
    private static final int PANEL_EDGE = 0x1FFFFFFF;
    private static final int HAIRLINE = 0x14FFFFFF;
    private static final int CARD_FILL = 0x0AFFFFFF;
    private static final int CARD_EDGE = 0x16FFFFFF;
    private static final int ZEBRA = 0x06FFFFFF;
    private static final int HOVER = 0x14FFFFFF;
    private static final int DIM = 0x6E000000;
    private static final int SURFACE = 0x0DFFFFFF;
    private static final int SURFACE_EDGE = 0x14FFFFFF;

    /** 圆角：面板 12、卡片 10、按钮 8、胶囊 7。 */
    private static final int R_PANEL = 12;
    private static final int R_CARD = 10;
    private static final int R_BTN = 8;
    private static final int R_PILL = 7;

    private enum Style { TAB, PILL, PRIMARY, SECONDARY, DANGER, QUIET }

    private record Btn(int id, int x, int y, int w, int h, String label, Style style,
                       boolean enabled, boolean selected) {
    }

    /** 当前打开的应用；-1 = 还在桌面（图标网格）。 */
    private int currentTab = -1;
    /** true = 从 ATM 机打开：桌面上只有银行卡和猫山王两个应用。 */
    private final boolean atmMode;
    /** 终端桌面：行情、兑换、账户、排行。 */
    private static final int[] TERMINAL_APPS = {0, 1, 2, 4};
    /** ATM 桌面：银行卡、猫山王卡。 */
    private static final int[] ATM_APPS = {6, 7};
    /** 桌面格子：三列，宽 100 高 66，一行三个刚好铺满内宽。 */
    private static final int TILE_W = 100;
    private static final int TILE_H = 66;
    /** 猫山王应用里正在输的密码。 */
    private String pinBuf = "";
    /** 当前这张卡是否已经用密码解锁：换卡、返回桌面都会重新锁上。 */
    private boolean unlocked = false;
    /** 密码输错之类的红字提示，下一次按键就清掉。 */
    private String pinMsg = "";
    /** 排行榜页里选中的榜单，0 股票市值 / 1 积分 / 2 存款 / 3 昨日盈利 / 4 昨日亏损。 */
    private int boardIdx = 0;
    /** 股票页里点开的那只股票，-1 表示还在列表页。 */
    private int detailIdx = -1;
    private final List<Btn> btns = new ArrayList<>();

    // ------------------------------------------------------------------ 缓存
    private final Map<String, String> trCache = new HashMap<>();
    private String langKey;
    private boolean layoutDirty = true;
    private int builtLeft = Integer.MIN_VALUE;
    private int builtTop = Integer.MIN_VALUE;

    private View view;
    private SyncPayload viewSnap;
    /** 桌面图标缓存：物品栈建一次就够了，别每帧 new。 */
    private final Map<Integer, ItemStack> iconCache = new HashMap<>();

    private String[] itemNames;
    private String[] cardNames;
    private String[] cardCosts;
    private String[] rateBuy;
    private String[] rateSell;

    private static final class View {
        String[] name;
        int[] nameW;
        String[] price;
        String[] hold;
        String[] chg;
        int[] chgColor;
        String[] prevClose;
        /** 全服持股排行：每只股票三行（名字、数量）以及右侧说明文案。 */
        String[][] rankName;
        String[][] rankQty;
        String[] rankNote;
        int[] rankMe;
        /** 排行榜页：五个榜单的名字列、数值列、自己所在行、底部我的名次文案。 */
        String[][] boardName;
        String[][] boardValue;
        int[] boardMine;
        String[] boardFoot;
        String savings;
        String points;
        String savingsRaw;
        String pointsRaw;
        String assets;
        String rate;
        String payout;
        String next;
    }

    public StockScreen(StockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = PANEL_W;
        this.imageHeight = PANEL_H;
        this.atmMode = menu.isAtm();
    }

    @Override
    protected void init() {
        super.init();
        // 小窗口 / 大 GUI 缩放时，面板比可视高度还高：贴左上角，至少保证按钮不被切掉
        this.leftPos = Math.max(0, Math.min(this.leftPos, Math.max(0, this.width - PANEL_W)));
        this.topPos = Math.max(0, Math.min(this.topPos, Math.max(0, this.height - PANEL_H)));
        btns.clear();
        layoutDirty = true;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    /**
     * 跳过原版的菜单模糊与背景贴图，改成一层纯色压暗。
     * 注意：父类的 renderBackground 内部同时调用了 renderBg，整个重写就必须自己补上这一步，
     * 否则面板永远不会被绘制，界面会一片空白。
     */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, DIM);
        this.renderBg(g, partialTick, mouseX, mouseY);
    }

    // ---------------------------------------------------------------- 布局

    private void btn(int id, int x, int y, int w, int h, String label, Style style, boolean enabled, boolean selected) {
        btns.add(new Btn(id, this.leftPos + x, this.topPos + y, w, h, label, style, enabled, selected));
    }

    private void rebuild() {
        btns.clear();
        if (currentTab < 0) {
            layoutHome();
            return;
        }
        btn(9050, 12, 34, 22, 20, "‹", Style.PILL, true, false);
        SyncPayload s = StockClientState.snapshot;
        switch (currentTab) {
            case 0 -> layoutMarket(s);
            case 1 -> layoutExchange(s);
            case 2 -> {
            }
            case 4 -> layoutBoard(s);
            case 6 -> layoutCards(s);
            case 7 -> layoutMusang(s);
            default -> {
            }
        }
    }

    /** 桌面：图标网格，点图标进应用；别的模组挂上来的应用排在自带应用后面。 */
    private void layoutHome() {
        int[] apps = atmMode ? ATM_APPS : TERMINAL_APPS;
        int reg = TabletAppRegistry.count(atmMode);
        int total = apps.length + reg;
        for (int i = 0; i < apps.length; i++) {
            int[] p = tilePos(i, total);
            btn(9100 + apps[i], p[0], p[1], TILE_W, TILE_H, "", Style.QUIET, true, false);
        }
        for (int j = 0; j < reg; j++) {
            int[] p = tilePos(apps.length + j, total);
            btn(9600 + j, p[0], p[1], TILE_W, TILE_H, "", Style.QUIET, true, false);
        }
    }

    /** 一行三个，最多两行；只有一行时往下挪一点，别贴着标题。 */
    private static int[] tilePos(int i, int total) {
        int rows = Math.max(1, (total + 2) / 3);
        int base = rows <= 1 ? 104 : 74;
        return new int[]{16 + (i % 3) * 106, base + (i / 3) * 74};
    }

    private static String appKey(int app) {
        return switch (app) {
            case 0 -> "stockmarket.app.market";
            case 1 -> "stockmarket.app.exchange";
            case 2 -> "stockmarket.app.account";
            case 4 -> "stockmarket.app.board";
            case 6 -> "stockmarket.app.cards";
            default -> "stockmarket.app.musang";
        };
    }

    private static String appSubKey(int app) {
        return appKey(app) + ".sub";
    }

    private void layoutMarket(SyncPayload s) {
        if (s != null && detailIdx >= 0 && detailIdx < s.stocks().size()) {
            layoutDetail(s);
            return;
        }
        for (int i = 0; i < StockMarketData.QTY_LABELS.length; i++) {
            btn(10 + i, 12 + i * 78, 70, 72, 14, tr(StockMarketData.QTY_LABELS[i]), Style.PILL,
                    true, s != null && s.qtyIdx() == i);
        }
        if (s == null) return;
        int n = Math.min(6, s.stocks().size());
        for (int i = 0; i < n; i++) {
            btn(9300 + i, 10, 88 + i * 24, PANEL_W - 20, 22, "", Style.QUIET, true, false);
        }
    }

    private void layoutDetail(SyncPayload s) {
        SyncPayload.StockSnapshot st = s.stocks().get(detailIdx);
        btn(9400, 12, 62, 22, 14, "‹", Style.PILL, true, false);
        for (int i = 0; i < StockMarketData.QTY_LABELS.length; i++) {
            btn(10 + i, 12 + i * 78, 199, 72, 14, tr(StockMarketData.QTY_LABELS[i]), Style.PILL,
                    true, s.qtyIdx() == i);
        }
        btn(100 + detailIdx, 16, 217, 148, 20, tr("stockmarket.buy"), Style.PRIMARY,
                st.price() >= StockMarketData.MIN_BUY_PRICE, false);
        long hold = detailIdx < s.holdings().length ? s.holdings()[detailIdx] : 0;
        btn(200 + detailIdx, 180, 217, 148, 20, tr("stockmarket.sell"), Style.DANGER, hold > 0, false);
    }

    private void layoutExchange(SyncPayload s) {
        for (int i = 0; i < StockMarketData.EXCHANGE_ITEMS.length; i++) {
            int rowA = 78 + i * 11;
            int rowB = 166 + i * 11;
            // 上面一张是「物品 → 积分」，按钮必须是换积分；下面一张是「积分 → 物品」，按钮必须是买物品。
            // 早先两行 id 和文案整体装反了：点上面的「买1个」会扣积分给物品，和旁边显示的回收价对不上。
            btn(300 + i, 244, rowA - 1, 38, 12, tr("stockmarket.exchange.sell1"), Style.QUIET, true, false);
            btn(320 + i, 286, rowA - 1, 42, 12, tr("stockmarket.exchange.sellall"), Style.QUIET, true, false);
            btn(400 + i, 244, rowB - 1, 38, 12, tr("stockmarket.exchange.buy1"), Style.QUIET, true, false);
            btn(420 + i, 286, rowB - 1, 42, 12, tr("stockmarket.exchange.buyall"), Style.QUIET, true, false);
        }
    }

    /** 银行卡应用：七张装饰卡，卡内余额到门槛就能免费领。 */
    private void layoutCards(SyncPayload s) {
        long balance = s == null ? 0 : s.savings();
        CardTier[] tiers = CardTier.values();
        for (int i = 0; i < tiers.length; i++) {
            boolean ok = balance >= tiers[i].cost;
            btn(600 + i, 264, 68 + i * 18 + 1, 64, 15,
                    tr(ok ? "stockmarket.card.claim" : "stockmarket.card.locked"), Style.SECONDARY, ok, false);
        }
        // 办卡：密码在银行卡页直接敲，按钮 id 里带着这四位
        int pin = pinBuf.length() == 4 ? Integer.parseInt(pinBuf) : 0;
        btn(20000 + pin, 136, 212, 76, 16, tr("stockmarket.musang.open"), Style.PRIMARY,
                pinBuf.length() == 4, false);
    }

    /** 猫山王应用：选卡 -> 输密码解锁 -> 存取 / 换积分票。 */
    private void layoutMusang(SyncPayload s) {
        if (s == null) return;
        int nc = Math.min(s.cards().size(), StockMarketData.MAX_CARDS);
        for (int i = 0; i < nc; i++) {
            btn(710 + i, 12 + i * 52, 60, 48, 16, "", Style.PILL, true, s.cardIdx() == i);
        }
        int pin = pinBuf.length() == 4 ? Integer.parseInt(pinBuf) : 0;
        btn(730, 112, 142, 56, 18, tr("stockmarket.musang.unlock"), Style.SECONDARY,
                pinBuf.length() == 4 && !unlocked, false);
        btn(20000 + pin, 172, 142, 74, 18, tr("stockmarket.musang.open"), Style.PRIMARY,
                pinBuf.length() == 4, false);
        btn(720 + s.cardIdx(), 250, 142, 66, 18, tr("stockmarket.musang.reissue"), Style.SECONDARY,
                !s.cards().isEmpty(), false);

        long balance = 0;
        if (!s.cards().isEmpty()) {
            int sel = Math.max(0, Math.min(s.cardIdx(), s.cards().size() - 1));
            balance = s.cards().get(sel).balance();
        }
        for (int i = 0; i < StockMarketData.CARD_QTY_LABELS.length; i++) {
            btn(30 + i, 12 + i * 78, 166, 74, 16, tr(StockMarketData.CARD_QTY_LABELS[i]), Style.PILL,
                    unlocked, s.cardQtyIdx() == i);
        }
        btn(670, 12, 188, 148, 20, tr("stockmarket.musang.deposit"), Style.PRIMARY,
                unlocked && s.points() > 0, false);
        btn(671, 180, 188, 148, 20, tr("stockmarket.musang.withdraw"), Style.SECONDARY,
                unlocked && balance > 0, false);
        btn(680, 12, 222, 58, 18, tr("stockmarket.note.in"), Style.SECONDARY, unlocked, false);
        for (int i = 0; i < ModItems.NOTE_VALUES.length; i++) {
            btn(681 + i, 75 + i * 63, 222, 58, 18,
                    tr("stockmarket.note.out") + NoteItem.shortValue(ModItems.NOTE_VALUES[i]),
                    Style.SECONDARY, unlocked, false);
        }
        btn(690, 264, 222, 58, 18, tr("stockmarket.note.cash"), Style.SECONDARY, true, false);
    }

    private void layoutBoard(SyncPayload s) {
        int nb = s == null || s.boards() == null ? 0 : s.boards().size();
        for (int i = 0; i < nb; i++) {
            btn(9500 + i, 12 + i * 62, 64, 58, 16,
                    tr("stockmarket.board." + StockMarketData.BOARD_KEYS[i]), Style.PILL, true, boardIdx == i);
        }
    }

    // ---------------------------------------------------------------- 缓存维护

    private void syncCaches() {
        String lang = this.minecraft == null ? null : this.minecraft.getLanguageManager().getSelected();
        if (!Objects.equals(lang, langKey)) {
            langKey = lang;
            trCache.clear();
            itemNames = null;
            cardNames = null;
            cardCosts = null;
            rateBuy = null;
            rateSell = null;
            view = null;
            viewSnap = null;
            layoutDirty = true;
        }
        SyncPayload s = StockClientState.snapshot;
        if (s != viewSnap) {
            viewSnap = s;
            view = buildView(s);
            layoutDirty = true;
        }
        if (layoutDirty || builtLeft != this.leftPos || builtTop != this.topPos) {
            rebuild();
            builtLeft = this.leftPos;
            builtTop = this.topPos;
            layoutDirty = false;
        }
    }

    private View buildView(SyncPayload s) {
        if (s == null) return null;
        View v = new View();
        int n = s.stocks().size();
        v.name = new String[n];
        v.nameW = new int[n];
        v.price = new String[n];
        v.hold = new String[n];
        v.chg = new String[n];
        v.chgColor = new int[n];
        v.prevClose = new String[n];
        v.rankName = new String[n][];
        v.rankQty = new String[n][];
        v.rankNote = new String[n];
        v.rankMe = new int[n];
        for (int i = 0; i < n; i++) {
            SyncPayload.StockSnapshot st = s.stocks().get(i);
            long hold = i < s.holdings().length ? s.holdings()[i] : 0;
            v.name[i] = stockName(st);
            v.nameW[i] = this.font.width(v.name[i]);
            v.price[i] = fmtPrice(st.price());
            v.hold[i] = Component.translatable("stockmarket.holding", fmt(hold)).getString();
            v.prevClose[i] = Component.translatable("stockmarket.prev_close", fmtPrice(st.prevPrice())).getString();
            fillRank(v, i, st);
            double change = st.prevPrice() > 0 ? (st.price() - st.prevPrice()) / st.prevPrice() * 100.0 : 0.0;
            double abs = Math.abs(change);
            double limit = StockProfile.byName(st.tag()).limit;
            boolean pegged = st.prevPrice() > 0 && (st.price() >= st.prevPrice() * (1 + limit) - 1e-6
                    || st.price() <= st.prevPrice() * (1 - limit) + 1e-6);
            String arrow = change > 0.001 ? "▲" : (change < -0.001 ? "▼" : "—");
            // 贴板的按板宽显示（比如 22.0%），没贴板但刚好差一点点的保留两位，别让 15.96% 冒充跌停
            String pctFmt = (abs >= limit * 100 - 0.1 && !pegged) ? "%.2f%%" : "%.1f%%";
            v.chg[i] = arrow + String.format(Locale.ROOT, pctFmt, abs);
            v.chgColor[i] = change > 0.001 ? UP : (change < -0.001 ? DOWN : MUTE);
        }
        v.savings = shortNum(s.savings());
        v.points = shortNum(s.points());
        v.savingsRaw = fmt(s.savings());
        v.pointsRaw = fmt(s.points());
        long assets = s.points() + s.savings();
        for (int i = 0; i < n && i < s.holdings().length; i++) {
            assets += Math.round(s.stocks().get(i).price() * s.holdings()[i]);
        }
        v.assets = fmt(assets);
        v.rate = String.format(Locale.ROOT, "%.3f%%", s.lastInterest() * 100);
        v.payout = "+" + fmt(s.lastPayout());
        v.next = "+" + fmt(Math.round(s.savings() * s.lastInterest()));

        List<SyncPayload.Board> boards = s.boards();
        int nb = boards == null ? 0 : boards.size();
        v.boardName = new String[nb][];
        v.boardValue = new String[nb][];
        v.boardMine = new int[nb];
        v.boardFoot = new String[nb];
        for (int b = 0; b < nb; b++) {
            SyncPayload.Board bd = boards.get(b);
            String[] bn = bd.names() == null ? new String[0] : bd.names();
            long[] bv = bd.values() == null ? new long[0] : bd.values();
            int k = bn.length;
            v.boardName[b] = new String[k];
            v.boardValue[b] = new String[k];
            for (int r = 0; r < k; r++) {
                String txt = shortNum(r < bv.length ? bv[r] : 0L);
                v.boardValue[b][r] = txt;
                v.boardName[b][r] = clip(bn[r] == null ? "" : bn[r], BOARD_NAME_W - this.font.width(txt) - 8);
            }
            v.boardMine[b] = bd.myPos();
            if (bd.total() <= 0) {
                v.boardFoot[b] = tr("stockmarket.board.empty");
            } else {
                v.boardFoot[b] = bd.myRank() > 0
                        ? Component.translatable("stockmarket.board.mine", bd.myRank(), bd.total()).getString()
                        : Component.translatable("stockmarket.board.none").getString();
            }
        }
        return v;
    }

    /** 排行文案全部预格式化：绘制时只贴字符串，不再算宽度和数字。 */
    private void fillRank(View v, int i, SyncPayload.StockSnapshot st) {
        String[] rn = st.rankNames() == null ? new String[0] : st.rankNames();
        long[] rq = st.rankQty() == null ? new long[0] : st.rankQty();
        int k = Math.min(StockMarketData.TOP_HOLDERS, rn.length);
        String[] names = new String[k];
        String[] qtys = new String[k];
        for (int j = 0; j < k; j++) {
            qtys[j] = fmt(j < rq.length ? rq[j] : 0L);
            names[j] = clip(rn[j] == null ? "" : rn[j], RANK_NAME_W - this.font.width(qtys[j]) - 8);
        }
        v.rankName[i] = names;
        v.rankQty[i] = qtys;
        v.rankMe[i] = st.myPos();
        String note = st.rankHolders() <= 0
                ? Component.translatable("stockmarket.holdrank.none").getString()
                : Component.translatable("stockmarket.holdrank.count", st.rankHolders()).getString();
        if (st.myRank() > 0) {
            note = note + " · " + Component.translatable("stockmarket.holdrank.mine", st.myRank()).getString();
        }
        v.rankNote[i] = note;
    }

    /** 名字太长就截断加省略号，别压到右侧的数量。 */
    private String clip(String s, int maxW) {
        if (maxW <= 0 || this.font.width(s) <= maxW) return s;
        int lo = 0;
        while (lo < s.length() && this.font.width(s.substring(0, lo + 1) + "…") <= maxW) lo++;
        return lo <= 0 ? "…" : s.substring(0, lo) + "…";
    }

    private void ensureStatics() {
        if (itemNames != null) return;
        int ni = StockMarketData.EXCHANGE_ITEMS.length;
        itemNames = new String[ni];
        rateBuy = new String[ni];
        rateSell = new String[ni];
        for (int i = 0; i < ni; i++) {
            itemNames[i] = new ItemStack(StockMarketData.EXCHANGE_ITEMS[i]).getHoverName().getString();
            rateBuy[i] = fmt(StockMarketData.BUY_RATES[i]);
            rateSell[i] = fmt(StockMarketData.SELL_RATES[i]);
        }
        CardTier[] tiers = CardTier.values();
        cardNames = new String[tiers.length];
        cardCosts = new String[tiers.length];
        for (int i = 0; i < tiers.length; i++) {
            cardNames[i] = cardName(tiers[i]);
            cardCosts[i] = shortNum(tiers[i].cost);
        }
    }

    // ---------------------------------------------------------------- 绘制

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        syncCaches();
        ensureStatics();

        int x = this.leftPos;
        int y = this.topPos;

        // 面板：两层柔和投影 + 一圈亮边 + 竖向渐变，顶端再压一条高光
        roundFill(g, x - 6, y + 6, x + PANEL_W + 6, y + PANEL_H + 12, 0x16000000, R_PANEL + 4);
        roundFill(g, x - 2, y + 3, x + PANEL_W + 2, y + PANEL_H + 5, 0x22000000, R_PANEL + 2);
        roundFill(g, x, y, x + PANEL_W, y + PANEL_H, PANEL_EDGE, R_PANEL);
        gradRound(g, x + 1, y + 1, x + PANEL_W - 1, y + PANEL_H - 1, PANEL_TOP, PANEL_BOT, R_PANEL - 1);
        g.fill(x + R_PANEL, y + 1, x + PANEL_W - R_PANEL, y + 2, 0x18FFFFFF);

        // 标题：左边一根金色小竖条，右侧两个数据胶囊
        roundFill(g, x + 14, y + 11, x + 17, y + 23, GOLD, 2);
        g.drawString(this.font, tr(titleKey()), x + 22, y + 13, TEXT, false);

        View v = view;
        chip(g, x + 104, y + 8, 120, tr("stockmarket.header.savings"), v == null ? "—" : v.savings, TEXT);
        chip(g, x + 232, y + 8, 96, tr("stockmarket.header.points"), v == null ? "—" : v.points, SOFT_GREEN);

        g.fill(x + 12, y + 30, x + PANEL_W - 12, y + 31, HAIRLINE);
        // 应用顶栏：一块浅色底槽，左边返回胶囊、右边应用名，跟平板上的状态栏一个感觉
        roundFill(g, x + 12, y + 34, x + PANEL_W - 12, y + 54, 0x0CFFFFFF, R_PANEL - 2);
        roundBorder(g, x + 12, y + 34, x + PANEL_W - 12, y + 54, 0x10FFFFFF, R_PANEL - 2);
        if (currentTab >= 0) {
            g.drawString(this.font, tr(appKey(currentTab)), x + 44, y + 39, TEXT, false);
            right(g, tr("stockmarket.app.tap_back"), x + PANEL_W - 20, y + 39, MUTE);
        } else {
            g.drawString(this.font, tr(atmMode ? "stockmarket.app.home_atm" : "stockmarket.app.home"),
                    x + 14, y + 39, MUTE, false);
        }
        g.fill(x + 12, y + 58, x + PANEL_W - 12, y + 59, HAIRLINE);

        if (v == null && currentTab >= 0) {
            centered(g, tr("stockmarket.loading"), x + PANEL_W / 2, y + 130, SUB);
        } else {
            switch (currentTab) {
                case -1 -> drawHome(g, x, y, mouseX, mouseY);
                case 0 -> drawMarket(g, x, y, v, mouseX, mouseY);
                case 1 -> drawExchange(g, x, y);
                case 2 -> drawAccount(g, x, y, v);
                case 4 -> drawBoard(g, x, y, v);
                case 6 -> drawCards(g, x, y);
                case 7 -> drawMusang(g, x, y, v);
                default -> {
                }
            }
        }

        drawButtons(g, mouseX, mouseY);
        drawFooter(g, x, y);
    }

    private void drawMarket(GuiGraphics g, int x, int y, View v, int mx, int my) {
        if (detailIdx >= 0 && detailIdx < v.name.length) {
            drawDetail(g, x, y, v, detailIdx);
            return;
        }
        g.drawString(this.font, tr("stockmarket.qty"), x + 14, y + 60, MUTE, false);

        int n = Math.min(6, v.name.length);
        for (int i = 0; i < n; i++) {
            int rowY = y + 88 + i * 24;
            SyncPayload.StockSnapshot st = viewSnap.stocks().get(i);
            boolean canBuy = st.price() >= StockMarketData.MIN_BUY_PRICE;
            boolean hovered = mx >= x + 10 && mx <= x + PANEL_W - 10 && my >= rowY && my <= rowY + 22;

            int bg = hovered ? HOVER : (((i & 1) == 1) ? ZEBRA : 0);
            if (bg != 0) roundFill(g, x + 10, rowY, x + PANEL_W - 10, rowY + 22, bg, R_BTN);

            g.drawString(this.font, v.name[i], x + 16, rowY + 3, canBuy ? TEXT : 0xFFB9BDC4, false);
            badge(g, tagText(st.tag()), x + 16 + v.nameW[i] + 6, rowY + 2, tagColor(st.tag()));
            right(g, v.price[i], x + 302, rowY + 3, canBuy ? TEXT : DOWN);
            double limit = StockProfile.byName(st.tag()).limit;
            if (st.prevPrice() > 0 && st.price() >= st.prevPrice() * (1 + limit) - 1e-6) {
                right(g, tr("stockmarket.limit_up"), x + 264, rowY + 13, GOLD);
            } else if (st.prevPrice() > 0 && st.price() <= st.prevPrice() * (1 - limit) + 1e-6) {
                right(g, tr("stockmarket.limit_down"), x + 264, rowY + 13, DOWN);
            }
            right(g, "›", x + 322, rowY + 6, MUTE);

            g.drawString(this.font, v.hold[i], x + 16, rowY + 13, MUTE, false);
            right(g, v.chg[i], x + 322, rowY + 13, v.chgColor[i]);
        }
    }

    private void drawDetail(GuiGraphics g, int x, int y, View v, int idx) {
        SyncPayload.StockSnapshot st = viewSnap.stocks().get(idx);

        g.drawString(this.font, v.name[idx], x + 42, y + 64, TEXT, false);
        badge(g, tagText(st.tag()), x + 42 + v.nameW[idx] + 6, y + 63, tagColor(st.tag()));
        right(g, v.hold[idx], x + 322, y + 64, GOLD_TEXT);

        card(g, x + 12, y + 80, PANEL_W - 24, 60);
        drawCandles(g, x + 16, y + 84, PANEL_W - 32, 52, st.closes());

        // 全服持股排行：标题一行 + 前三名三行
        g.drawString(this.font, tr("stockmarket.holdrank"), x + 16, y + 144, GOLD, false);
        right(g, v.rankNote[idx], x + 322, y + 144, MUTE);
        String[] rn = v.rankName[idx];
        String[] rq = v.rankQty[idx];
        int me = v.rankMe[idx];
        for (int j = 0; j < rn.length; j++) {
            int ry = y + 154 + j * 10;
            boolean mine = j == me;
            g.drawString(this.font, String.valueOf(j + 1), x + 16, ry, mine ? GOLD : MUTE, false);
            g.drawString(this.font, rn[j], x + 30, ry, mine ? GOLD_TEXT : SUB, false);
            right(g, rq[j], x + 322, ry, mine ? GOLD_TEXT : TEXT);
        }

        // 价 / 昨收 / 涨跌幅挤在一行，省出来的空间给排行榜
        g.drawString(this.font, tr("stockmarket.price"), x + 16, y + 186, MUTE, false);
        g.drawString(this.font, v.price[idx], x + 46, y + 186, TEXT, false);
        double limit = StockProfile.byName(st.tag()).limit;
        if (st.prevPrice() > 0 && st.price() >= st.prevPrice() * (1 + limit) - 1e-6) {
            g.drawString(this.font, tr("stockmarket.limit_up"), x + 52 + this.font.width(v.price[idx]), y + 186, GOLD, false);
        } else if (st.prevPrice() > 0 && st.price() <= st.prevPrice() * (1 - limit) + 1e-6) {
            g.drawString(this.font, tr("stockmarket.limit_down"), x + 52 + this.font.width(v.price[idx]), y + 186, DOWN, false);
        }
        right(g, v.prevClose[idx], x + 252, y + 186, MUTE);
        right(g, v.chg[idx], x + 322, y + 186, v.chgColor[idx]);
    }

    private void drawCandles(GuiGraphics g, int x0, int y0, int w, int h, double[] closes) {
        if (closes == null || closes.length < 2) {
            centered(g, tr("stockmarket.chart.empty"), x0 + w / 2, y0 + h / 2 - 4, MUTE);
            return;
        }
        double min = closes[0];
        double max = closes[0];
        for (double c : closes) {
            min = Math.min(min, c);
            max = Math.max(max, c);
        }
        if (max - min < 1e-6) {
            max = max * 1.001 + 1;
            min = min * 0.999 - 1;
        }
        double pad = (max - min) * 0.08;
        min -= pad;
        max += pad;
        int innerTop = y0 + 4;
        int innerH = h - 10;

        for (int k = 0; k < 4; k++) {
            int yy = innerTop + innerH * k / 3;
            g.fill(x0, yy, x0 + w, yy + 1, HAIRLINE);
        }

        int count = closes.length;
        int step = Math.max(6, w / Math.max(1, count));
        int bw = Math.min(14, Math.max(2, step - 3));
        int x = x0 + 2;
        for (int i = 0; i < count && x + bw <= x0 + w - 2; i++) {
            double open = i > 0 ? closes[i - 1] : closes[i];
            double close = closes[i];
            int yo = valueY(open, min, max, innerTop, innerH);
            int yc = valueY(close, min, max, innerTop, innerH);
            int top = Math.min(yo, yc);
            int bot = Math.max(yo, yc);
            if (bot - top < 1) bot = top + 1;
            int color = close >= open ? UP : DOWN;
            g.fill(x + bw / 2, Math.max(innerTop, top - 3), x + bw / 2 + 1, Math.min(innerTop + innerH, bot + 3), color);
            g.fill(x, top, x + bw, bot, color);
            x += step;
        }

        priceTag(g, fmtPrice(max), x0 + w - 2, y0 + 2);
        priceTag(g, fmtPrice(min), x0 + w - 2, y0 + h - 12);
    }

    /** 图标右侧的极值价：加一层暗底，压在蜡烛上也能看清。 */
    private void priceTag(GuiGraphics g, String text, int rightX, int y) {
        int wd = this.font.width(text);
        g.fill(rightX - wd - 3, y - 1, rightX + 1, y + 9, 0x99000000);
        g.drawString(this.font, text, rightX - wd, y, MUTE, false);
    }

    private static int valueY(double v, double min, double max, int top, int h) {
        double t = (v - min) / (max - min);
        t = Math.max(0, Math.min(1, t));
        return top + (int) Math.round((1 - t) * h);
    }

    private void drawExchange(GuiGraphics g, int x, int y) {
        card(g, x + 12, y + 58, PANEL_W - 24, 86);
        g.drawString(this.font, tr("stockmarket.exchange.to_points"), x + 22, y + 64, GOLD, false);
        right(g, tr("stockmarket.exchange.to_points_note"), x + 320, y + 64, MUTE);

        card(g, x + 12, y + 146, PANEL_W - 24, 86);
        g.drawString(this.font, tr("stockmarket.exchange.to_items"), x + 22, y + 152, GOLD, false);
        right(g, tr("stockmarket.exchange.to_items_note"), x + 320, y + 152, MUTE);

        for (int i = 0; i < itemNames.length; i++) {
            int rowA = y + 78 + i * 11;
            int rowB = y + 166 + i * 11;
            if ((i & 1) == 1) {
                roundFill(g, x + 16, rowA - 1, x + PANEL_W - 16, rowA + 10, ZEBRA, 6);
                roundFill(g, x + 16, rowB - 1, x + PANEL_W - 16, rowB + 10, ZEBRA, 6);
            }
            g.drawString(this.font, itemNames[i], x + 24, rowA, SUB, false);
            right(g, rateSell[i], x + 236, rowA, 0xFFC9A96A);
            g.drawString(this.font, itemNames[i], x + 24, rowB, SUB, false);
            right(g, rateBuy[i], x + 236, rowB, 0xFFC9A96A);
        }
    }

    private void drawAccount(GuiGraphics g, int x, int y, View v) {
        if (v == null) return;
        card(g, x + 12, y + 58, PANEL_W - 24, 86);
        int row = y + 66;
        bankRow(g, x, row, tr("stockmarket.bank.savings"), v.savingsRaw, TEXT);
        bankRow(g, x, row + 13, tr("stockmarket.bank.rate"), v.rate, GOLD_TEXT);
        bankRow(g, x, row + 26, tr("stockmarket.bank.payout"), v.payout, SOFT_GREEN);
        bankRow(g, x, row + 39, tr("stockmarket.bank.tomorrow"), v.next, SUB);
        bankRow(g, x, row + 52, tr("stockmarket.bank.points"), v.pointsRaw, TEXT);
        bankRow(g, x, row + 65, tr("stockmarket.bank.assets"), v.assets, TEXT);

        g.drawString(this.font, tr("stockmarket.account.hint"), x + 14, y + 152, MUTE, false);
        g.drawString(this.font, tr("stockmarket.account.hint2"), x + 14, y + 164, MUTE, false);
    }

    private void bankRow(GuiGraphics g, int x, int rowY, String label, String value, int color) {
        g.drawString(this.font, label, x + 22, rowY, SUB, false);
        right(g, value, x + 320, rowY, color);
    }

    private void drawBoard(GuiGraphics g, int x, int y, View v) {
        if (v.boardName == null || v.boardName.length == 0) {
            centered(g, tr("stockmarket.board.empty"), x + PANEL_W / 2, y + 150, MUTE);
            return;
        }
        int b = Math.max(0, Math.min(boardIdx, v.boardName.length - 1));
        String[] nm = v.boardName[b];
        if (nm.length == 0) {
            centered(g, tr("stockmarket.board.empty"), x + PANEL_W / 2, y + 150, MUTE);
            return;
        }
        int me = v.boardMine[b];
        for (int r = 0; r < nm.length; r++) {
            int rowY = y + 88 + r * 15;
            boolean mine = r == me;
            if (mine) {
                roundFill(g, x + 10, rowY - 1, x + PANEL_W - 10, rowY + 13, 0x1FE7BC68, 6);
            } else if ((r & 1) == 1) {
                roundFill(g, x + 10, rowY - 1, x + PANEL_W - 10, rowY + 13, ZEBRA, 6);
            }
            g.drawString(this.font, String.valueOf(r + 1), x + 16, rowY, mine ? GOLD : MUTE, false);
            g.drawString(this.font, nm[r], x + 34, rowY, mine ? GOLD_TEXT : TEXT, false);
            right(g, v.boardValue[b][r], x + 322, rowY, mine ? GOLD_TEXT : SUB);
        }
    }

    /** 银行卡应用：七张装饰卡，写完门槛和已领数量，底下是办卡的密码框。 */
    private void drawCards(GuiGraphics g, int x, int y) {
        g.drawString(this.font, tr("stockmarket.cards.hint"), x + 14, y + 60, MUTE, false);
        long balance = viewSnap == null ? 0 : viewSnap.savings();
        int[] counts = viewSnap == null ? null : viewSnap.cardCounts();
        CardTier[] tiers = CardTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int rowY = y + 68 + i * 18;
            if ((i & 1) == 1) roundFill(g, x + 10, rowY, x + PANEL_W - 10, rowY + 17, ZEBRA, R_BTN);
            boolean ok = balance >= tiers[i].cost;
            String name = clip(cardNames[i], 96);
            g.drawString(this.font, name, x + 16, rowY + 5, ok ? tierColor(i) : 0xFF7F858F, false);
            int gateX = x + 16 + this.font.width(name) + 8;
            String gate = tr("stockmarket.cards.gate") + " " + shortNum(tiers[i].cost);
            g.drawString(this.font, clip(gate, 250 - gateX), gateX, rowY + 5, SUB, false);
            int owned = counts != null && i < counts.length ? counts[i] : 0;
            if (owned > 0) right(g, "×" + owned, x + 256, rowY + 5, GOLD_TEXT);
        }

        // 办卡区：一条发丝线 + 四位密码槽 + 办卡按钮 + 工本费
        g.fill(x + 10, y + 198, x + PANEL_W - 10, y + 199, 0x22FFFFFF);
        g.drawString(this.font, tr("stockmarket.musang.pin_hint"), x + 12, y + 201, MUTE, false);
        pinField(g, x + 12, y + 212, 116);
        right(g, tr("stockmarket.cards.fee") + " " + shortNum(StockMarketData.CARD_FEE), x + 322, y + 216, SUB);
    }

    /**
     * 四位密码输入框：四个凹槽 + 光标，空着也一眼看出来是能敲的输入框；
     * 输满四格边框变绿，光标在下一格闪。
     */
    private void pinField(GuiGraphics g, int x, int y, int w) {
        int h = 16;
        roundFill(g, x, y, x + w, y + h, SURFACE, R_PILL);
        roundBorder(g, x, y, x + w, y + h, pinBuf.isEmpty() ? SURFACE_EDGE : 0x5AE7BC68, R_PILL);
        int slotW = (w - 8 - 9) / 4;
        boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
        for (int i = 0; i < 4; i++) {
            int sx = x + 4 + i * (slotW + 3);
            roundFill(g, sx, y + 3, sx + slotW, y + h - 3, 0x12000000, R_BTN);
            if (i < pinBuf.length()) {
                centered(g, String.valueOf(pinBuf.charAt(i)), sx + slotW / 2, y + 5, TEXT);
            } else if (i == pinBuf.length() && blink) {
                g.fill(sx + slotW / 2, y + 5, sx + slotW / 2 + 1, y + 11, 0xFFE7BC68);
            } else {
                g.fill(sx + slotW / 2 - 3, y + 10, sx + slotW / 2 + 3, y + 11, 0x33FFFFFF);
            }
        }
    }

    /** 猫山王应用：卡签、密码框、余额、存取和积分票。 */
    private void drawMusang(GuiGraphics g, int x, int y, View v) {
        if (viewSnap == null) return;
        List<SyncPayload.CardInfo> cards = viewSnap.cards();
        int sel = cards.isEmpty() ? -1 : Math.max(0, Math.min(viewSnap.cardIdx(), cards.size() - 1));

        // 卡签：只显示卡号后四位，选中的那颗用金色
        int nc = Math.min(cards.size(), StockMarketData.MAX_CARDS);
        for (int i = 0; i < nc; i++) {
            String no = cards.get(i).number();
            String tail = no.length() >= 4 ? no.substring(no.length() - 4) : no;
            centered(g, tail, x + 12 + i * 52 + 24, y + 64, i == sel ? GOLD_TEXT : SUB);
        }

        card(g, x + 12, y + 84, PANEL_W - 24, 56);
        if (sel < 0) {
            centered(g, tr("stockmarket.musang.empty"), x + PANEL_W / 2, y + 108, MUTE);
        } else {
            SyncPayload.CardInfo c = cards.get(sel);
            g.drawString(this.font, tr("stockmarket.musang.number") + " " + pretty(c.number()),
                    x + 22, y + 90, SUB, false);
            right(g, shortNum(c.balance()), x + 320, y + 90, GOLD_TEXT);
            g.drawString(this.font, tr("stockmarket.bank.rate") + " " + v.rate, x + 22, y + 104, SUB, false);
            right(g, "+" + fmt(c.payout()), x + 320, y + 104, SOFT_GREEN);
            String state;
            int color;
            if (!pinMsg.isEmpty()) {
                state = pinMsg;
                color = DOWN;
            } else if (!c.held()) {
                state = tr("stockmarket.musang.lost");
                color = DOWN;
            } else if (unlocked) {
                state = tr("stockmarket.musang.unlocked") + " · " + tr("stockmarket.musang.balance") + " " + fmt(c.balance());
                color = SOFT_GREEN;
            } else {
                state = tr("stockmarket.musang.locked");
                color = MUTE;
            }
            g.drawString(this.font, state, x + 22, y + 118, color, false);
        }

        // 密码框
        pinField(g, x + 12, y + 142, 96);

        // 积分票：票面数量
        int[] notes = viewSnap.noteCounts();
        if (notes != null && notes.length >= ModItems.NOTE_VALUES.length) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ModItems.NOTE_VALUES.length; i++) {
                if (i > 0) sb.append("  ");
                sb.append(NoteItem.shortValue(ModItems.NOTE_VALUES[i])).append("×").append(notes[i]);
            }
            right(g, sb.toString(), x + 322, y + 212, SUB);
        }
    }

    /** 桌面：一个图标网格，点图标进应用。 */
    private void drawHome(GuiGraphics g, int x, int y, int mx, int my) {
        int[] apps = atmMode ? ATM_APPS : TERMINAL_APPS;
        List<TabletAppRegistry.App> reg = TabletAppRegistry.list(atmMode);
        int total = apps.length + reg.size();
        g.drawString(this.font, tr("stockmarket.app.title"), x + 14, y + 58, MUTE, false);
        right(g, tr("stockmarket.app.hint"), x + PANEL_W - 14, y + 58, MUTE);
        for (int i = 0; i < total; i++) {
            int[] p = tilePos(i, total);
            int tx = p[0];
            int ty = p[1];
            boolean hover = mx >= x + tx && mx <= x + tx + TILE_W && my >= y + ty && my <= y + ty + TILE_H;
            if (hover) {
                roundFill(g, x + tx, y + ty, x + tx + TILE_W, y + ty + TILE_H, 0x18E7BC68, R_CARD);
                roundBorder(g, x + tx, y + ty, x + tx + TILE_W, y + ty + TILE_H, 0x44E7BC68, R_CARD);
            } else {
                roundFill(g, x + tx, y + ty, x + tx + TILE_W, y + ty + TILE_H, CARD_FILL, R_CARD);
                roundBorder(g, x + tx, y + ty, x + tx + TILE_W, y + ty + TILE_H, CARD_EDGE, R_CARD);
                g.fill(x + tx + R_CARD, y + ty + 1, x + tx + TILE_W - R_CARD, y + ty + 2, 0x0CFFFFFF);
            }
            String name;
            String sub;
            ItemStack icon;
            if (i < apps.length) {
                name = tr(appKey(apps[i]));
                sub = tr(appSubKey(apps[i]));
                icon = iconFor(apps[i]);
            } else {
                TabletAppRegistry.App a = reg.get(i - apps.length);
                name = tr(a.titleKey);
                sub = tr(a.subKey);
                icon = extraIcon(i, a);
            }
            drawIcon(g, icon, x + tx + 34, y + ty + 8);
            centered(g, clip(name, TILE_W - 8), x + tx + TILE_W / 2, y + ty + 42, hover ? GOLD_TEXT : TEXT);
            centered(g, clip(sub, TILE_W - 8), x + tx + TILE_W / 2, y + ty + 54, MUTE);
        }
    }

    /** 第三方应用的图标也缓存一份，别每帧去 new ItemStack。 */
    private ItemStack extraIcon(int slot, TabletAppRegistry.App app) {
        ItemStack cached = iconCache.get(9600 + slot);
        if (cached != null) return cached;
        ItemStack stack = app.icon == null ? ItemStack.EMPTY : app.icon.get();
        if (stack == null) stack = ItemStack.EMPTY;
        iconCache.put(9600 + slot, stack);
        return stack;
    }

    /** 应用图标直接用物品贴图放大一倍画，比自己搓图形省事又更像平板。 */
    private ItemStack iconFor(int app) {
        ItemStack cached = iconCache.get(app);
        if (cached != null) return cached;
        ItemStack stack = switch (app) {
            case 0 -> new ItemStack(ModItems.STOCK_TERMINAL.get());
            case 1 -> new ItemStack(Items.GOLD_INGOT);
            case 2 -> new ItemStack(Items.EMERALD);
            case 4 -> new ItemStack(Items.NETHER_STAR);
            case 6 -> new ItemStack(ModItems.CARD_ITEMS[2].get());
            default -> new ItemStack(ModItems.MUSANG_CARD.get());
        };
        iconCache.put(app, stack);
        return stack;
    }

    private void drawIcon(GuiGraphics g, ItemStack stack, int ix, int iy) {
        if (stack == null || stack.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(ix, iy, 0);
        g.pose().scale(2f, 2f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static String pretty(String number) {
        if (number == null || number.length() != 8) return number == null ? "" : number;
        return number.substring(0, 4) + " " + number.substring(4);
    }

    private void drawFooter(GuiGraphics g, int x, int y) {
        String hint;
        switch (currentTab) {
            case -1 -> hint = tr("stockmarket.footer.home");
            case 0 -> hint = detailIdx >= 0 ? tr("stockmarket.footer.detail") : tr("stockmarket.footer.market");
            case 1 -> hint = tr("stockmarket.footer.exchange");
            case 2 -> hint = tr("stockmarket.footer.account");
            case 4 -> hint = boardFooter();
            case 6 -> hint = tr("stockmarket.footer.cards");
            default -> hint = tr("stockmarket.footer.musang");
        }
        g.fill(x + 12, y + 244, x + PANEL_W - 12, y + 245, HAIRLINE);
        g.drawString(this.font, hint, x + 14, y + 247, MUTE, false);
    }

    /** 排行榜页的底部文案随选中的榜单变，预先在 buildView 里拼好。 */
    private String boardFooter() {
        View v = this.view;
        if (v == null || v.boardFoot == null || v.boardFoot.length == 0) return "";
        int b = Math.max(0, Math.min(boardIdx, v.boardFoot.length - 1));
        return v.boardFoot[b] == null ? "" : v.boardFoot[b];
    }

    // ---------------------------------------------------------------- 控件绘制

    private void drawButtons(GuiGraphics g, int mx, int my) {
        for (Btn b : btns) {
            boolean hover = b.enabled && mx >= b.x && mx <= b.x + b.w && my >= b.y && my <= b.y + b.h;
            switch (b.style) {
                case TAB -> {
                    // 分段控件：选中的段是一块金色胶囊，没选中的只给悬停反馈
                    if (b.selected) {
                        roundFill(g, b.x + 1, b.y + 1, b.x + b.w - 1, b.y + b.h - 1, 0x33E7BC68, R_PANEL - 3);
                        roundBorder(g, b.x + 1, b.y + 1, b.x + b.w - 1, b.y + b.h - 1, 0x5AE7BC68, R_PANEL - 3);
                    } else if (hover) {
                        roundFill(g, b.x + 1, b.y + 1, b.x + b.w - 1, b.y + b.h - 1, HOVER, R_PANEL - 3);
                    }
                    centered(g, b.label, b.x + b.w / 2, textY(b), b.selected ? GOLD_TEXT : (hover ? TEXT : SUB));
                }
                case PILL -> {
                    int fill = b.selected ? 0x2BE7BC68 : (hover ? 0x16FFFFFF : SURFACE);
                    roundFill(g, b.x, b.y, b.x + b.w, b.y + b.h, fill, R_PILL);
                    roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h, b.selected ? 0x5AE7BC68 : SURFACE_EDGE, R_PILL);
                    centered(g, b.label, b.x + b.w / 2, textY(b), b.selected ? GOLD_TEXT : (hover ? TEXT : SUB));
                }
                case PRIMARY -> {
                    if (!b.enabled) {
                        roundFill(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x0AFFFFFF, R_BTN);
                        roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x14FFFFFF, R_BTN);
                        centered(g, b.label, b.x + b.w / 2, textY(b), 0xFF545A63);
                    } else {
                        // 主按钮做成金色渐变实心块，深色字，像正规交易软件的下单键
                        gradRound(g, b.x, b.y, b.x + b.w, b.y + b.h,
                                hover ? 0xFFF7DFAC : 0xFFEFCB8B, hover ? 0xFFDFAE60 : 0xFFD09D47, R_BTN);
                        roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x33FFFFFF, R_BTN);
                        centered(g, b.label, b.x + b.w / 2, textY(b), 0xFF1D1509);
                    }
                }
                case SECONDARY -> {
                    if (!b.enabled) {
                        roundFill(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x08FFFFFF, R_BTN);
                        roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x12FFFFFF, R_BTN);
                        centered(g, b.label, b.x + b.w / 2, textY(b), 0xFF545A63);
                    } else {
                        roundFill(g, b.x, b.y, b.x + b.w, b.y + b.h, hover ? 0x1CFFFFFF : 0x0EFFFFFF, R_BTN);
                        roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h, 0x28FFFFFF, R_BTN);
                        centered(g, b.label, b.x + b.w / 2, textY(b), hover ? TEXT : 0xFFD8DDE6);
                    }
                }
                case DANGER -> {
                    roundFill(g, b.x, b.y, b.x + b.w, b.y + b.h,
                            b.enabled ? (hover ? 0x33FF6E6E : 0x18FF6E6E) : 0x08FFFFFF, R_BTN);
                    roundBorder(g, b.x, b.y, b.x + b.w, b.y + b.h,
                            b.enabled ? 0x55FF6E6E : 0x12FFFFFF, R_BTN);
                    centered(g, b.label, b.x + b.w / 2, textY(b), b.enabled ? 0xFFFFB4B4 : 0xFF545A63);
                }
                case QUIET -> {
                    // 整行/整块的热区（股票行、桌面图标）自己画悬停底色，这里只给带文字的小按钮补一层
                    if (b.enabled && hover && !b.label.isEmpty()) {
                        roundFill(g, b.x - 3, b.y - 1, b.x + b.w + 3, b.y + b.h + 1, HOVER, R_BTN);
                    }
                    if (!b.label.isEmpty()) {
                        g.drawString(this.font, b.label, b.x + b.w - this.font.width(b.label), b.y + 1,
                                hover ? GOLD_TEXT : SUB, false);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- 命中

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Btn b : btns) {
                if (b.enabled && mouseX >= b.x && mouseX <= b.x + b.w && mouseY >= b.y && mouseY <= b.y + b.h) {
                    if (b.id == 9050) {
                        // 左上角返回：回桌面，密码和锁一起清掉
                        currentTab = -1;
                        detailIdx = -1;
                        pinBuf = "";
                        pinMsg = "";
                        unlocked = false;
                        layoutDirty = true;
                    } else if (b.id >= 9100 && b.id < 9200) {
                        currentTab = b.id - 9100;
                        detailIdx = -1;
                        pinBuf = "";
                        pinMsg = "";
                        unlocked = false;
                        layoutDirty = true;
                    } else if (b.id == 9400) {
                        detailIdx = -1;
                        layoutDirty = true;
                    } else if (b.id >= 9300 && b.id < 9400) {
                        detailIdx = b.id - 9300;
                        layoutDirty = true;
                    } else if (b.id >= 9500 && b.id < 9500 + StockMarketData.BOARD_KEYS.length) {
                        boardIdx = b.id - 9500;
                        layoutDirty = true;
                    } else if (b.id >= 9600 && b.id < 9700) {
                        // 第三方应用：直接开它自己的界面，返回时回到这张桌面
                        Screen sub = TabletAppRegistry.open(b.id - 9600, atmMode, this);
                        if (sub != null && this.minecraft != null) this.minecraft.setScreen(sub);
                    } else if (b.id >= 710 && b.id < 716) {
                        // 换卡要重新输密码
                        unlocked = false;
                        pinBuf = "";
                        pinMsg = "";
                        layoutDirty = true;
                        click(b.id);
                    } else if (b.id == 730) {
                        tryUnlock();
                    } else if (b.id >= 20000 && b.id < 30000) {
                        // 办卡：id 里带着刚输好的四位密码。服务器可能因为积分/卡数/背包拒绝，
                        // 所以这里不预先解锁，等玩家拿新密码自己解
                        click(b.id);
                        pinBuf = "";
                        layoutDirty = true;
                    } else {
                        click(b.id);
                    }
                    playClick();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** 本地核一遍密码：卡号和密码是服务器发下来的，核对了才给开存取按钮。 */
    private void tryUnlock() {
        SyncPayload s = StockClientState.snapshot;
        if (s == null || s.cards().isEmpty()) {
            pinMsg = tr("stockmarket.musang.no_card");
            return;
        }
        int idx = Math.max(0, Math.min(s.cardIdx(), s.cards().size() - 1));
        if (pinBuf.equals(s.cards().get(idx).pin())) {
            unlocked = true;
            pinMsg = "";
        } else {
            pinMsg = tr("stockmarket.musang.wrong_pin");
        }
        pinBuf = "";
        layoutDirty = true;
    }

    /** 猫山王页里直接敲数字当密码框用，省掉原版 EditBox。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pinPage()) {
            // 数字不在这里收：keyPressed 和 charTyped 会各触发一次，一次按键就会进两位。
            // 数字统一交给下面的 charTyped，这里只管删除和回车。

            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
                if (!pinBuf.isEmpty()) pinBuf = pinBuf.substring(0, pinBuf.length() - 1);
                pinMsg = "";
                layoutDirty = true;
                return true;
            }
            // 银行卡页四位数敲满直接回车，等于点一下办卡
            if (currentTab == 6 && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
                    || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)
                    && pinBuf.length() == 4) {
                click(20000 + Integer.parseInt(pinBuf));
                pinBuf = "";
                layoutDirty = true;
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** 银行卡页和猫山王页都有密码槽，这两页敲数字才算输密码。 */
    private boolean pinPage() {
        return currentTab == 6 || currentTab == 7;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        // 数字只在这里收：主键盘和小键盘都走 charTyped，输入法打字也不会漏
        if (pinPage()) {
            int digit = digitOf(codePoint);
            if (digit >= 0) {
                if (pinBuf.length() < 4) pinBuf = pinBuf + digit;
                pinMsg = "";
                layoutDirty = true;
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    /** 认数字字符：半角 0-9 和全角 ０-９ 都收，输入法切到中文也能按。 */
    private static int digitOf(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= '\uFF10' && c <= '\uFF19') return c - '\uFF10';
        return -1;
    }

    private void click(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    /** 自绘按钮不会自动发声，这里补一下原版 UI 的点击音。 */
    private void playClick() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    // ---------------------------------------------------------------- 文案

    /** 标题：终端和 ATM 用两个不同的名字。 */
    private String titleKey() {
        return atmMode ? "stockmarket.atm.title" : "stockmarket.title";
    }

    private String tr(String key) {
        String v = trCache.get(key);
        if (v == null) {
            v = Component.translatable(key).getString();
            trCache.put(key, v);
        }
        return v;
    }

    private String stockName(SyncPayload.StockSnapshot st) {
        String translated = tr("stockmarket.stock." + st.id());
        return translated.equals("stockmarket.stock." + st.id()) ? st.name() : translated;
    }

    private static String cardName(CardTier tier) {
        return Component.translatable("stockmarket.cardname." + tier.id).getString();
    }

    private String profileName(String tag) {
        return tr("stockmarket.profile." + profileKey(tag));
    }

    /** 档位标签后面挂上本档位的板宽，玩家一眼能看出哪只股票更疯。 */
    private String tagText(String tag) {
        return profileName(tag) + " " + StockProfile.byName(tag).limitText();
    }

    private static String profileKey(String tag) {
        return tag == null ? "balanced" : tag.toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- 基础绘制

    private void chip(GuiGraphics g, int x, int y, int w, String label, String value, int valueColor) {
        roundFill(g, x, y, x + w, y + 16, SURFACE, R_PILL);
        roundBorder(g, x, y, x + w, y + 16, SURFACE_EDGE, R_PILL);
        g.drawString(this.font, label, x + 8, y + 4, MUTE, false);
        right(g, value, x + w - 8, y + 4, valueColor);
    }

    /** 卡片：浅色面板 + 细边，圆角 10，顶部压一条极淡的高光。 */
    private void card(GuiGraphics g, int x, int y, int w, int h) {
        roundFill(g, x, y, x + w, y + h, CARD_FILL, R_CARD);
        roundBorder(g, x, y, x + w, y + h, CARD_EDGE, R_CARD);
        g.fill(x + R_CARD, y + 1, x + w - R_CARD, y + 2, 0x0CFFFFFF);
    }

    private void badge(GuiGraphics g, String tag, int x, int y, int color) {
        if (tag == null || tag.isEmpty()) return;
        int w = this.font.width(tag) + 8;
        roundFill(g, x, y, x + w, y + 10, (color & 0xFFFFFF) | 0x24000000, 3);
        roundBorder(g, x, y, x + w, y + 10, (color & 0xFFFFFF) | 0x56000000, 3);
        g.drawString(this.font, tag, x + 4, y + 1, color, false);
    }

    private static int textY(Btn b) {
        return b.y + (b.h - 9) / 2;
    }

    private void centered(GuiGraphics g, String text, int cx, int y, int color) {
        g.drawString(this.font, text, cx - this.font.width(text) / 2, y, color, false);
    }

    private void right(GuiGraphics g, String text, int rightX, int y, int color) {
        g.drawString(this.font, text, rightX - this.font.width(text), y, color, false);
    }

    /** 圆角填充：只有上下圆角处逐行走，中间一大块一次 fill。 */
    private void roundFill(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int r) {
        if (color == 0) return;
        int h = y1 - y0;
        if (h <= 0 || x1 <= x0) return;
        int rr = Math.max(0, Math.min(r, h / 2));
        if (rr == 0) {
            g.fill(x0, y0, x1, y1, color);
            return;
        }
        if (h > rr * 2) g.fill(x0, y0 + rr, x1, y1 - rr, color);
        for (int dy = 0; dy < rr; dy++) {
            int inset = rr - dy - 1;
            g.fill(x0 + inset, y0 + dy, x1 - inset, y0 + dy + 1, color);
        }
        for (int dy = 0; dy < rr; dy++) {
            int yy = y1 - rr + dy;
            g.fill(x0 + dy, yy, x1 - dy, yy + 1, color);
        }
    }

    /**
     * 圆角描边：上下两条直边只画中间那段，左右直边避开圆角，四个角按同一条弧逐行点 1px。
     * 早先的写法是把上下边整条拉通，圆角外侧会甩出两截“角须”，半径一大小就很明显。
     */
    private void roundBorder(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int r) {
        if (color == 0) return;
        int h = y1 - y0;
        int w = x1 - x0;
        if (h <= 0 || w <= 0) return;
        int rr = Math.max(0, Math.min(r, Math.min(h, w) / 2));
        g.fill(x0 + rr, y0, x1 - rr, y0 + 1, color);
        g.fill(x0 + rr, y1 - 1, x1 - rr, y1, color);
        g.fill(x0, y0 + rr, x0 + 1, y1 - rr, color);
        g.fill(x1 - 1, y0 + rr, x1, y1 - rr, color);
        for (int dy = 0; dy < rr; dy++) {
            int inset = rr - dy - 1;
            g.fill(x0 + inset, y0 + dy, x0 + inset + 1, y0 + dy + 1, color);
            g.fill(x1 - inset - 1, y0 + dy, x1 - inset, y0 + dy + 1, color);
        }
        for (int dy = 0; dy < rr; dy++) {
            int yy = y1 - rr + dy;
            g.fill(x0 + dy, yy, x0 + dy + 1, yy + 1, color);
            g.fill(x1 - dy - 1, yy, x1 - dy, yy + 1, color);
        }
    }

    /** 竖向渐变圆角面板：中间整段交给 fillGradient 一次画完。 */
    private void gradRound(GuiGraphics g, int x0, int y0, int x1, int y1, int top, int bottom, int r) {
        int h = y1 - y0;
        if (h <= 0) return;
        int rr = Math.max(0, Math.min(r, h / 2));
        if (rr == 0) {
            g.fillGradient(x0, y0, x1, y1, top, bottom);
            return;
        }
        for (int dy = 0; dy < rr; dy++) {
            int inset = rr - dy - 1;
            g.fill(x0 + inset, y0 + dy, x1 - inset, y0 + dy + 1, lerp(top, bottom, frac(dy, h)));
        }
        if (h > rr * 2) {
            g.fillGradient(x0, y0 + rr, x1, y1 - rr, lerp(top, bottom, frac(rr, h)), lerp(top, bottom, frac(h - rr - 1, h)));
        }
        for (int dy = 0; dy < rr; dy++) {
            int yy = y1 - rr + dy;
            g.fill(x0 + dy, yy, x1 - dy, yy + 1, lerp(top, bottom, frac(h - rr + dy, h)));
        }
    }

    private static float frac(int dy, int h) {
        return h <= 1 ? 0f : (float) dy / (h - 1);
    }

    private static int lerp(int c1, int c2, float t) {
        int a = (int) (((c1 >>> 24) & 0xFF) * (1 - t) + ((c2 >>> 24) & 0xFF) * t);
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int gg = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (a << 24) | (r << 16) | (gg << 8) | b;
    }

    private static int tagColor(String tag) {
        String key = profileKey(tag);
        return switch (key) {
            case "stable" -> UP;
            case "aggressive" -> 0xFFFFA45C;
            default -> 0xFF7FB0FF;
        };
    }

    private int tierColor(int i) {
        return switch (i) {
            case 0 -> 0xFFB9BFC7;
            case 1 -> 0xFFD6DCE4;
            case 2 -> 0xFFF2C766;
            case 3 -> 0xFF6FDCE8;
            case 4 -> 0xFFD19A78;
            case 5 -> 0xFFF0C878;
            default -> 0xFFBFE4FF;
        };
    }

    private static String fmt(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }

    private String shortNum(long v) {
        boolean zh = isChinese();
        if (zh) {
            if (v >= 100_000_000L) return trimNum(v / 100_000_000.0) + "亿";
            if (v >= 10_000L) return trimNum(v / 10_000.0) + "万";
            return fmt(v);
        }
        if (v >= 1_000_000_000L) return trimNum(v / 1_000_000_000.0) + "B";
        if (v >= 1_000_000L) return trimNum(v / 1_000_000.0) + "M";
        if (v >= 1_000L) return trimNum(v / 1_000.0) + "K";
        return fmt(v);
    }

    private boolean isChinese() {
        if (langKey != null) return langKey.startsWith("zh");
        return Component.translatable("stockmarket.title").getString().contains("股");
    }

    private static String trimNum(double x) {
        if (Math.abs(x - Math.round(x)) < 1e-9) return Long.toString(Math.round(x));
        String s = String.format(Locale.ROOT, "%.2f", x);
        s = s.replaceAll("0+$", "");
        return s.replaceAll("\\.$", "");
    }

    private static String fmtPrice(double p) {
        return p >= 100000 ? String.format(Locale.ROOT, "%,.0f", p) : String.format(Locale.ROOT, "%,.2f", p);
    }
}
