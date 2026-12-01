package com.example.stockmarket.item;

import com.example.stockmarket.data.CardTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class BankCardItem extends Item {
    private final CardTier tier;

    public BankCardItem(CardTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public CardTier tier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        tooltipComponents.add(Component.translatable("stockmarket.tooltip.card",
                Component.translatable("item.stockmarket." + tier.id)).withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_cost",
                String.format(java.util.Locale.ROOT, "%,d", tier.cost)).withStyle(ChatFormatting.DARK_GRAY));
    }
}
