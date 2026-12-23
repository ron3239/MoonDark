package com.moonDark.block;

import com.mojang.serialization.MapCodec;
import com.moonDark.client.ClientHooks;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Ядро «Врат Склада» (правки 4): вокруг него строится арка {@link StorageGateStructure}. Собранные
 * Врата открывают владельцу склад владений прямо из обычного мира — щёлкнул по ресурсу и получил его
 * в руки. Передатчик остаётся для отправки и воронок, Врата — чтобы быстро забрать.
 */
public class StorageGateBlock extends BaseEntityBlock {

    public static final MapCodec<StorageGateBlock> CODEC = simpleCodec(StorageGateBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public StorageGateBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageGateBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.STORAGE_GATE.get(), StorageGateBlockEntity::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player && PlayerClasses.isMonarch(player)
                && level.getBlockEntity(pos) instanceof StorageGateBlockEntity be) be.setOwner(player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof StorageGateBlockEntity be)) return InteractionResult.PASS;
        if (level.isClientSide) {
            // Окно и схема — на клиенте: склад владений у владельца уже синхронизирован
            if (be.owner() == null || player.getUUID().equals(be.owner())) ClientHooks.openStorageGate(pos);
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (be.owner() == null && PlayerClasses.isMonarch(sp)) be.setOwner(sp);
        if (!sp.getUUID().equals(be.owner())) {
            sp.displayClientMessage(be.owner() == null ? Component.translatable("message.moon_dark.transmitter.only_monarch")
                    : Component.translatable("message.moon_dark.storage_gate.not_yours", be.ownerName()), true);
        }
        return InteractionResult.CONSUME;
    }
}
