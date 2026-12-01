package com.example.stockmarket.item;

import com.example.stockmarket.data.CardTier;
import com.example.stockmarket.data.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 七档卡面物品。换卡面之后它就是玩家真正的那张卡：卡号密码存在组件里，
 * 和默认的猫山王卡一样能存取、吃利息，只是外观换了。
 */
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
        String number = stack.get(ModDataComponents.CARD_NUMBER.get());
        String pin = stack.get(ModDataComponents.CARD_PIN.get());
        if (number != null && !number.isEmpty()) {
            String pretty = number.length() == 8 ? number.substring(0, 4) + " " + number.substring(4) : number;
            tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_number", pretty)
                    .withStyle(ChatFormatting.GOLD));
        } else {
            // 老版本领的装饰卡没有账户，现在只能当摆设，提示去 ATM 换成卡面
            tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_legacy")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (pin != null && !pin.isEmpty()) {
            tooltipComponents.add(Component.translatable("stockmarket.tooltip.card_pin", pin)
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
