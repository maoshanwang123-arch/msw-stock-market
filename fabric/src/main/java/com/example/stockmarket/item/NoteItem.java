package com.example.stockmarket.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

/** 积分票：相当于钞票，面额写死在物品上，ATM 里能存进卡、也能换回账户积分。 */
public class NoteItem extends Item {
    private final long value;

    public NoteItem(long value, Properties properties) {
        super(properties);
        this.value = value;
    }

    public long value() {
        return value;
    }

    /** 面额简写：1000 / 1万 / 10万。 */
    public static String shortValue(long value) {
        if (value >= 10_000L) return (value / 10_000L) + "万";
        return String.format(Locale.ROOT, "%,d", value);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        tooltipComponents.add(Component.translatable("stockmarket.tooltip.note",
                String.format(Locale.ROOT, "%,d", value)).withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("stockmarket.tooltip.note_use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
