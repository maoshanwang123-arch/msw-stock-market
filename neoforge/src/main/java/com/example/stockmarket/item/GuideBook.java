package com.example.stockmarket.item;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

/**
 * 帕秋莉指南书：编译期不依赖 Patchouli，运行时按注册表 id 取物品和数据组件。
 * 装了 Patchouli 才发得出书；没装就返回空栈，调用方据此发提醒。
 */
public final class GuideBook {
    private static final ResourceLocation BOOK_ITEM =
            ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final ResourceLocation BOOK_COMPONENT =
            ResourceLocation.fromNamespaceAndPath("patchouli", "book");
    /** 股市册；聊天与市场册由 catmarket 自己发，避免没装它时多出一本空书。 */
    public static final ResourceLocation STOCK_BOOK_ID =
            ResourceLocation.fromNamespaceAndPath("stockmarket", "guide");

    private GuideBook() {
    }

    public static ItemStack createStack() {
        return createStack(STOCK_BOOK_ID);
    }

    /** 按指定书 id 拼一本 Patchouli 指南书；没装 Patchouli 返回空栈。 */
    public static ItemStack createStack(ResourceLocation bookId) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(BOOK_ITEM);
        if (item.isEmpty() || item.get() == Items.AIR) {
            return ItemStack.EMPTY;
        }
        Optional<DataComponentType<?>> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BOOK_COMPONENT);
        if (type.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item.get());
        stack.set(cast(type.get()), bookId);
        return stack;
    }

    /** 背包里是否已经有一本指定 id 的指南书，用来避免老玩家升级时多发一本。 */
    public static boolean hasBook(ServerPlayer player, ResourceLocation bookId) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(BOOK_ITEM);
        if (item.isEmpty() || item.get() == Items.AIR) return false;
        Optional<DataComponentType<?>> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BOOK_COMPONENT);
        if (type.isEmpty()) return false;
        DataComponentType<ResourceLocation> bookType = cast(type.get());
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            // 只比对物品和书 id：改过名或带别的组件，仍然是同一本书
            if (!stack.isEmpty() && stack.is(item.get()) && bookId.equals(stack.get(bookType))) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static DataComponentType<ResourceLocation> cast(DataComponentType<?> type) {
        return (DataComponentType<ResourceLocation>) type;
    }
}
