package com.moonDark.block.MineController;

import com.mojang.serialization.MapCodec;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.client.gui.MineScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

public class MineControllerBlock extends BaseEntityBlock {

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    // ============================================================
    //  ХИТБОКС: полный блок + 1.5 блока вверх
    //  Итого: 1 x 2.5 x 1 (ширина x высота x глубина)
    // ============================================================

    private static final VoxelShape SHAPE = Shapes.box(
            0.0, 0.0, 0.0,    // от X, Y, Z
            1.0, 2.5, 1.0     // до X, Y, Z (2.5 блока в высоту)
    );

    public MineControllerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(MineControllerBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    // ============================================================
    //  ХИТБОКС (исправлено: добавлен @Override и правильные параметры)
    // ============================================================

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MineControllerBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {

        if (level.getBlockEntity(pos) instanceof MineControllerBlockEntity be) {

            boolean isActive = state.getValue(ACTIVE);

            // ===== БЛОК АКТИВЕН - ОТКРЫВАЕМ GUI =====
            if (isActive) {
                if (level.isClientSide) {
                    Minecraft.getInstance().setScreen(new MineScreen(pos));
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.SUCCESS;
            }

            // ===== РЕЙД ИДЕТ =====
            if (be.isRaidActive()) {
                if (!level.isClientSide) {
                    player.sendSystemMessage(
                            Component.literal("§e⚔️ Идёт волна §6" + be.getCurrentWave() + "§e/§6" + be.getTotalWaves() +
                                    " §e(§f" + be.getMobsAlive() + "§e мобов осталось)")
                    );
                }
                return InteractionResult.SUCCESS;
            }

            // ===== ВОЛНЫ ЗАВЕРШЕНЫ - АКТИВИРУЕМ БЛОК =====
            if (be.isWavesComplete()) {
                if (!level.isClientSide) {
                    be.startAnimation();
                    level.setBlock(pos, state.setValue(ACTIVE, true), 3);
                    level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 100.0f, 0.5f);

                    player.sendSystemMessage(
                            Component.literal("§a§l✅ Рейд завершен! Шахта активирована!")
                    );
                }
                return InteractionResult.SUCCESS;
            }

            // ===== ЗАПУСКАЕМ РЕЙД =====
            if (!level.isClientSide) {
                System.out.println("useWithoutItem: запускаем рейд");
                be.activate();  // ← Теперь здесь state.isActive = true


                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 100.0f, 0.5f);

                player.sendSystemMessage(
                        Component.literal("§c⚔️ Начинается рейд! Всего §6" + be.getTotalWaves() + " §cволн!")
                );

                if (player instanceof ServerPlayer serverPlayer) {
                    be.addPlayerToBossBar(serverPlayer);
                }
            }
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MineControllerBlockEntity be) {
            if (player instanceof ServerPlayer serverPlayer) {
                be.removePlayerFromBossBar(serverPlayer);
            }
        }
        super.playerWillDestroy(level, pos, state, player);
        return state;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        System.out.println("!!! getTicker() ВЫЗВАН !!! level.isClientSide=" + level.isClientSide());

        if (!level.isClientSide) {
            System.out.println("getTicker: возвращаем серверный тикер");
            return createTickerHelper(type, ModBlockEntities.MINE_CONTROLLER.get(),
                    (lvl, pos, st, be) -> ((MineControllerBlockEntity) be).tick(lvl, pos, st));
        } else {
            System.out.println("getTicker: возвращаем клиентский тикер");
            return createTickerHelper(type, ModBlockEntities.MINE_CONTROLLER.get(),
                    (lvl, pos, st, be) -> ((MineControllerBlockEntity) be).clientTick());
        }
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }
}