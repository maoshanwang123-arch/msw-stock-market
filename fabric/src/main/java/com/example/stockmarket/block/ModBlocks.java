package com.example.stockmarket.block;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Supplier;

/** 方块注册表。目前只有 ATM 机。 */
public class ModBlocks {
    public static final Supplier<Block> ATM = register("atm", () -> new AtmBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(3.0f, 6.0f)
            .sound(SoundType.METAL)));

    private static <T extends Block> Supplier<T> register(String name, Supplier<T> factory) {
        T block = Registry.register(BuiltInRegistries.BLOCK, StockMarketMod.id(name), factory.get());
        return () -> block;
    }

    /** 触发类加载，让静态字段在 mod 初始化时完成注册。 */
    public static void register() {
    }
}
