package com.example.stockmarket.data;

import com.example.stockmarket.StockMarketMod;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 猫山王卡上带的两个自定义数据：卡号、密码，跟着物品本身走，丢物品就丢信息。 */
public class ModDataComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, StockMarketMod.MODID);

    public static final Supplier<DataComponentType<String>> CARD_NUMBER = COMPONENTS.register("card_number",
            () -> DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());

    public static final Supplier<DataComponentType<String>> CARD_PIN = COMPONENTS.register("card_pin",
            () -> DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());
}
