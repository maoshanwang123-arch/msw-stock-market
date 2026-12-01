package com.example.stockmarket.network;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.data.StockMarketData;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** 服务器 -> 客户端的行情同步包。注册在 common 侧，两端都要跑一次。 */
public final class Network {
    private Network() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(SyncPayload.TYPE, SyncPayload.STREAM_CODEC);
    }

    public static void sendSync(ServerPlayer player) {
        StockMarketData data = StockMarketMod.data();
        if (data == null) return;
        ServerPlayNetworking.send(player, data.buildPayload(player));
    }

    public static void sendSyncTo(ServerPlayer player, SyncPayload payload) {
        ServerPlayNetworking.send(player, payload);
    }
}
