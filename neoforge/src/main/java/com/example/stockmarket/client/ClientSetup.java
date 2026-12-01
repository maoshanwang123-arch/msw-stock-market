package com.example.stockmarket.client;

import com.example.stockmarket.menu.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@EventBusSubscriber(modid = "stockmarket", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.STOCK_MENU.get(), StockScreen::new);
        event.register(ModMenus.ATM_MENU.get(), StockScreen::new);
        // 新闻应用：桌面上一张纸的图标，点开是 NewsScreen，返回回到平板桌面
        TabletAppRegistry.register("stockmarket.app.news", "stockmarket.app.news.sub",
                () -> new ItemStack(Items.PAPER), false, NewsScreen::new);
    }
}
