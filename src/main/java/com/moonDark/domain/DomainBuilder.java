package com.moonDark.domain;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * Остров участка. Круглая площадка с сеткой клеток по 4 блока (по ней удобно ставить здания в камере
 * сверху), край — кирпич с фонарями, снизу скальный конус. Радиус задаёт уровень Замка: при
 * улучшении остров дорастает, старый край становится полом. Здания строит {@link DomainLogic}
 * по чертежам {@link BuildingBlueprints}.
 */
public final class DomainBuilder {

    /** Полуразмер Замка (17 × 17). */
    public static final int CASTLE_HALF = BuildingType.CASTLE.width() / 2;
    /** Шаг сетки клеток на полу. */
    public static final int CELL = 4;
    private static final int POSTS = 12;

    private DomainBuilder() {
    }

    /** Пол острова в точке (относительно центра); null — за краем. */
    public static BlockState floor(int dx, int dz, int radius) {
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > radius + 0.5) return null;
        if (dist > radius - 1) return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        boolean line = Math.floorMod(dx, CELL) == 0 || Math.floorMod(dz, CELL) == 0;
        return (line ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES).defaultBlockState();
    }

    /** Насыпать или расширить остров до радиуса {@code radius}. Пол под зданиями не трогается. */
    static void island(ServerLevel level, DomainManager.Plot plot, int radius) {
        BlockPos c = plot.center();
        int old = plot.islandRadius;
        if (old > 0 && old != radius) removePosts(level, c, old);
        BlockState rock = Blocks.BLACKSTONE.defaultBlockState();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                BlockState floor = floor(dx, dz, radius);
                if (floor == null) continue;
                double dist = Math.sqrt(dx * dx + dz * dz);
                // Старую середину не трогаем, кроме прежнего края (он становится полом)
                if (old > 0 && dist < old - 1.5) continue;
                if (plot.buildingAt(dx, dz) == null) set(level, c.offset(dx, -1, dz), floor);
                int depth = 1 + (int) ((radius - dist) / 3);
                for (int dy = 2; dy <= Math.min(depth, 12); dy++) set(level, c.offset(dx, -dy, dz), rock);
            }
        }
        for (int i = 0; i < POSTS; i++) {
            BlockPos post = post(c, radius, i);
            if (plot.buildingAt(post.getX() - c.getX(), post.getZ() - c.getZ()) != null) continue;
            set(level, post, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            set(level, post.above(), Blocks.SOUL_LANTERN.defaultBlockState());
        }
        plot.islandRadius = radius;
    }

    private static BlockPos post(BlockPos c, int radius, int i) {
        double angle = Math.PI * 2 * i / POSTS;
        return c.offset((int) Math.round(Math.cos(angle) * (radius - 1)), 0, (int) Math.round(Math.sin(angle) * (radius - 1)));
    }

    private static void removePosts(ServerLevel level, BlockPos c, int radius) {
        for (int i = 0; i < POSTS; i++) {
            BlockPos post = post(c, radius, i);
            if (level.getBlockState(post).is(Blocks.POLISHED_BLACKSTONE_BRICKS)) set(level, post, Blocks.AIR.defaultBlockState());
            if (level.getBlockState(post.above()).is(Blocks.SOUL_LANTERN)) set(level, post.above(), Blocks.AIR.defaultBlockState());
        }
    }

    /** Поставить чертёж здания целиком (здания без стройки, первый Замок, сверка при входе). */
    static void place(ServerLevel level, BlockPos origin, Blueprint bp) {
        for (Map.Entry<BlockPos, BlockState> e : Blueprint.buildOrder(bp.blocks())) {
            BlockPos pos = origin.offset(e.getKey());
            if (!level.getBlockState(pos).equals(e.getValue())) level.setBlock(pos, e.getValue(), Block.UPDATE_ALL);
        }
    }

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }
}
