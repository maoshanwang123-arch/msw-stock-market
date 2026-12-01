package com.example.stockmarket.menu;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.data.StockMarketData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public class StockMenu extends AbstractContainerMenu {
    /** true = 从 ATM 机打开的银行界面，只有银行和银行卡两页；false = 猫王平板。 */
    private final boolean atm;

    public StockMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, false);
    }

    public StockMenu(int containerId, Inventory inventory, boolean atm) {
        super(atm ? ModMenus.ATM_MENU.get() : ModMenus.STOCK_MENU.get(), containerId);
        this.atm = atm;
    }

    /** 给 MenuType 用的工厂：猫王平板。 */
    public static StockMenu terminalMenu(int containerId, Inventory inventory) {
        return new StockMenu(containerId, inventory, false);
    }

    /** 给 MenuType 用的工厂：ATM 机。 */
    public static StockMenu atmMenu(int containerId, Inventory inventory) {
        return new StockMenu(containerId, inventory, true);
    }

    public boolean isAtm() {
        return atm;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player instanceof ServerPlayer sp) {
            StockMarketData data = StockMarketMod.data();
            if (data != null) {
                data.handleButton(sp, id);
                data.save();
                StockMarketMod.sendSync(sp);
            }
        }
        return true;
    }
}
