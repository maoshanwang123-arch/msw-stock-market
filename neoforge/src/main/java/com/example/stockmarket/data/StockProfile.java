package com.example.stockmarket.data;

/**
 * 股票波动档位：不同股票性格不同，风险越高的档位涨跌停越宽、单日摆动越狠。
 * 每个交易日先抽一个事件：暴涨/暴跌的幅度本身都在板内（不会当天就封板），
 * 之后有概率进入 1~2 天的情绪延续，那段延续按本档位的板宽继续冲，冲过头就封板。
 * drift 由“截断后分布的期望对数收益”自动反推，保证长期价格贴着基准价走，不用手调。
 *
 * 风险设计：稳健 ±12%、均衡 ±16%、激进 ±22%，单日理论最大亏损比旧版（±10%）翻倍；
 * EDGE 再往上抬一点，让“躺着拿股票”的年化明显跑不过存款，逼玩家自己判断进出时机。
 */
public enum StockProfile {
    //           键后缀   崩盘率 暴涨率 小涨率 小跌率 平稳率 | 崩盘区间      暴涨区间      小涨区间     小跌区间     平稳区间      回归强度   涨跌停
    STABLE("stable", 0.040, 0.040, 0.280, 0.200, 0.440, 0.900, 0.945, 1.055, 1.100, 1.030, 1.070, 0.930, 0.970, 0.995, 1.005, 0.030, 0.12),
    BALANCED("balanced", 0.060, 0.050, 0.275, 0.165, 0.445, 0.870, 0.930, 1.070, 1.130, 1.040, 1.085, 0.915, 0.960, 0.996, 1.006, 0.050, 0.16),
    AGGRESSIVE("aggressive", 0.055, 0.050, 0.285, 0.155, 0.455, 0.800, 0.885, 1.115, 1.200, 1.050, 1.100, 0.900, 0.950, 0.994, 1.006, 0.080, 0.22);

    /** 每日期望里额外扣掉的一点点：让长期持有明显亏，逼玩家靠判断进出而不是躺着拿。 */
    public static final double EDGE = 0.0008;

    /** 语言键后缀，客户端按 "stockmarket.profile." + key 取翻译。 */
    public final String key;
    public final double crashProb;
    public final double boomProb;
    public final double upProb;
    public final double downProb;
    public final double flatProb;
    public final double crashLo;
    public final double crashHi;
    public final double boomLo;
    public final double boomHi;
    public final double upLo;
    public final double upHi;
    public final double downLo;
    public final double downHi;
    public final double flatLo;
    public final double flatHi;
    /** 均值回归强度：价格离基准越远，被拉回来的力道越大，避免一路跌到归零 */
    public final double reversion;
    /** 本档位的涨跌停幅度：单日相对昨收最多 ±limit。 */
    public final double limit;
    /** 每日对数漂移：取截断后期望对数收益的负值，使长期价格围绕基准价波动。 */
    public final double drift;

    StockProfile(String key, double crashProb, double boomProb, double upProb, double downProb, double flatProb,
                 double crashLo, double crashHi, double boomLo, double boomHi,
                 double upLo, double upHi, double downLo, double downHi,
                 double flatLo, double flatHi, double reversion, double limit) {
        this.key = key;
        this.crashProb = crashProb;
        this.boomProb = boomProb;
        this.upProb = upProb;
        this.downProb = downProb;
        this.flatProb = flatProb;
        this.crashLo = crashLo;
        this.crashHi = crashHi;
        this.boomLo = boomLo;
        this.boomHi = boomHi;
        this.upLo = upLo;
        this.upHi = upHi;
        this.downLo = downLo;
        this.downHi = downHi;
        this.flatLo = flatLo;
        this.flatHi = flatHi;
        this.reversion = reversion;
        this.limit = limit;
        this.drift = -EDGE - (
                crashProb * meanLog(crashLo, crashHi, limit)
                        + boomProb * meanLog(boomLo, boomHi, limit)
                        + upProb * meanLog(upLo, upHi, limit)
                        + downProb * meanLog(downLo, downHi, limit)
                        + flatProb * meanLog(flatLo, flatHi, limit));
    }

    /** 区间内均匀取点、再按本档位涨跌停截断后的平均对数。 */
    private static double meanLog(double lo, double hi, double limit) {
        int n = 7;
        double sum = 0;
        for (int i = 0; i < n; i++) {
            double m = lo + (hi - lo) * (i + 0.5) / n;
            m = Math.max(1 - limit, Math.min(1 + limit, m));
            sum += Math.log(m);
        }
        return sum / n;
    }

    /** 客户端用语言键 */
    public String translationKey() {
        return "stockmarket.profile." + key;
    }

    public static StockProfile byName(String name) {
        if (name != null) {
            for (StockProfile p : values()) {
                if (p.name().equals(name)) return p;
            }
        }
        return BALANCED;
    }

    /** 涨跌停幅度换算成百分比文本，界面标签用。 */
    public String limitText() {
        return String.format(java.util.Locale.ROOT, "±%.0f%%", limit * 100);
    }
}
