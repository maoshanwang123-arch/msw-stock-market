package com.example.stockmarket.client;

import com.example.stockmarket.network.SyncPayload;

public final class StockClientState {
    public static volatile SyncPayload snapshot;

    private StockClientState() {
    }
}
