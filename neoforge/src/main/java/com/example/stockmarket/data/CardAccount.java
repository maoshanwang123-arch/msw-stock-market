package com.example.stockmarket.data;

/**
 * 一张猫山王银行卡对应的账户：8 位卡号 + 4 位密码 + 卡内余额。
 * 存款只认卡里的余额（现实银行卡的逻辑），利息也记在卡里。
 */
public class CardAccount {
    public String number = "";
    public String pin = "";
    public long balance;
    /** 卡面：-1 是默认的猫山王卡，0..6 对应 CardTier 七档。只换外观，卡号密码余额都不动。 */
    public int skin = -1;
    /** 昨天这张卡拿到的日利率，界面展示用。 */
    public double lastInterest;
    /** 昨天这张卡实际到账的利息。 */
    public long lastPayout;

    public CardAccount() {
    }

    public CardAccount(String number, String pin) {
        this.number = number;
        this.pin = pin;
    }

    /** 卡号按 4-4 分组显示，方便读。 */
    public String pretty() {
        if (number == null || number.length() != 8) return number == null ? "" : number;
        return number.substring(0, 4) + " " + number.substring(4);
    }
}
