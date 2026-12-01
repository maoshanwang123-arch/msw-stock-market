package com.example.stockmarket.api;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.data.PlayerData;
import com.example.stockmarket.data.StockMarketData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 给别的模组用的口子：查在线玩家、读改积分、按名字转账。
 * 只碰积分，不碰卡和股票，免得外部模组把利息和市值搞乱。
 */
public final class StockApi {
    private StockApi() {
    }

    public record Contact(String name, UUID uuid, boolean online) {
    }

    public static StockMarketData data() {
        return StockMarketMod.data();
    }

    public static MinecraftServer server() {
        return StockMarketMod.server();
    }

    /** 记下这个玩家的名字，联系人列表才有得显示。 */
    public static void touch(Player player) {
        StockMarketData d = data();
        if (d == null) return;
        PlayerData pd = d.getOrCreate(player.getUUID());
        String name = player.getScoreboardName();
        if (name != null && !name.isEmpty() && !name.equals(pd.name)) {
            pd.name = name;
            d.save();
        }
    }

    public static long points(UUID uuid) {
        StockMarketData d = data();
        if (d == null) return 0;
        return Math.max(0, d.getOrCreate(uuid).points);
    }

    /** 所有猫山王卡里的余额之和，只读，别拿来当钱包用。 */
    public static long cardTotal(UUID uuid) {
        StockMarketData d = data();
        if (d == null) return 0;
        return d.getOrCreate(uuid).cardTotal();
    }

    /**
     * 信用分（1~100）：猫信里要显示自己和对面的信用，所以对外开放。
     * 只读，不能拿它改额度。
     */
    public static int creditScore(UUID uuid) {
        StockMarketData d = data();
        if (d == null || uuid == null) return 1;
        return d.credit(d.getOrCreate(uuid)).score();
    }

    /** 当前可贷额度，单位积分。 */
    public static long creditLimit(UUID uuid) {
        StockMarketData d = data();
        if (d == null || uuid == null) return StockMarketData.LOAN_MIN;
        return d.credit(d.getOrCreate(uuid)).limit();
    }

    /** 扣钱：钱不够返回 false，不扣半分。 */
    public static boolean take(UUID uuid, long amount) {
        if (amount <= 0) return false;
        StockMarketData d = data();
        if (d == null) return false;
        PlayerData pd = d.getOrCreate(uuid);
        if (pd.points < amount) return false;
        pd.points -= amount;
        d.save();
        push(uuid);
        return true;
    }

    public static void give(UUID uuid, long amount) {
        if (amount <= 0) return;
        StockMarketData d = data();
        if (d == null) return;
        PlayerData pd = d.getOrCreate(uuid);
        pd.points += amount;
        d.save();
        push(uuid);
    }

    /** 按名字找玩家：先在线，再翻存档里记过的名字。 */
    public static UUID find(String name) {
        if (name == null) return null;
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) return null;
        MinecraftServer server = server();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.getScoreboardName().toLowerCase(Locale.ROOT).equals(key)) return p.getUUID();
            }
        }
        StockMarketData d = data();
        if (d == null) return null;
        for (var e : d.players.entrySet()) {
            PlayerData pd = e.getValue();
            if (pd != null && pd.name != null && pd.name.toLowerCase(Locale.ROOT).equals(key)) {
                return parseUuid(e.getKey());
            }
        }
        return null;
    }

    /** 转账：目标是离线的也照转，钱记在存档里。 */
    public static boolean transfer(UUID from, String targetName, long amount) {
        if (from == null || amount <= 0) return false;
        UUID to = find(targetName);
        if (to == null || to.equals(from)) return false;
        StockMarketData d = data();
        if (d == null) return false;
        PlayerData src = d.getOrCreate(from);
        if (src.points < amount) return false;
        src.points -= amount;
        d.getOrCreate(to).points += amount;
        d.save();
        push(from);
        push(to);
        return true;
    }

    /** 所有玩家（含离线的），在线的排前面。 */
    public static List<Contact> contacts() {
        List<Contact> out = new ArrayList<>();
        StockMarketData d = data();
        MinecraftServer server = server();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                out.add(new Contact(p.getScoreboardName(), p.getUUID(), true));
            }
        }
        if (d != null) {
            for (var e : d.players.entrySet()) {
                PlayerData pd = e.getValue();
                if (pd == null || pd.name == null || pd.name.isEmpty()) continue;
                UUID u = parseUuid(e.getKey());
                if (u == null) continue;
                boolean already = false;
                for (Contact c : out) {
                    if (c.uuid().equals(u)) {
                        already = true;
                        break;
                    }
                }
                if (!already) out.add(new Contact(pd.name, u, false));
            }
        }
        out.sort(Comparator.comparing(Contact::online).reversed()
                .thenComparing(c -> c.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    public static void notice(ServerPlayer player, Component text) {
        player.sendSystemMessage(text);
    }

    /** 积分变了要让终端面板跟着刷新。 */
    private static void push(UUID uuid) {
        MinecraftServer server = server();
        if (server == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(uuid);
        if (p != null) StockMarketMod.sendSync(p);
    }

    public static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (Exception e) {
            return null;
        }
    }
}
