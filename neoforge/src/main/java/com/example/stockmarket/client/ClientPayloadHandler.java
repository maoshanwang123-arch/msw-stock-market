package com.example.stockmarket.client;

import com.example.stockmarket.network.SyncPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    public static void handleSync(SyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> StockClientState.snapshot = payload);
    }
}
