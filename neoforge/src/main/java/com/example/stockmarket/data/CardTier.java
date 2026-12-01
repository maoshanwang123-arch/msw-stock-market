package com.example.stockmarket.data;

public enum CardTier {
    STONE("bank_card_stone", "石头卡", 100_000L),
    IRON("bank_card_iron", "铁卡", 1_000_000L),
    GOLD("bank_card_gold", "金卡", 10_000_000L),
    DIAMOND("bank_card_diamond", "钻石卡", 100_000_000L),
    NETHERITE("bank_card_netherite", "下界合金卡", 1_000_000_000L),
    BLACK_GOLD("bank_card_black_gold", "黑金至尊卡", 5_000_000_000L),
    TITANIUM("bank_card_titanium", "钛金至尊卡", 10_000_000_000L);

    public final String id;
    public final String name;
    public final long cost;
    /** 回收价：退回 99.99% */
    public final long refund;

    CardTier(String id, String name, long cost) {
        this.id = id;
        this.name = name;
        this.cost = cost;
        this.refund = cost * 9999L / 10000L;
    }
}
