package com.example.stockmarket.item;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * 猫王分类：本模组的全部物品放在自己的创造模式分类里，不再混进原版的材料/建筑分类。
 * 猫山王的两个物品由它自己在 BuildCreativeModeTabContentsEvent 里追加到这个分类。
 */
public class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StockMarketMod.MODID);

    public static final Supplier<CreativeModeTab> CATKING = TABS.register("catking",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.stockmarket.catking"))
                    .icon(() -> new ItemStack(ModItems.STOCK_TERMINAL.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.STOCK_TERMINAL.get());
                        output.accept(ModItems.ATM_ITEM.get());
                        output.accept(ModItems.MUSANG_CARD.get());
                        for (Supplier<Item> card : ModItems.CARD_ITEMS) {
                            output.accept(card.get());
                        }
                        for (Supplier<Item> note : ModItems.NOTE_ITEMS) {
                            output.accept(note.get());
                        }
                    })
                    .build());
}
