package com.example.stockmarket.network;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务器 -> 客户端：推送完整界面数据快照。
 */
public record SyncPayload(long points, long savings, double lastInterest, long lastPayout,
                          int day, int qtyIdx, int cardQtyIdx,
                          List<StockSnapshot> stocks, long[] holdings, int[] cardCounts,
                          List<CardInfo> cards, int cardIdx, int[] noteCounts,
                          List<Board> boards,
                          int credit, long creditLimit, int creditWealth, int creditBank,
                          int creditActivity, int creditRepay, int creditTenure,
                          long loanOwed, double loanRate, int loanDaysLeft, boolean loanOverdue)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SyncPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(StockMarketMod.MODID, "sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> STREAM_CODEC =
            StreamCodec.of(SyncPayload::write, SyncPayload::read);

    /**
     * id 用来取股票名的翻译；tag 是波动档位枚举名；closes 是最近的收盘价序列（画 K 线用）。
     * rankNames / rankQty 是全服持股排行前 3 名，rankHolders 是持有人数，
     * myRank 是自己的名次（0 = 没持股），myPos 是自己在榜单里的下标（-1 = 不在前 3）。
     */
    public record StockSnapshot(String id, String name, double price, double prevPrice,
                                String tag, double[] closes,
                                String[] rankNames, long[] rankQty, int rankHolders, int myRank, int myPos) {
    }

    /**
     * 一张猫山王卡：8 位卡号、4 位密码、卡内余额。
     * held 表示实体卡还在不在背包里（不在就只能补卡）。
     */
    public record CardInfo(String number, String pin, long balance, boolean held, double rate, long payout) {
    }

    /**
     * 一个总榜：key 是榜单类型（stock/points/savings/profit/loss），names/values 是前几名，
     * myRank 是自己的名次（0 = 没上榜），myPos 是自己在榜单里的下标（-1 = 不在前几名），total 是上榜人数。
     */
    public record Board(String key, String[] names, long[] values, int myRank, int myPos, int total) {
    }

    private static void write(RegistryFriendlyByteBuf buf, SyncPayload value) {
        buf.writeLong(value.points);
        buf.writeLong(value.savings);
        buf.writeDouble(value.lastInterest);
        buf.writeLong(value.lastPayout);
        buf.writeVarInt(value.day);
        buf.writeVarInt(value.qtyIdx);
        buf.writeVarInt(value.cardQtyIdx);
        buf.writeVarInt(value.stocks.size());
        for (StockSnapshot s : value.stocks) {
            buf.writeUtf(s.id());
            buf.writeUtf(s.name());
            buf.writeDouble(s.price());
            buf.writeDouble(s.prevPrice());
            buf.writeUtf(s.tag());
            double[] closes = s.closes() == null ? new double[0] : s.closes();
            buf.writeVarInt(closes.length);
            for (double c : closes) {
                buf.writeDouble(c);
            }
            String[] rn = s.rankNames() == null ? new String[0] : s.rankNames();
            long[] rq = s.rankQty() == null ? new long[0] : s.rankQty();
            buf.writeVarInt(rn.length);
            for (int i = 0; i < rn.length; i++) {
                buf.writeUtf(rn[i] == null ? "" : rn[i]);
                buf.writeLong(i < rq.length ? rq[i] : 0L);
            }
            buf.writeVarInt(s.rankHolders());
            buf.writeVarInt(s.myRank());
            buf.writeVarInt(s.myPos() + 1);
        }
        buf.writeVarInt(value.holdings.length);
        for (long h : value.holdings) {
            buf.writeLong(h);
        }
        buf.writeVarInt(value.cardCounts.length);
        for (int c : value.cardCounts) {
            buf.writeVarInt(c);
        }
        buf.writeVarInt(value.cards.size());
        for (CardInfo c : value.cards) {
            buf.writeUtf(c.number() == null ? "" : c.number());
            buf.writeUtf(c.pin() == null ? "" : c.pin());
            buf.writeLong(c.balance());
            buf.writeBoolean(c.held());
            buf.writeDouble(c.rate());
            buf.writeLong(c.payout());
        }
        buf.writeVarInt(value.cardIdx);
        buf.writeVarInt(value.noteCounts.length);
        for (int c : value.noteCounts) {
            buf.writeVarInt(c);
        }
        buf.writeVarInt(value.boards.size());
        for (Board b : value.boards) {
            buf.writeUtf(b.key());
            String[] bn = b.names() == null ? new String[0] : b.names();
            long[] bv = b.values() == null ? new long[0] : b.values();
            buf.writeVarInt(bn.length);
            for (int i = 0; i < bn.length; i++) {
                buf.writeUtf(bn[i] == null ? "" : bn[i]);
                buf.writeLong(i < bv.length ? bv[i] : 0L);
            }
            buf.writeVarInt(b.myRank());
            buf.writeVarInt(b.myPos() + 1);
            buf.writeVarInt(b.total());
        }
        // 信用分与贷款
        buf.writeVarInt(value.credit);
        buf.writeLong(value.creditLimit);
        buf.writeVarInt(value.creditWealth);
        buf.writeVarInt(value.creditBank);
        buf.writeVarInt(value.creditActivity);
        buf.writeVarInt(value.creditRepay);
        buf.writeVarInt(value.creditTenure);
        buf.writeLong(value.loanOwed);
        buf.writeDouble(value.loanRate);
        buf.writeVarInt(value.loanDaysLeft);
        buf.writeBoolean(value.loanOverdue);
    }

    private static SyncPayload read(RegistryFriendlyByteBuf buf) {
        long points = buf.readLong();
        long savings = buf.readLong();
        double lastInterest = buf.readDouble();
        long lastPayout = buf.readLong();
        int day = buf.readVarInt();
        int qtyIdx = buf.readVarInt();
        int cardQtyIdx = buf.readVarInt();
        int n = buf.readVarInt();
        List<StockSnapshot> snapshots = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String id = buf.readUtf();
            String name = buf.readUtf();
            double price = buf.readDouble();
            double prevPrice = buf.readDouble();
            String tag = buf.readUtf();
            int cn = buf.readVarInt();
            double[] closes = new double[cn];
            for (int c = 0; c < cn; c++) {
                closes[c] = buf.readDouble();
            }
            int rc = buf.readVarInt();
            String[] rankNames = new String[rc];
            long[] rankQty = new long[rc];
            for (int r = 0; r < rc; r++) {
                rankNames[r] = buf.readUtf();
                rankQty[r] = buf.readLong();
            }
            int rankHolders = buf.readVarInt();
            int myRank = buf.readVarInt();
            int myPos = buf.readVarInt() - 1;
            snapshots.add(new StockSnapshot(id, name, price, prevPrice, tag, closes,
                    rankNames, rankQty, rankHolders, myRank, myPos));
        }
        int m = buf.readVarInt();
        long[] holdings = new long[m];
        for (int i = 0; i < m; i++) {
            holdings[i] = buf.readLong();
        }
        int k = buf.readVarInt();
        int[] cardCounts = new int[k];
        for (int i = 0; i < k; i++) {
            cardCounts[i] = buf.readVarInt();
        }
        int cc = buf.readVarInt();
        List<CardInfo> cards = new ArrayList<>(cc);
        for (int i = 0; i < cc; i++) {
            String number = buf.readUtf();
            String pin = buf.readUtf();
            long balance = buf.readLong();
            boolean held = buf.readBoolean();
            double rate = buf.readDouble();
            long payout = buf.readLong();
            cards.add(new CardInfo(number, pin, balance, held, rate, payout));
        }
        int cardIdx = buf.readVarInt();
        int noteLen = buf.readVarInt();
        int[] noteCounts = new int[noteLen];
        for (int i = 0; i < noteLen; i++) {
            noteCounts[i] = buf.readVarInt();
        }
        int bc = buf.readVarInt();
        List<Board> boards = new ArrayList<>(bc);
        for (int i = 0; i < bc; i++) {
            String key = buf.readUtf();
            int bn = buf.readVarInt();
            String[] names = new String[bn];
            long[] values = new long[bn];
            for (int r = 0; r < bn; r++) {
                names[r] = buf.readUtf();
                values[r] = buf.readLong();
            }
            int boardRank = buf.readVarInt();
            int boardPos = buf.readVarInt() - 1;
            int total = buf.readVarInt();
            boards.add(new Board(key, names, values, boardRank, boardPos, total));
        }
        int credit = buf.readVarInt();
        long creditLimit = buf.readLong();
        int creditWealth = buf.readVarInt();
        int creditBank = buf.readVarInt();
        int creditActivity = buf.readVarInt();
        int creditRepay = buf.readVarInt();
        int creditTenure = buf.readVarInt();
        long loanOwed = buf.readLong();
        double loanRate = buf.readDouble();
        int loanDaysLeft = buf.readVarInt();
        boolean loanOverdue = buf.readBoolean();
        return new SyncPayload(points, savings, lastInterest, lastPayout, day, qtyIdx, cardQtyIdx, snapshots,
                holdings, cardCounts, cards, cardIdx, noteCounts, boards,
                credit, creditLimit, creditWealth, creditBank, creditActivity, creditRepay, creditTenure,
                loanOwed, loanRate, loanDaysLeft, loanOverdue);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
