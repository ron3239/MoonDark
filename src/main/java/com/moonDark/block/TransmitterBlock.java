package com.moonDark.block;

import com.mojang.serialization.MapCodec;
import com.moonDark.domain.DomainTransfer;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Передатчик Владений — блок в обычном мире (правки 7). Три варианта облика на выбор автора
 * (обелиск, сундук-разлом, кристалл в оправе), работают одинаково. Ставит Монарх с открытыми
 * владениями: блок привязывается к нему, открыть окно может только владелец.
 */
public class TransmitterBlock extends BaseEntityBlock {

    public enum Variant { OBELISK, RIFT_CHEST, CRYSTAL }

    private final Variant variant;
    private final MapCodec<TransmitterBlock> codec;

    public TransmitterBlock(Properties properties, Variant variant) {
        super(properties);
        this.variant = variant;
        this.codec = simpleCodec(p -> new TransmitterBlock(p, variant));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (variant) {
            case OBELISK -> Block.box(2, 0, 2, 14, 16, 14);
            case RIFT_CHEST -> Block.box(1, 0, 1, 15, 14, 15);
            case CRYSTAL -> Block.box(1, 0, 1, 15, 15, 15);
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TransmitterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.TRANSMITTER.get(), TransmitterBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel server) || !(placer instanceof ServerPlayer player)) return;
        if (!(level.getBlockEntity(pos) instanceof TransmitterBlockEntity be)) return;
        if (!PlayerClasses.isMonarch(player)) {
            player.displayClientMessage(Component.translatable("message.moon_dark.transmitter.only_monarch"), true);
            return;
        }
        Component error = DomainTransfer.register(server, pos, player.getUUID());
        if (error != null) {
            player.displayClientMessage(error, true);
            return;
        }
        be.setOwner(player);
        player.displayClientMessage(Component.translatable("message.moon_dark.transmitter.linked"), true);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof TransmitterBlockEntity be) || !(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (be.owner() == null && PlayerClasses.isMonarch(sp)) {
            // Поставлен до открытия владений или не Монархом — привязать сейчас
            Component error = DomainTransfer.register((ServerLevel) level, pos, sp.getUUID());
            if (error != null) {
                sp.displayClientMessage(error, true);
                return InteractionResult.CONSUME;
            }
            be.setOwner(sp);
        }
        if (!sp.getUUID().equals(be.owner())) {
            sp.displayClientMessage(Component.translatable("message.moon_dark.transmitter.not_yours", be.ownerName()), true);
            return InteractionResult.CONSUME;
        }
        sp.openMenu(be, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TransmitterBlockEntity be) {
            // Непереданное остаётся у игрока: выпадает, а не пропадает
            for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.input().getStackInSlot(i));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.outputView().getStackInSlot(i));
            }
            if (level instanceof ServerLevel server) DomainTransfer.unregister(server, pos, be.owner());
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    public Variant variant() {
        return variant;
    }
}
