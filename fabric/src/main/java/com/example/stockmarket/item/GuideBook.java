package com.example.stockmarket.item;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

/**
 * 帕秋莉指南书：编译期不依赖 Patchouli，运行时按注册表 id 取物品和数据组件。
 * 装了 Patchouli 才发得出书；没装就返回空栈，下次进服再试，不会报错。
 */
public final class GuideBook {
    private static final ResourceLocation BOOK_ITEM =
            ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final ResourceLocation BOOK_COMPONENT =
            ResourceLocation.fromNamespaceAndPath("patchouli", "book");
    private static final ResourceLocation BOOK_ID =
            ResourceLocation.fromNamespaceAndPath("stockmarket", "guide");

    private GuideBook() {
    }

    public static ItemStack createStack() {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(BOOK_ITEM);
        if (item.isEmpty() || item.get() == Items.AIR) {
            return ItemStack.EMPTY;
        }
        Optional<DataComponentType<?>> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BOOK_COMPONENT);
        if (type.isEmpty()) {
            // 没有 patchouli:book 组件就拼不出有效的书，宁可不发也不发一本不能翻的。
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item.get());
        stack.set(cast(type.get()), BOOK_ID);
        return stack;
    }

    @SuppressWarnings("unchecked")
    private static DataComponentType<ResourceLocation> cast(DataComponentType<?> type) {
        return (DataComponentType<ResourceLocation>) type;
    }
}
