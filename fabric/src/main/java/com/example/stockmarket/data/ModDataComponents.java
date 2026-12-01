package com.example.stockmarket.data;

import com.example.stockmarket.StockMarketMod;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;

import java.util.function.Supplier;

/** 猫山王卡上带的两个自定义数据：卡号、密码，跟着物品本身走，丢物品就丢信息。 */
public class ModDataComponents {
    public static final Supplier<DataComponentType<String>> CARD_NUMBER = register("card_number",
            DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());

    public static final Supplier<DataComponentType<String>> CARD_PIN = register("card_pin",
            DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());

    private static <T> Supplier<DataComponentType<T>> register(String name, DataComponentType<T> type) {
        DataComponentType<T> registered = Registry.register(
                BuiltInRegistries.DATA_COMPONENT_TYPE, StockMarketMod.id(name), type);
        return () -> registered;
    }

    /** 触发类加载，让静态字段在 mod 初始化时完成注册。 */
    public static void register() {
    }
}
