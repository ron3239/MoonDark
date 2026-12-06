package com.moonDark.domain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Чертёж здания: блоки относительно центра здания на уровне пола (y = 0 — первый блок над полом,
 * y = −1 — пол острова). Перед входом — сторона +Z (юг), как ворота Замка. Поворот применяется в конце.
 */
public final class Blueprint {

    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

    public Map<BlockPos, BlockState> blocks() {
        return blocks;
    }

    public int size() {
        return blocks.size();
    }

    // ===== Построение =====

    public Blueprint set(int x, int y, int z, BlockState state) {
        if (state.isAir()) blocks.remove(new BlockPos(x, y, z));
        else blocks.put(new BlockPos(x, y, z), state);
        return this;
    }

    public Blueprint set(int x, int y, int z, Block block) {
        return set(x, y, z, block.defaultBlockState());
    }

    public void clear(int x, int y, int z) {
        blocks.remove(new BlockPos(x, y, z));
    }

    public void clear(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) clear(x, y, z);
    }

    public BlockState get(int x, int y, int z) {
        return blocks.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
    }

    public void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, state);
    }

    public void box(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        box(x0, y0, z0, x1, y1, z1, block.defaultBlockState());
    }

    /** Стены прямоугольника без пола и крыши. */
    public void walls(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                set(x, y, z0, state);
                set(x, y, z1, state);
            }
            for (int z = z0; z <= z1; z++) {
                set(x0, y, z, state);
                set(x1, y, z, state);
            }
        }
    }

    public void walls(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        walls(x0, y0, z0, x1, y1, z1, block.defaultBlockState());
    }

    /** Зубцы по верху прямоугольника: через один. */
    public void crenels(int x0, int y, int z0, int x1, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            if (((x - x0) & 1) == 0) {
                set(x, y, z0, block);
                set(x, y, z1, block);
            }
        }
        for (int z = z0; z <= z1; z++) {
            if (((z - z0) & 1) == 0) {
                set(x0, y, z, block);
                set(x1, y, z, block);
            }
        }
    }

    /** Круг (диск) радиуса r. */
    public void disc(int cx, int y, int cz, double r, BlockState state) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++)
            for (int dz = -ri; dz <= ri; dz++)
                if (dx * dx + dz * dz <= r * r + 0.5) set(cx + dx, y, cz + dz, state);
    }

    public void disc(int cx, int y, int cz, double r, Block block) {
        disc(cx, y, cz, r, block.defaultBlockState());
    }

    /** Кольцо между радиусами r0 и r1. */
    public void ring(int cx, int y, int cz, double r0, double r1, BlockState state) {
        int ri = (int) Math.ceil(r1);
        for (int dx = -ri; dx <= ri; dx++)
            for (int dz = -ri; dz <= ri; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= r0 - 0.3 && d <= r1 + 0.3) set(cx + dx, y, cz + dz, state);
            }
    }

    public void pillar(int x, int y0, int z, int y1, Block block) {
        for (int y = y0; y <= y1; y++) set(x, y, z, block);
    }

    // ===== Состояния =====

    public static BlockState stair(Block block, Direction facing, boolean top) {
        return block.defaultBlockState().setValue(StairBlock.FACING, facing)
                .setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    public static BlockState facing(Block block, Direction facing) {
        BlockState s = block.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && facing.getAxis().isHorizontal()) {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.FACING)) return s.setValue(BlockStateProperties.FACING, facing);
        return s;
    }

    public static BlockState axis(Block block, Direction.Axis axis) {
        BlockState s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.AXIS) ? s.setValue(BlockStateProperties.AXIS, axis) : s;
    }

    public static BlockState lit(Block block) {
        BlockState s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.LIT) ? s.setValue(BlockStateProperties.LIT, true) : s;
    }

    public static BlockState slabTop(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
    }

    /** Двускатная крыша вдоль оси X над прямоугольником x0..x1, z0..z1, конёк на высоте y + (глубина/2). */
    public void gableRoofX(int x0, int x1, int z0, int z1, int y, Block stairs, Block ridge) {
        int depth = z1 - z0;
        for (int i = 0; i <= depth / 2; i++) {
            int zn = z0 + i, zs = z1 - i;
            for (int x = x0; x <= x1; x++) {
                if (zn < zs) {
                    set(x, y + i, zn, stair(stairs, Direction.SOUTH, false));
                    set(x, y + i, zs, stair(stairs, Direction.NORTH, false));
                } else {
                    set(x, y + i, zn, ridge);
                }
            }
        }
    }

    /** Шатровая (пирамидальная) крыша квадратной башни. */
    public void spire(int cx, int cz, int half, int y, Block stairs, Block top) {
        for (int i = 0; i <= half; i++) {
            int h = half - i;
            if (h == 0) {
                set(cx, y + i, cz, top);
                set(cx, y + i + 1, cz, top);
                break;
            }
            for (int d = -h; d <= h; d++) {
                set(cx + d, y + i, cz - h, stair(stairs, Direction.SOUTH, false));
                set(cx + d, y + i, cz + h, stair(stairs, Direction.NORTH, false));
                set(cx - h, y + i, cz + d, stair(stairs, Direction.EAST, false));
                set(cx + h, y + i, cz + d, stair(stairs, Direction.WEST, false));
            }
        }
    }

    // ===== Итог =====

    /** Повёрнутая копия: поворот по часовой на 90° × rotation вокруг центра. */
    public Blueprint rotated(int rotation) {
        rotation &= 3;
        if (rotation == 0) return this;
        Rotation rot = switch (rotation) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
        Blueprint out = new Blueprint();
        blocks.forEach((pos, state) -> out.blocks.put(pos.rotate(rot), state.rotate(rot)));
        return out;
    }

    /** Порядок постройки: снизу вверх, внутри слоя — от центра к краю. */
    public static List<Map.Entry<BlockPos, BlockState>> buildOrder(Map<BlockPos, BlockState> blocks) {
        List<Map.Entry<BlockPos, BlockState>> list = new ArrayList<>(blocks.entrySet());
        list.sort(Comparator.<Map.Entry<BlockPos, BlockState>>comparingInt(e -> e.getKey().getY())
                .thenComparingInt(e -> e.getKey().getX() * e.getKey().getX() + e.getKey().getZ() * e.getKey().getZ()));
        return list;
    }
}
