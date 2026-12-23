package com.moonDark.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Точка моба: в сохранённом данже на её месте стоит заданный блок, а на нём — заданный моб. Быстрая
 * настройка без окна: щелчок яйцом призыва задаёт моба, блоком — на что заменить.
 */
public class SpawnPointBlock extends ToolBlock {

    public SpawnPointBlock(Properties properties) {
        super(properties, SpawnPointBlockEntity::new);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.canUseGameMasterBlocks() || player.isSecondaryUseActive() || !(level.getBlockEntity(pos) instanceof SpawnPointBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.getItem() instanceof SpawnEggItem egg) {
            if (!level.isClientSide) be.setMob(egg.getType(stack));
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.getItem() instanceof BlockItem block && !(block.getBlock() instanceof ToolBlock)) {
            if (!level.isClientSide) be.setReplacement(block.getBlock().defaultBlockState());
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
