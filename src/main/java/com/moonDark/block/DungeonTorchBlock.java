package com.moonDark.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

public class DungeonTorchBlock extends Block {

    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final VoxelShape BASE_SHAPE = Shapes.or(
            Shapes.box(0.375, 0.0, 0.625, 0.625, 0.125, 0.875),
            Shapes.box(0.375, 0.125, 0.625, 0.625, 0.875, 0.875),
            Shapes.box(0.25, 0.875, 0.5, 0.75, 1.0, 1.0),
            Shapes.box(0.375, 0.875, 0.625, 0.625, 1.375, 0.875),
            Shapes.box(0.25, 0.875, 0.625, 0.375, 1.125, 0.875),
            Shapes.box(0.625, 0.875, 0.625, 0.75, 1.125, 0.875)
    );

    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        SHAPES[0] = rotateShape(BASE_SHAPE, Direction.NORTH);
        SHAPES[1] = rotateShape(BASE_SHAPE, Direction.EAST);
        SHAPES[2] = rotateShape(BASE_SHAPE, Direction.SOUTH);
        SHAPES[3] = rotateShape(BASE_SHAPE, Direction.WEST);
    }

    private static VoxelShape rotateShape(VoxelShape shape, Direction direction) {
        VoxelShape[] buffer = new VoxelShape[]{shape};
        for (int i = 0; i < direction.get2DDataValue(); i++) {
            buffer[0] = rotateShape90(buffer[0]);
        }
        return buffer[0];
    }

    private static VoxelShape rotateShape90(VoxelShape shape) {
        VoxelShape[] buffer = new VoxelShape[]{Shapes.empty()};
        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
            buffer[0] = Shapes.or(buffer[0], Shapes.box(
                    1 - maxZ, minY, minX,
                    1 - minZ, maxY, maxX
            ));
        });
        return buffer[0];
    }

    public DungeonTorchBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(LIT, true)
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    // ===== СВЕТ =====
    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(LIT) ? 8 : 0;
    }


    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;

        double baseX = pos.getX() + 0.5;
        double baseY = pos.getY() + 1.0;
        double baseZ = pos.getZ() + 0.6875;

        // ===== 1. ЯДРО ОГНЯ (1-2 статичные частицы) =====
        // Остаются на месте, создают основу
        for (int i = 0; i < 2; i++) {
            level.addParticle(
                    ParticleTypes.FLAME,
                    baseX + (random.nextDouble() - 0.5) * 0.1,
                    baseY + random.nextDouble() * 0.1,
                    baseZ + (random.nextDouble() - 0.5) * 0.1,
                    0, 0, 0  // ← Нет движения
            );
        }

        // ===== 2. ЯЗЫКИ ПЛАМЕНИ (поднимаются вверх) =====
        // 3-4 частицы летят вверх с разной скоростью
        for (int i = 0; i < 4; i++) {
            level.addParticle(
                    ParticleTypes.FLAME,
                    baseX + (random.nextDouble() - 0.5) * 0.15,
                    baseY + random.nextDouble() * 0.1,
                    baseZ + (random.nextDouble() - 0.5) * 0.15,
                    (random.nextDouble() - 0.5) * 0.02,
                    0.06 + random.nextDouble() * 0.04,  // ← Летят вверх
                    (random.nextDouble() - 0.5) * 0.02
            );
        }

        // ===== 3. ИСКРЫ (быстро летят вверх) =====
        for (int i = 0; i < 2; i++) {
            level.addParticle(
                    ParticleTypes.SMALL_FLAME,
                    baseX + (random.nextDouble() - 0.5) * 0.1,
                    baseY + 0.1 + random.nextDouble() * 0.1,
                    baseZ + (random.nextDouble() - 0.5) * 0.1,
                    (random.nextDouble() - 0.5) * 0.03,
                    0.08 + random.nextDouble() * 0.04,
                    (random.nextDouble() - 0.5) * 0.03
            );
        }

        // ===== 4. ДЫМ (завершение) =====
        if (level.getGameTime() % 2 == 0) {
            level.addParticle(
                    ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    baseX + (random.nextDouble() - 0.5) * 0.05,
                    baseY + 0.3 + random.nextDouble() * 0.3,
                    baseZ + (random.nextDouble() - 0.5) * 0.05,
                    0.0,
                    0.02 + random.nextDouble() * 0.01,
                    0.0
            );
        }

        // ===== 5. ФИОЛЕТОВОЕ СВЕЧЕНИЕ (эффект магии) =====
        if (level.getGameTime() % 3 == 0) {
            level.addParticle(
                    ParticleTypes.ENCHANT,
                    baseX + (random.nextDouble() - 0.5) * 0.2,
                    baseY + random.nextDouble() * 0.2,
                    baseZ + (random.nextDouble() - 0.5) * 0.2,
                    (random.nextDouble() - 0.5) * 0.01,
                    0.01 + random.nextDouble() * 0.01,
                    (random.nextDouble() - 0.5) * 0.01
            );
        }
    }
}