package com.moonDark.domain;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Остров участка и Замок (этап 5, первый шаг). Остров — круглая площадка с сеткой клеток по 4 блока
 * (под будущую расстановку зданий в камере сверху), снизу — скальный конус. Замок — центр базы,
 * даётся с открытием владений; открытый двор без крыши, чтобы сверху было видно, что внутри.
 * Пока строится кодом; здания как данные — следующий шаг этапа 5.
 */
public final class DomainBuilder {

    /** Полуразмер Замка (11 × 11). */
    public static final int CASTLE_HALF = 5;
    /** Шаг сетки клеток на полу. */
    public static final int CELL = 4;

    private DomainBuilder() {
    }

    static void build(ServerLevel level, DomainManager.Plot plot, int radius) {
        BlockPos c = plot.center();
        island(level, c, radius);
        castle(level, c);
    }

    private static void island(ServerLevel level, BlockPos c, int radius) {
        BlockState tiles = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState grid = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState rim = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState rock = Blocks.BLACKSTONE.defaultBlockState();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius + 0.5) continue;
                boolean edge = dist > radius - 1;
                boolean line = Math.floorMod(dx, CELL) == 0 || Math.floorMod(dz, CELL) == 0;
                set(level, c.offset(dx, -1, dz), edge ? rim : line ? grid : tiles);
                // Скальный конус снизу: остров висит в пустоте
                int depth = 1 + (int) ((radius - dist) / 3);
                for (int dy = 2; dy <= Math.min(depth, 8); dy++) set(level, c.offset(dx, -dy, dz), rock);
            }
        }
        // Фонари по краю
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12;
            BlockPos post = c.offset((int) Math.round(Math.cos(angle) * (radius - 1)), 0, (int) Math.round(Math.sin(angle) * (radius - 1)));
            set(level, post, rim);
            set(level, post.above(), Blocks.SOUL_LANTERN.defaultBlockState());
        }
    }

    private static void castle(ServerLevel level, BlockPos c) {
        BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState trim = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        BlockState accent = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState floor = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        BlockState light = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
        int h = CASTLE_HALF;
        for (int dx = -h; dx <= h; dx++) {
            for (int dz = -h; dz <= h; dz++) {
                set(level, c.offset(dx, -1, dz), floor);
                boolean onWall = Math.abs(dx) == h || Math.abs(dz) == h;
                if (!onWall) continue;
                for (int dy = 0; dy <= 5; dy++) set(level, c.offset(dx, dy, dz), dy == 3 ? trim : wall);
                // Зубцы
                if ((dx + dz) % 2 == 0) set(level, c.offset(dx, 6, dz), wall);
            }
        }
        // Угловые башни 3 × 3 выше стен, с фиолетовым светом наверху
        for (int[] corner : new int[][]{{-h, -h}, {h, -h}, {-h, h}, {h, h}}) {
            for (int tx = -1; tx <= 1; tx++) {
                for (int tz = -1; tz <= 1; tz++) {
                    for (int dy = 0; dy <= 8; dy++) {
                        boolean core = tx == 0 && tz == 0;
                        set(level, c.offset(corner[0] + tx, dy, corner[1] + tz), core && dy % 3 == 1 ? accent : wall);
                    }
                }
            }
            set(level, c.offset(corner[0], 9, corner[1]), light);
        }
        // Ворота на юг: проход 3 × 4
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 3; dy++) set(level, c.offset(dx, dy, h), Blocks.AIR.defaultBlockState());
        }
        set(level, c.offset(-2, 4, h), accent);
        set(level, c.offset(2, 4, h), accent);
        // Сердце Замка во дворе
        set(level, c, accent);
        set(level, c.above(), light);
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }
}
