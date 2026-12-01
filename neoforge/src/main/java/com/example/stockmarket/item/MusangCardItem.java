package com.example.stockmarket.item;

import com.example.stockmarket.data.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** 猫山王银行卡：实体卡上印着卡号和密码，钱存进这张卡才吃利息。 */
public class MusangCardItem extends Item {
    public MusangCardItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        tooltipComponents.add(Component.translatable("stockmarket.tooltip.musang").withStyle(ChatFormatting.GRAY));
        String number = stack.get(ModDataComponents.CARD_NUMBER.get());
        String pin = stack.get(ModDataComponents.CARD_PIN.get());
        if (number != null && !number.isEmpty()) {
            String pretty = number.length() == 8 ? number.substring(0, 4) + " " + number.substring(4) : number;
            tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_number", pretty)
                    .withStyle(ChatFormatting.GOLD));
        }
        if (pin != null && !pin.isEmpty()) {
            tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_pin", pin)
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
