package com.example.stockmarket.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 平板桌面上的第三方应用登记处。
 * 别的模组在自己的客户端初始化里往这里挂一个图标 + 打开方式，桌面网格就自动多一格。
 */
public final class TabletAppRegistry {
    public static final class App {
        public final String titleKey;
        public final String subKey;
        public final Supplier<ItemStack> icon;
        /** true = 装在 ATM 版平板上也显示（猫信这种到处都能看的应用）。 */
        public final boolean onAtm;
        public final Function<Screen, Screen> opener;

        private App(String titleKey, String subKey, Supplier<ItemStack> icon, boolean onAtm,
                    Function<Screen, Screen> opener) {
            this.titleKey = titleKey;
            this.subKey = subKey;
            this.icon = icon;
            this.onAtm = onAtm;
            this.opener = opener;
        }
    }

    private static final List<App> APPS = new ArrayList<>();

    private TabletAppRegistry() {
    }

    /** 同一个应用重复登记只留第一份，热重载时不会越挂越多。 */
    public static synchronized void register(String titleKey, String subKey, Supplier<ItemStack> icon,
                                             boolean onAtm, Function<Screen, Screen> opener) {
        for (App a : APPS) {
            if (a.titleKey.equals(titleKey)) return;
        }
        APPS.add(new App(titleKey, subKey, icon, onAtm, opener));
    }

    public static synchronized int count(boolean atm) {
        int n = 0;
        for (App a : APPS) {
            if (!atm || a.onAtm) n++;
        }
        return n;
    }

    public static synchronized List<App> list(boolean atm) {
        List<App> out = new ArrayList<>();
        for (App a : APPS) {
            if (!atm || a.onAtm) out.add(a);
        }
        return out;
    }

    /** 点桌面图标时调用：opener 拿当前平板当父界面，返回后能回到桌面。 */
    public static Screen open(int index, boolean atm, Screen parent) {
        List<App> apps = list(atm);
        if (index < 0 || index >= apps.size()) return null;
        try {
            return apps.get(index).opener.apply(parent);
        } catch (Exception e) {
            return null;
        }
    }
}
