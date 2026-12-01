package com.example.stockmarket.block;

import com.example.stockmarket.StockMarketMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** ATM 机方块：右键打开银行界面，买卡 / 回收卡只在这里做。 */
public class AtmBlock extends Block {
    public AtmBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            StockMarketMod.openScreen(sp, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
