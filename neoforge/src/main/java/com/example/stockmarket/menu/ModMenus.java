package com.example.stockmarket.menu;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, StockMarketMod.MODID);

    /** 猫王平板：股票 / 兑换 / 银行 / 排行榜 四页。 */
    public static final Supplier<MenuType<StockMenu>> STOCK_MENU =
            MENUS.register("stock", () -> new MenuType<>(StockMenu::terminalMenu, FeatureFlags.DEFAULT_FLAGS));

    /** ATM 机：银行 / 银行卡 两页，银行卡只能在这里买和回收。 */
    public static final Supplier<MenuType<StockMenu>> ATM_MENU =
            MENUS.register("atm", () -> new MenuType<>(StockMenu::atmMenu, FeatureFlags.DEFAULT_FLAGS));
}
