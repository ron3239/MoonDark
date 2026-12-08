package com.moonDark.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Пилон Пустоты (правки 8, «Алтарь»): колонна из блоков, облик части выбирается сам по соседям —
 * нижний блок со ступенчатым основанием, верхний с кристаллом, между ними рунная колонна.
 * Одиночный пилон — всё сразу в одном блоке.
 */
public class PylonBlock extends Block {

    public enum Part implements StringRepresentable {
        SINGLE, BOTTOM, MIDDLE, TOP;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    private static final VoxelShape BOTTOM = Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(2, 3, 2, 14, 8, 14), Block.box(4, 8, 4, 12, 16, 12));
    private static final VoxelShape MIDDLE = Block.box(4, 0, 4, 12, 16, 12);
    private static final VoxelShape TOP = Shapes.or(Block.box(4, 0, 4, 12, 9, 12), Block.box(3, 9, 3, 13, 12, 13), Block.box(5, 12, 5, 11, 16, 11));
    private static final VoxelShape SINGLE = Shapes.or(Block.box(1, 0, 1, 15, 4, 15), Block.box(4, 4, 4, 12, 10, 12), Block.box(3, 10, 3, 13, 12, 13), Block.box(5, 12, 5, 11, 16, 11));

    public PylonBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.SINGLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    private Part partAt(BlockGetter level, BlockPos pos) {
        boolean below = level.getBlockState(pos.below()).is(this);
        boolean above = level.getBlockState(pos.above()).is(this);
        if (below && above) return Part.MIDDLE;
        if (below) return Part.TOP;
        if (above) return Part.BOTTOM;
        return Part.SINGLE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(PART, partAt(context.getLevel(), context.getClickedPos()));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir.getAxis() != Direction.Axis.Y) return state;
        return state.setValue(PART, partAt(level, pos));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case BOTTOM -> BOTTOM;
            case MIDDLE -> MIDDLE;
            case TOP -> TOP;
            case SINGLE -> SINGLE;
        };
    }
}
