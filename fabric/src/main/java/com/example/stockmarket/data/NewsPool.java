package com.example.stockmarket.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 猫山王新闻的新闻池：2000 条，按固定种子生成。
 * 服务器和客户端跑的是同一份代码，所以两边算出来的标题完全一致；
 * 只有服务端 care 每条新闻的涨跌幅，客户端拿到的从来只有标题。
 *
 * 分布是按条序号硬排的，保证比例精确：
 * 每 10 条一组 —— 1 条强波动（±7%~16%）、6 条小波动（0.1%~4%）、3 条纯八卦（不影响股价）。
 * 也就是 10% / 60% / 30%，其中纯八卦那 30% 跟股票毫无关系，专门用来搅混水。
 * 企业新闻里有一部分是“隐晦线索”：只写现场细节，不写涨跌方向和金额，
 * 玩家得自己从字里行间判断，不能一眼照着标题交易。
 */
public final class NewsPool {

    /** 新闻池条数 */
    public static final int COUNT = 2000;

    /** 股票 id 的顺序，跟下标绑定；改顺序会让旧存档的新闻错位。 */
    public static final String[] IDS = {
            "redstone", "emerald", "nether", "end", "villager", "dragon", "msw_bank", "msw_ltd"
    };

    private static final String[] COMPANY_ZH = {"红石科技", "绿宝石矿业", "下界旅运", "末地能源",
            "村民贸易", "龙蛋生物", "MSW银行", "MSW有限公司"};
    private static final String[] COMPANY_EN = {"Redstone Tech", "Emerald Mining", "Nether Transit",
            "End Energy", "Villager Trade", "Dragon Egg Bio", "MSW Bank", "MSW Ltd."};

    private static final String[] PLACE_ZH = {"猫山王广场", "红石区", "贸易港", "下界码头",
            "末地空港", "主城第七街"};
    private static final String[] PLACE_EN = {"MSW Plaza", "Redstone District", "Trade Harbor",
            "Nether Docks", "End Airport", "Seventh Street"};

    private static final String[] MONEY_ZH = {"3.2万", "18万", "76万", "240万", "900万", "1.2亿"};
    private static final String[] MONEY_EN = {"32k", "180k", "760k", "2.4M", "9M", "120M"};

    /** 一条新闻：stock 是股票下标（-1 = 跟股票无关），sign 是方向，pct 是次日涨跌幅。 */
    public record Item(int stock, int sign, double pct, String zh, String en) {
    }

    /** 模板：stock 为 -1 的是纯八卦，不需要占位参数。 */
    private record Tpl(int stock, int sign, String zh, String en) {
    }

    private static final List<Tpl> TP = new ArrayList<>();
    private static final List<Tpl> DECOY = new ArrayList<>();
    private static final List<Item> POOL = build();

    private NewsPool() {
    }

    public static Item get(int index) {
        if (index < 0 || index >= POOL.size()) return POOL.get(Math.floorMod(index, POOL.size()));
        return POOL.get(index);
    }

    public static int size() {
        return POOL.size();
    }

    /**
     * 某一天该发哪两条。用天号当种子，重进服务器、重开客户端算出来的都一样，
     * 所以新闻内容不需要存盘，只存“结算到哪天了”。
     */
    public static int[] forDay(int day) {
        Random r = new Random(day * 0x9E3779B97F4A7C15L + 0x5DEECE66DL);
        int a = r.nextInt(COUNT);
        int b = r.nextInt(COUNT);
        if (b == a) b = (b + 1) % COUNT;
        // 两条都挂公司又撞同一只票时，把第二条往后挪：否则一天两次 ±16% 叠成 ±32%，
        // 跟手册里“单条 7%~16%”的说法对不上。
        int sa = POOL.get(a).stock();
        if (sa >= 0 && POOL.get(b).stock() == sa) {
            for (int k = 1; k < COUNT; k++) {
                int nb = (b + k) % COUNT;
                if (POOL.get(nb).stock() != sa) {
                    b = nb;
                    break;
                }
            }
        }
        return new int[]{a, b};
    }

    /** 新闻标题：客户端按当前语言取，服务端不用管。 */
    public static String title(int index, boolean chinese) {
        Item it = get(index);
        return chinese ? it.zh() : it.en();
    }

