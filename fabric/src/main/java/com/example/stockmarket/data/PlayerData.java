package com.example.stockmarket.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PlayerData {
    public long points;
    /**
     * 旧版“在线银行”存款：现在只有猫山王卡里的钱才算存款，
     * 这个字段留着只给老存档迁移用（v5 迁移时会搬进第一张卡里）。
     */
    public long savings;
    public double lastInterest;
    /** 昨天实际到账的利息金额，旧的在线存款用；卡化之后改看每张卡自己的账。 */
    public long lastPayout;
    public Map<String, Long> holdings = new HashMap<>();
    /** 这个玩家名下的所有猫山王卡账户（卡号 / 密码 / 余额）。 */
    public List<CardAccount> cards = new ArrayList<>();
    /** 最近一次进服时的玩家名：持股榜要显示名字，离线玩家取不到，只能存下来。 */
    public String name = "";
    /**
     * 上次跨天结算时的总资产快照（积分 + 卡内余额 + 股票市值）。
     * 为空表示还没记过：第一次结算只记基准、不算盈亏，免得老存档一上来就冒出巨额盈利。
     */
    public Long assetsBase;
    /** 昨日盈亏 = 今天结算时的总资产 - 上次结算的总资产，正数是赚、负数是亏。 */
    public long dayPnl;
    // ---------------- 信用与贷款 ----------------
    /** 未还清的本息合计（0 = 没贷款）。每天按 loanRate 记一次复利。 */
    public long loanOwed;
    /** 放款当天（服务器天数）。 */
    public long loanStartDay;
    /** 必须还清的最后一天，过了就算逾期。 */
    public long loanDueDay;
    /** 这笔贷款的日利率（0.1% ~ 2%），放款时按当时的信用分定下来。 */
    public double loanRate;
    /** 已经逾期（只记一次，用来算信用分里的逾期笔数）。 */
    public boolean loanOverdue;
    /** 按时还清的笔数、逾期过的笔数：信用分里的“还款记录”。 */
    public int loansRepaid;
    public int loansOverdue;

    /** 累计成交次数（股票买卖）：信用分里的“交易活跃”。 */
    public long trades;
    /** 第一次被服务器见到的天数：信用分里的“资历”。0 表示还没记过。 */
    public int firstDay;

    /** 是否已发过帕秋莉手册：首次进服发一本，之后不再重复发。 */
    public boolean gotGuide = false;
    /** 发出去的手册版本：0 = 没发过/发的是旧内容，1 = 当前这一版。内容大改时把数字抬上去即可重发。 */
    public int guideVer = 0;

    /** UI 里当前选中的买卖数量档位（10/100/1000/10,000），无需持久化。 */
    public transient int qtyIdx;
    /** UI 里当前选中的存取档位（1,000/10,000/100,000/全部），无需持久化。 */
    public transient int cardQtyIdx;
    /** ATM 上当前选中的那张卡，无需持久化。 */
    public transient int cardIdx;

    public long shares(String stockId) {
        return holdings.getOrDefault(stockId, 0L);
    }

    /** 所有猫山王卡里的余额之和，就是“存款”这件事的总数。 */
    public long cardTotal() {
        long total = 0;
        if (cards != null) {
            for (CardAccount c : cards) total += Math.max(0, c.balance);
        }
        return total;
    }
}
