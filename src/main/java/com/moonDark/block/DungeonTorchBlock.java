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

    /** Пламя Чистилища: от светло-фиолетового к чёрно-лиловому. */
    private static final net.minecraft.core.particles.DustColorTransitionOptions FIRE = new net.minecraft.core.particles.DustColorTransitionOptions(
            new org.joml.Vector3f(0.86F, 0.55F, 1.0F), new org.joml.Vector3f(0.30F, 0.05F, 0.55F), 1.1F);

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

        // Чаша смещена к стене, на которой висит факел
        Direction facing = state.getValue(FACING);
        double x = pos.getX() + 0.5 - facing.getStepX() * 0.1875, y = pos.getY() + 1.1, z = pos.getZ() + 0.5 - facing.getStepZ() * 0.1875;
        for (int i = 0; i < 3; i++) {
            level.addParticle(FIRE, x + (random.nextDouble() - 0.5) * 0.18, y + random.nextDouble() * 0.45, z + (random.nextDouble() - 0.5) * 0.18, 0, 0.04, 0);
        }
        if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.WITCH, x, y + 0.3, z, 0, 0.03, 0);
        if (random.nextInt(8) == 0) level.addParticle(ParticleTypes.SMOKE, x, y + 0.5, z, 0, 0.02, 0);
    }
}