    private static List<Item> build() {
        add(0, -1, "%s 的红石芯片厂昨夜起火，损失约 %s积分",
                "%s's redstone chip plant caught fire overnight, losses near %s points");
        add(0, -1, "%s 的红石电网大面积停机，损失约 %s积分",
                "A redstone grid outage in %s causes about %s points in damage");
        add(0, -1, "%s 被指抄袭红石电路专利，索赔 %s积分",
                "%s is accused of copying a redstone patent, %s points claimed");
        add(0, -1, "%s 的红石主板被曝次品率飙升，退款 %s积分",
                "%s's redstone boards see a defect spike, %s points refunded");
        add(0, 1, "%s 的红石科技拿下 %s积分的政府订单",
                "%s's Redstone Tech wins a %s-point government order");
        add(0, 1, "%s 新红石工厂投产，单季多赚 %s积分",
                "A new redstone plant opens in %s, adding %s points a quarter");
        add(0, 1, "%s 的红石芯片涨价，出口额增加 %s积分",
                "Redstone chips from %s sell higher, exports up %s points");
        add(0, 1, "%s 发布新一代红石主板，预售 %s积分",
                "%s unveils a new redstone board, %s points pre-ordered");

        add(1, -1, "%s 的矿井塌方，绿宝石矿业停产，损失 %s积分",
                "A mine collapse in %s halts Emerald Mining, %s points lost");
        add(1, -1, "%s 的矿工罢工，绿宝石出货量少了 %s积分",
                "Miners strike in %s, emerald shipments down %s points");
        add(1, -1, "%s 查获绿宝石走私案，涉案 %s积分",
                "An emerald smuggling ring is busted in %s, %s points involved");
        add(1, -1, "%s 的主矿脉枯竭，绿宝石矿业缩产，少卖 %s积分",
                "The main emerald vein in %s runs dry, output cut, %s points lost");
        add(1, 1, "%s 探明新绿宝石矿脉，估值 %s积分",
                "A new emerald vein is found in %s, valued at %s points");
        add(1, 1, "%s 拿到新的采矿许可，产能提高，季度多赚 %s积分",
                "%s secures a new mining permit, capacity up, %s points more a quarter");
        add(1, 1, "%s 的祖母绿出口配额上调，多卖 %s积分",
                "Emerald export quotas rise in %s, %s points more sold");
        add(1, 1, "%s 珠宝展签下 %s积分的绿宝石订单",
                "A jewel fair in %s signs emerald orders worth %s points");

        add(2, -1, "%s 的下界列车脱轨，旅运停摆，损失 %s积分",
                "A nether train derails in %s, transit halted, %s points lost");
        add(2, -1, "%s 的岩浆管道泄漏，下界旅运封线，退票 %s积分",
                "A lava pipe leaks in %s, Nether Transit closes lines, %s points refunded");
        add(2, -1, "%s 的列车司机集体罢工，班次取消，退票 %s积分",
                "Engineers walk out in %s, %s points refunded");
        add(2, -1, "%s 车站起火，下界旅运当日亏损 %s积分",
                "A station fire in %s costs Nether Transit %s points");
        add(2, 1, "%s 开通新下界线路，首日客流 %s 人次",
                "%s opens a new nether line, %s riders on day one");
        add(2, 1, "%s 的客运量创纪录，营收增加 %s积分",
                "Passenger numbers hit a record in %s, revenue up %s points");
        add(2, 1, "%s 推出下界旅游套餐，预售 %s积分",
                "%s launches nether tour packages, %s points pre-sold");
        add(2, 1, "%s 与末地通航，新增合同 %s积分",
                "%s links up with End flights, new contracts worth %s points");

        add(3, -1, "%s 的末地电站故障，半个城停电，损失 %s积分",
                "An End power plant fails in %s, half the city dark, %s points lost");
        add(3, -1, "%s 传出辐射泄漏，末地能源股价承压，市值蒸发约 %s积分",
                "Radiation rumours in %s put End Energy under pressure, value down %s points");
        add(3, -1, "%s 的燃料库泄漏，环保罚单 %s积分",
                "A fuel tank leaks in %s, %s points environmental fine");
        add(3, -1, "%s 的电站检修延期，少供电，损失 %s积分",
                "Plant maintenance slips in %s, power sales down %s points");
        add(3, 1, "%s 新反应堆并网，发电量创新高，多赚 %s积分",
                "A new reactor joins the grid in %s, output up, %s points more");
        add(3, 1, "%s 电价上调，末地能源多收 %s积分",
                "Power prices rise in %s, End Energy collects %s points more");
        add(3, 1, "%s 签下 %s积分的储能订单",
                "%s signs storage orders worth %s points");
        add(3, 1, "%s 与主城签下供电合约，金额 %s积分",
                "%s lands a city power contract worth %s points");

        add(4, -1, "%s 的贸易仓库失火，村民贸易损失 %s积分",
                "A trade warehouse burns in %s, Villager Trade loses %s points");
        add(4, -1, "%s 查出假货窝点，村民贸易被罚 %s积分",
                "Counterfeit goods are found in %s, Villager Trade fined %s points");
        add(4, -1, "%s 关税上调，村民贸易成本多了 %s积分",
                "Tariffs rise in %s, Villager Trade costs up %s points");
        add(4, -1, "%s 的供货商跑路，村民贸易断货，少卖 %s积分",
                "A supplier vanishes in %s, Villager Trade short %s points in goods");
        add(4, 1, "%s 签下新的贸易协定，成交额 %s积分",
                "A new trade pact is signed in %s, %s points in deals");
        add(4, 1, "%s 节日促销爆单，村民贸易多赚 %s积分",
                "Holiday sales explode in %s, Villager Trade earns %s points");
        add(4, 1, "%s 新卖场开业，首日营业额 %s积分",
                "A new market opens in %s, %s points on day one");
        add(4, 1, "%s 物流升级，村民贸易省下 %s积分",
                "Logistics upgrade in %s saves Villager Trade %s points");

        add(5, -1, "%s 的生物实验室泄漏，龙蛋生物被勒令停产，损失 %s积分",
                "A bio-lab leak in %s halts Dragon Egg Bio, %s points lost");
        add(5, -1, "%s 的龙蛋孵化失败，订单退掉 %s积分",
                "Dragon egg incubation fails in %s, %s points refunded");
        add(5, -1, "%s 试验事故，龙蛋生物被调查，罚款 %s积分",
                "A test accident in %s triggers a probe, %s points fined");
        add(5, -1, "%s 的保育项目被叫停，龙蛋生物少了 %s积分收入",
                "A breeding programme is halted in %s, Dragon Egg Bio loses %s points");
        add(5, 1, "%s 公布基因突破，龙蛋生物估值涨了 %s积分",
                "%s announces a gene breakthrough, Dragon Egg Bio up %s points");
        add(5, 1, "%s 的龙蛋疫苗获批，预售 %s积分",
                "A dragon egg vaccine is approved in %s, %s points pre-sold");
        add(5, 1, "%s 拿到保育基金 %s积分",
                "%s wins a conservation grant of %s points");
        add(5, 1, "%s 发布新物种，龙蛋生物订单增加 %s积分",
                "%s unveils a new species, Dragon Egg Bio orders up %s points");

        add(6, -1, "%s 的运钞车被劫，MSW银行损失 %s积分",
                "An armoured van is robbed in %s, MSW Bank loses %s points");
        add(6, -1, "%s 传出挤兑传闻，MSW银行一日流出 %s积分",
                "A bank-run rumour hits %s, MSW Bank sees %s points withdrawn");
        add(6, -1, "%s 的坏账曝光，MSW银行计提 %s积分",
                "Bad loans surface in %s, MSW Bank writes off %s points");
        add(6, -1, "%s 的银行系统故障，MSW银行赔付 %s积分",
                "A systems outage in %s costs MSW Bank %s points");
        add(6, 1, "%s 的 MSW银行降息放贷，新增贷款 %s积分",
                "MSW Bank in %s cuts rates, new loans worth %s points");
        add(6, 1, "%s 的 MSW银行宣布分红 %s积分",
                "MSW Bank in %s declares a %s-point dividend");
        add(6, 1, "%s 新开一家 MSW银行网点，存款增加 %s积分",
                "A new MSW Bank branch opens in %s, deposits up %s points");
        add(6, 1, "%s 的 MSW银行存款创纪录，总额 %s积分",
                "MSW Bank deposits hit a record in %s, %s points total");

        add(7, -1, "%s 的工厂爆炸，MSW有限公司停产，损失 %s积分",
                "A factory blast in %s halts MSW Ltd., %s points lost");
        add(7, -1, "%s 的大订单被取消，MSW有限公司少了 %s积分",
                "A big order is cancelled in %s, MSW Ltd. loses %s points");
        add(7, -1, "%s 的工厂裁员，MSW有限公司赔付 %s积分",
                "Layoffs in %s cost MSW Ltd. %s points");
        add(7, -1, "%s 财报不及预期，MSW有限公司少赚 %s积分",
                "Earnings miss in %s, MSW Ltd. short %s points");
        add(7, 1, "%s 签下 %s积分的大单，MSW有限公司扩产",
                "%s signs a %s-point contract, MSW Ltd. expands");
        add(7, 1, "%s 财报超预期，MSW有限公司多赚 %s积分",
                "Earnings beat in %s, MSW Ltd. adds %s points");
        add(7, 1, "%s 新产线投产，MSW有限公司产能提高，多赚 %s积分",
                "A new line opens in %s, MSW Ltd. capacity up, %s points more a quarter");
        add(7, 1, "%s 品牌联名卖爆，MSW有限公司进账 %s积分",
                "A brand tie-in sells out in %s, MSW Ltd. takes in %s points");

        // 隐晦线索：只写现场，不写涨跌和金额，让玩家自己判断
        add(0, -1, "%s 的红石芯片厂把夜班改成了“设备维护”，门口的招工牌也撤了",
                "The redstone chip plant in %s has replaced its night shift with 'equipment maintenance', and the hiring board is gone");
        add(0, 1, "%s 的经销商在红石科技门口排了一上午，提货单写到了下个季度",
                "Dealers queue all morning outside Redstone Tech in %s; pickup orders now run into next quarter");

        add(1, -1, "%s 的主矿脉这周只发出三车绿宝石，矿上的班次表空了一半",
                "Only three emerald cartloads left the main vein in %s this week; half the shift board is blank");
        add(1, 1, "%s 的珠宝柜台开始限购，店员说新货还在路上，先到先得",
                "Jewelry counters in %s have started rationing; staff say new stock is still en route");

        add(2, -1, "%s 的下界码头连续三晚没有列车进站，旅运客服的电话一直占线",
                "No train has entered the Nether Docks in %s for three nights; the transit hotline stays busy");
        add(2, 1, "%s 的新下界线路还没开通，旅行社的预售页已经显示售罄",
                "A new Nether line in %s has not opened yet, but the travel agency's presale page is sold out");

        add(3, -1, "%s 的末地空港附近夜里常有焦味，能源公司只说“在排查”",
                "A burnt smell lingers at night near End Airport in %s; the energy company says only 'inspecting'");
        add(3, 1, "%s 的末地能源突然招二十个夜班运行工，报名点排到了街角",
                "End Energy in %s suddenly hires twenty night-shift operators; the sign-up line reaches the corner");

        add(4, -1, "%s 的贸易仓库换了好几处地址，村民贸易的货架空了一半",
                "Several trade warehouses in %s have changed addresses; half of Villager Trade's shelves are empty");
        add(4, 1, "%s 的新卖场还没开门，门口的长队已经绕了半圈",
                "A new market in %s has not opened yet, but the queue already wraps half the block");

        add(5, -1, "%s 的生物实验室把孵化间的灯关了，门口的访客登记本也收走了",
                "The incubation room lights are off at the bio-lab in %s; the visitor log has been taken away");
        add(5, 1, "%s 的保育基金刚批下来，龙蛋生物的招聘启事多了两页",
                "A conservation grant just cleared in %s; Dragon Egg Bio's job listing grows by two pages");

        add(6, -1, "MSW银行在%s的网点上午就停止取号，柜员只说“系统调整”",
                "MSW Bank branches in %s stop issuing queue numbers before noon; tellers say only 'system adjustment'");
        add(6, 1, "MSW银行在%s悄悄上调三年期利率，来咨询的人排到门口",
                "MSW Bank in %s quietly raises its three-year rate; inquiries line up at the door");

        add(7, -1, "MSW有限公司在%s的工厂门口停着几辆没卸货的卡车，保安说司机在等通知",
                "Several loaded trucks sit outside the MSW Ltd. factory in %s; guards say drivers await instructions");
        add(7, 1, "MSW有限公司在%s贴出招工启事，一直贴到第七街，连临时工都包三餐",
                "MSW Ltd. in %s posts jobs all the way to Seventh Street, with meals even for temps");

        decoy("龙蛋展销会在 %s 开幕，人山人海", "A dragon egg expo opens in %s, packed all day");
        decoy("%s 连办三晚音乐会，广场挤满了人", "Three nights of concerts in %s fill the plaza");
        decoy("%s 的樱花提前开了，游客挤满街头", "Cherry blossoms open early in %s, crowds fill the streets");
        decoy("%s 道路施工，公交临时改线", "Road works in %s reroute the buses");
        decoy("%s 美食节开场，摊位排成长龙", "A food festival opens in %s with a long line of stalls");
        decoy("%s 钓鱼比赛收竿，冠军笑得合不拢嘴", "A fishing contest wraps up in %s, champion all smiles");
        decoy("%s 图书馆新到一批书，借阅排到下周", "The library in %s adds a new batch of books");
        decoy("%s 烟花表演改到周末，广场要早点去", "Fireworks in %s move to the weekend, arrive early");
        decoy("%s 马拉松封路，几条街禁行", "A marathon closes several streets in %s");
        decoy("%s 走失的猫找回来了，瘦了一圈", "A lost cat is found in %s, a little thinner");
        decoy("%s 新地铁站开通，站台挤满人", "A new metro stop opens in %s, platforms packed");
        decoy("%s 夜市开张，第一晚就排长队", "A night market opens in %s with queues on night one");
        decoy("%s 学校放假，街上多了不少学生", "School is out in %s, students fill the streets");
        decoy("%s 博物馆特展，队伍绕了半圈", "A museum show in %s draws a queue around the block");
        decoy("%s 狗狗选美大赛，观众比选手还多", "A dog show in %s draws more spectators than entrants");
        decoy("%s 影院上映新片，场场满座", "A new film opens in %s, every screening full");
        decoy("%s 公园樱花季，拍照的人排长队", "Cherry season in %s, long queues for photos");
        decoy("%s 河流清淤完工，水清了不少", "River dredging in %s ends, the water looks clearer");
        decoy("%s 集市改期，摊主们互相通知", "A market in %s reschedules, stallholders spread the word");
        decoy("%s 广场舞比赛，队伍一支接一支", "A square-dance contest in %s runs team after team");
        decoy("%s 新开一家猫咖，店里全是猫", "A cat cafe opens in %s, cats everywhere");
        decoy("%s 天文台开放夜观，望远镜前排着队", "An observatory night in %s, queues at the telescopes");
        return generate();
    }

