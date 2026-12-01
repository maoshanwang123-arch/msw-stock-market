package com.example.stockmarket.data;

import java.util.ArrayList;
import java.util.List;

public class Stock {
    public String id;
    /** 服务器端存的中文名，客户端优先用 stockmarket.stock.<id> 的翻译，缺翻译时回退到这里。 */
    public String name;
    public double price;
    public double prevPrice;
    /** 波动档位名（StockProfile 的枚举名），老存档没有这个字段时按 BALANCED 处理。 */
    public String profile = StockProfile.BALANCED.name();
    /** 均值回归的基准价，价格跌远了会被往回拉，避免一路跌到归零。 */
    public double anchor = StockMarketData.BASE_PRICE;
    /** 最近若干天的收盘价，用于画 K 线。 */
    public List<Double> closes = new ArrayList<>();
    /** 情绪延续：暴涨/暴跌之后还能再走几天（0 表示没有行情延续）。 */
    public int moodDays = 0;
    /** 情绪方向：+1 继续冲高，-1 继续下砸。 */
    public int moodDir = 0;

    /** K 线最多保留的根数 */
    public static final int MAX_CLOSES = 30;

    public Stock() {
    }

    public Stock(String id, String name, double price, StockProfile profile, double anchor) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.prevPrice = price;
        this.profile = profile.name();
        this.anchor = anchor;
        this.closes.add(price);
    }

    public StockProfile profileType() {
        return StockProfile.byName(profile);
    }

    /** 记录当天收盘，超过上限就丢掉最老的一根。 */
    public void pushClose(double value) {
        if (closes == null) closes = new ArrayList<>();
        closes.add(value);
        while (closes.size() > MAX_CLOSES) closes.remove(0);
    }

    /** 今天是不是涨停 / 跌停（按昨收算的 ±本档位板宽，稳健 12%、均衡 16%、激进 22%）。 */
    public boolean atLimitUp() {
        double limit = profileType().limit;
        return prevPrice > 0 && price >= prevPrice * (1 + limit) - 1e-6;
    }

    public boolean atLimitDown() {
        double limit = profileType().limit;
        return prevPrice > 0 && price <= prevPrice * (1 - limit) + 1e-6;
    }
}
