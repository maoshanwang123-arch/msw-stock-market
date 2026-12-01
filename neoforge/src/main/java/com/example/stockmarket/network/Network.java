package com.example.stockmarket.network;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.client.ClientPayloadHandler;
import com.example.stockmarket.data.StockMarketData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Network {
    private Network() {
    }

    public static void sendSync(ServerPlayer player) {
        StockMarketData data = StockMarketMod.data();
        if (data == null) return;
        PacketDistributor.sendToPlayer(player, data.buildPayload(player));
    }

    public static void sendSyncTo(ServerPlayer player, SyncPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    @EventBusSubscriber(modid = StockMarketMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registrar {
        @SubscribeEvent
        public static void register(final RegisterPayloadHandlersEvent event) {
            final PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(SyncPayload.TYPE, SyncPayload.STREAM_CODEC, ClientPayloadHandler::handleSync);
        }
    }
}
