package com.example.stockmarket.client;

import com.example.stockmarket.menu.ModMenus;
import com.example.stockmarket.network.SyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 客户端初始化：菜单配界面、收同步包。 */
public final class StockClientFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(ModMenus.STOCK_MENU.get(), StockScreen::new);
        MenuScreens.register(ModMenus.ATM_MENU.get(), StockScreen::new);

        TabletAppRegistry.register("stockmarket.app.news", "stockmarket.app.news.sub",
                () -> new ItemStack(Items.PAPER), false, NewsScreen::new);

        ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> StockClientState.snapshot = payload));
    }
}
