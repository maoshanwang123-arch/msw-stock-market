package com.example.stockmarket.item;

import com.example.stockmarket.StockMarketMod;
import com.example.stockmarket.block.ModBlocks;
import com.example.stockmarket.data.CardTier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

public class ModItems {
    public static final Supplier<Item> STOCK_TERMINAL = register("stock_terminal",
            () -> new StockTerminalItem(new Item.Properties()));

    public static final Supplier<Item> ATM_ITEM = register("atm",
            () -> new BlockItem(ModBlocks.ATM.get(), new Item.Properties()));

    @SuppressWarnings("unchecked")
    public static final Supplier<Item>[] CARD_ITEMS = new Supplier[CardTier.values().length];

    static {
        CardTier[] tiers = CardTier.values();
        for (int i = 0; i < tiers.length; i++) {
            final CardTier tier = tiers[i];
            CARD_ITEMS[i] = register(tier.id, () -> new BankCardItem(tier, new Item.Properties()));
        }
    }

    /** 猫山王银行卡：真正能存钱吃利息的那张卡，卡号密码存在物品组件里。 */
    public static final Supplier<Item> MUSANG_CARD = register("musang_card",
            () -> new MusangCardItem(new Item.Properties().stacksTo(1)));

    /** 积分票面额，顺序与 NOTE_ITEMS 一致。 */
    public static final long[] NOTE_VALUES = {1000L, 10_000L, 100_000L};
    public static final String[] NOTE_IDS = {"note_1000", "note_1w", "note_10w"};

    @SuppressWarnings("unchecked")
    public static final Supplier<Item>[] NOTE_ITEMS = new Supplier[NOTE_VALUES.length];

    static {
        for (int i = 0; i < NOTE_VALUES.length; i++) {
            final long value = NOTE_VALUES[i];
            NOTE_ITEMS[i] = register(NOTE_IDS[i], () -> new NoteItem(value, new Item.Properties().stacksTo(64)));
        }
    }

    private static <T extends Item> Supplier<T> register(String name, Supplier<T> factory) {
        T item = Registry.register(BuiltInRegistries.ITEM, StockMarketMod.id(name), factory.get());
        return () -> item;
    }

    /** 触发类加载，让静态字段在 mod 初始化时完成注册（方块要先注册）。 */
    public static void register() {
    }
}
