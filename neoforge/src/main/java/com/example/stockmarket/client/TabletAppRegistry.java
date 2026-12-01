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
        /** 图标右上角的小红点数字（未读消息），返回 0 就不画。 */
        public final Supplier<Integer> badge;

        private App(String titleKey, String subKey, Supplier<ItemStack> icon, boolean onAtm,
                    Function<Screen, Screen> opener, Supplier<Integer> badge) {
            this.titleKey = titleKey;
            this.subKey = subKey;
            this.icon = icon;
            this.onAtm = onAtm;
            this.opener = opener;
            this.badge = badge;
        }
    }

    private static final List<App> APPS = new ArrayList<>();

    /**
     * 桌面「你有一条消息」被点时先跑这个钩子：有未读的应用自己挂上来，
     * 用来把「点一下就进那个人的私聊」这种意图交代给它。没挂就只是普通打开。
     */
    public static volatile Runnable messageJump;

    private TabletAppRegistry() {
    }

    public static synchronized void register(String titleKey, String subKey, Supplier<ItemStack> icon,
                                             boolean onAtm, Function<Screen, Screen> opener) {
        register(titleKey, subKey, icon, onAtm, opener, null);
    }

    /** 同一个应用重复登记只留第一份，热重载时不会越挂越多。 */
    public static synchronized void register(String titleKey, String subKey, Supplier<ItemStack> icon,
                                             boolean onAtm, Function<Screen, Screen> opener,
                                             Supplier<Integer> badge) {
        for (App a : APPS) {
            if (a.titleKey.equals(titleKey)) return;
        }
        APPS.add(new App(titleKey, subKey, icon, onAtm, opener, badge));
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

    /** 未读最多的那个应用；一个都没未读就返回 -1。 */
    public static synchronized int unreadIndex(boolean atm) {
        List<App> apps = list(atm);
        int idx = -1;
        int best = 0;
        for (int i = 0; i < apps.size(); i++) {
            int n = apps.get(i).badge == null ? 0 : apps.get(i).badge.get();
            if (n > best) {
                best = n;
                idx = i;
            }
        }
        return idx;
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