    private static void add(int stock, int sign, String zh, String en) {
        TP.add(new Tpl(stock, sign, zh, en));
    }

    private static void decoy(String zh, String en) {
        DECOY.add(new Tpl(-1, 0, zh, en));
    }

    private static List<Item> generate() {
        List<Item> out = new ArrayList<>(COUNT);
        Random r = new Random(0x4D53574EL);
        for (int i = 0; i < COUNT; i++) {
            int bucket = i % 10;
            if (bucket >= 7) {
                Tpl t = DECOY.get(r.nextInt(DECOY.size()));
                int pi = r.nextInt(PLACE_ZH.length);
                out.add(new Item(-1, 0, 0.0, decoyZh(t.zh(), pi), decoyEn(t.en(), pi)));
                continue;
            }
            int stock = r.nextInt(8);
            List<Tpl> mine = new ArrayList<>();
            for (Tpl t : TP) if (t.stock() == stock) mine.add(t);
            Tpl t = mine.get(r.nextInt(mine.size()));
            double mag = bucket == 0
                    ? 0.07 + r.nextDouble() * 0.09      // 强波动：7% ~ 16%
                    : 0.001 + r.nextDouble() * 0.039;   // 小波动：0.1% ~ 4%
            double pct = Math.round(mag * 10000.0) / 10000.0 * t.sign();
            int pi = r.nextInt(PLACE_ZH.length);
            int mi = r.nextInt(MONEY_ZH.length);
            out.add(new Item(stock, t.sign(), pct, moneyZh(t.zh(), pi, mi), moneyEn(t.en(), pi, mi)));
        }
        return out;
    }

