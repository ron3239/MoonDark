package com.moonDark.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Контейнер с добычей: в сохранённом данже на его месте стоит сундук с таблицей добычи. */
public class LootCacheBlock extends ToolBlock {

    public LootCacheBlock(Properties properties) {
        super(properties, LootCacheBlockEntity::new);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.canUseGameMasterBlocks()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof LootCacheBlockEntity be) player.openMenu(be, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof LootCacheBlockEntity be) {
            Containers.dropContents(level, pos, be.items());
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
