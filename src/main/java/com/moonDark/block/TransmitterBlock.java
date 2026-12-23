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
 * Передатчик Владений — блок в обычном мире (правки 7). Облик — кристалл в тёмной оправе, постройка
 * вокруг — «Алтарь» (правки 8, {@link TransmitterStructure}). Ставит Монарх с открытыми владениями:
 * блок привязывается к нему, открыть окно может только владелец.
 */
public class TransmitterBlock extends BaseEntityBlock {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);
    /** Ядро горит; гаснет на секунду, когда постройка потеряла ступень. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
    private final MapCodec<TransmitterBlock> codec;

    public TransmitterBlock(Properties properties) {
        super(properties);
        this.codec = simpleCodec(TransmitterBlock::new);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    /** Погасить ядро на секунду и подать звук: сломан пилон или камень. */
    static void dim(ServerLevel level, BlockPos pos, BlockState state) {
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE, net.minecraft.sounds.SoundSource.BLOCKS, 1F, 0.8F);
        level.setBlock(pos, state.setValue(LIT, false), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, state.getBlock(), 20);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, true), Block.UPDATE_CLIENTS);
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
        return SHAPE;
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

    /**
     * Собранный Алтарь (ступень III) живёт: от кристаллов пилонов к ядру тянутся редкие искры,
     * над кристаллом ядра медленно поднимается пыль Пустоты. Ступени ниже — только слабое мерцание.
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!state.getValue(LIT)) return;
        int tier = TransmitterStructure.tier(level, pos);
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.55, cz = pos.getZ() + 0.5;
        if (random.nextInt(tier == 3 ? 2 : 5) == 0) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                    cx + (random.nextDouble() - 0.5) * 0.5, pos.getY() + 0.95, cz + (random.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
        }
        if (tier < 2) return;
        // Искра от кристалла одного пилона к ядру: летит сама, по одной за раз
        if (random.nextInt(tier == 3 ? 3 : 8) == 0) {
            int sx = random.nextBoolean() ? 2 : -2, sz = random.nextBoolean() ? 2 : -2;
            double px = pos.getX() + sx + 0.5, py = pos.getY() + 1.95, pz = pos.getZ() + sz + 0.5;
            double k = 0.06;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, px, py, pz, (cx - px) * k, (cy - py) * k, (cz - pz) * k);
        }
        if (tier == 3 && random.nextInt(6) == 0) {
            level.addParticle(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.72F, 0.38F, 1F), 1.2F),
                    cx + (random.nextDouble() - 0.5) * 2.6, pos.getY() - 0.35, cz + (random.nextDouble() - 0.5) * 2.6, 0, 0.01, 0);
        }
    }
}
