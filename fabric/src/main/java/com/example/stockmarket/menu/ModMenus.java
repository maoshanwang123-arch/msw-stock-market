package com.example.stockmarket.menu;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

import java.util.function.Supplier;

public class ModMenus {
    /** 猫王平板：股票 / 兑换 / 银行 / 排行榜 四页。 */
    public static final Supplier<MenuType<StockMenu>> STOCK_MENU = register("stock",
            new MenuType<>(StockMenu::terminalMenu, FeatureFlags.DEFAULT_FLAGS));

    /** ATM 机：银行 / 银行卡 两页，银行卡只能在这里买和回收。 */
    public static final Supplier<MenuType<StockMenu>> ATM_MENU = register("atm",
            new MenuType<>(StockMenu::atmMenu, FeatureFlags.DEFAULT_FLAGS));

    private static <T extends StockMenu> Supplier<MenuType<T>> register(String name, MenuType<T> type) {
        MenuType<T> registered = Registry.register(BuiltInRegistries.MENU, StockMarketMod.id(name), type);
        return () -> registered;
    }

    /** 触发类加载，让静态字段在 mod 初始化时完成注册。 */
    public static void register() {
    }
}