    /** 企业新闻模板固定两个占位：地点、金额。语言各自的素材不混用。 */
    private static String moneyZh(String tpl, int pi, int mi) {
        if (tpl.indexOf('%') < 0) return tpl;
        return tidy(String.format(Locale.ROOT, tpl, PLACE_ZH[pi], MONEY_ZH[mi]));
    }

    private static String moneyEn(String tpl, int pi, int mi) {
        if (tpl.indexOf('%') < 0) return tpl;
        return String.format(Locale.ROOT, tpl, PLACE_EN[pi], MONEY_EN[mi]);
    }

    /** 中文里“红石区 的…”这种多余空格去掉，免得读起来像机翻。 */
    private static String tidy(String s) {
        s = s.replaceAll("([\\u4e00-\\u9fa5]) (?=[0-9])", "$1");
        return s.replaceAll("([\\u4e00-\\u9fa5]) ([\\u4e00-\\u9fa5])", "$1$2");
    }

    private static String decoyZh(String tpl, int pi) {
        if (tpl.indexOf('%') < 0) return tpl;
        return tidy(String.format(Locale.ROOT, tpl, PLACE_ZH[pi]));
    }

    private static String decoyEn(String tpl, int pi) {
        if (tpl.indexOf('%') < 0) return tpl;
        return String.format(Locale.ROOT, tpl, PLACE_EN[pi]);
    }
}
