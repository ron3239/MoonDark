package com.moonDark.dungeon.hall;

import com.moonDark.block.DungeonTorchBlock;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.ThemeBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Кисть Чистилища: чёрный камень, фиолетовый свет, колонны, обломки шахматных фигур и парящие глыбы.
 * Всё случайное считается от фиксированного зерна, поэтому повторная постройка ложится в те же блоки.
 */
final class PurgatoryKit {

    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    static final BlockState BRICKS = of(ThemeBlocks.Form.BRICKS), TILES = of(ThemeBlocks.Form.TILES), PANEL = of(ThemeBlocks.Form.PANEL),
            CHISELED = of(ThemeBlocks.Form.CHISELED), PILLAR = of(ThemeBlocks.Form.PILLAR), INLAY = of(ThemeBlocks.Form.INLAY),
            CRYSTAL = of(ThemeBlocks.Form.CRYSTAL), LAMP = of(ThemeBlocks.Form.LAMP), CORE = of(ThemeBlocks.Form.CORE), GRATE = of(ThemeBlocks.Form.GRATE),
            PEDESTAL = of(ThemeBlocks.Form.PEDESTAL), SLAB = of(ThemeBlocks.Form.TILES_SLAB),
            STONE = Blocks.POLISHED_BLACKSTONE.defaultBlockState(), CRACK = Blocks.CRYING_OBSIDIAN.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    /** Радиусы фигур по высоте: силуэт вытачивается, как на токарном станке. */
    static final double[] PAWN = {5, 5, 4, 3, 2.4, 2, 2, 1.8, 2.2, 3.2, 2.2, 3.2, 3.7, 3.7, 3.2, 2},
            BISHOP = {5, 5, 4, 3, 2.4, 2, 2, 2, 2, 3, 2, 2.7, 3.2, 3.2, 2.8, 2.2, 1.4, 0.8},
            ROOK = {5, 5, 4.4, 3.4, 3, 3, 3, 3, 3, 3.6, 4.5, 4.5, 4.5},
            QUEEN = {5.5, 5.5, 4.4, 3.2, 2.6, 2.2, 2, 2, 2, 2, 2.4, 3.2, 2.2, 2.4, 2.8, 3.4, 4.2, 4.2, 1.5, 1.2};

    private final ServerLevel level;
    private final BlockPos origin;
    private final RandomSource random;
    private final List<BlockPos> bars = new ArrayList<>();

    PurgatoryKit(ServerLevel level, BlockPos origin, long seed) {
        this.level = level;
        this.origin = origin;
        this.random = RandomSource.create(seed);
    }

    private static BlockState of(ThemeBlocks.Form form) {
        return ThemeBlocks.get(ThemeBlocks.Theme.VOID, form).defaultBlockState();
    }

    void set(int x, int y, int z, BlockState state) {
        BlockPos pos = origin.offset(x, y, z);
        if (level.getBlockState(pos) != state) level.setBlock(pos, state, FLAGS);
        if (state == GRATE) bars.add(pos);
    }

    void column(int x, int z, int from, int to, BlockState state) {
        for (int y = from; y <= to; y++) set(x, y, z, state);
    }

    /** Чёрный камень с редкими трещинами. */
    BlockState masonry() {
        float r = random.nextFloat();
        return r < 0.02F ? CRACK : r < 0.2F ? STONE : BRICKS;
    }

    /** Свет без источника: в измерении данжа нет неба. */
    static BlockState light(int power) {
        return Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, power);
    }

    void torch(int x, int y, int z, Direction facing) {
        set(x, y, z, ModBlocks.FLAME.get().defaultBlockState().setValue(DungeonTorchBlock.FACING, facing));
    }

    /**
     * Фигура по силуэту. {@code size} — масштаб, выше {@code cut} она отколота наискось.
     * Стоит на глыбе, которая сужается вниз, если {@code island}.
     */
    void figure(int x, int y, int z, double[] profile, double size, double cut, boolean island) {
        int height = (int) Math.round(profile.length * size);
        double angle = random.nextDouble() * Mth.TWO_PI, lx = Math.cos(angle) * 0.55, lz = Math.sin(angle) * 0.55;
        for (int h = 0; h < height; h++) {
            int row = Math.min(profile.length - 1, (int) (h / size));
            double r = profile[row] * size;
            boolean collar = row > 0 && row < profile.length - 1 && profile[row] > profile[row - 1] && profile[row] > profile[row + 1];
            int n = Mth.ceil(r);
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > r + 0.3 || d < r - 1.8 && h < height - 2) continue;
                    if (h > cut + dx * lx + dz * lz + random.nextFloat() - 0.5) continue;
                    set(x + dx, y + h, z + dz, collar ? INLAY : masonry());
                }
            }
        }
        if (!island) return;
        double r = profile[0] * size + 2.5;
        for (int h = 1; r > 0.8; h++, r *= 0.72) blob(x, y - h, z, r, 0.6, r, masonry());
    }

    void blob(int x, int y, int z, double rx, double ry, double rz, BlockState state) {
        for (int dx = -Mth.ceil(rx); dx <= rx + 1; dx++)
            for (int dy = -Mth.ceil(ry); dy <= ry + 1; dy++)
                for (int dz = -Mth.ceil(rz); dz <= rz + 1; dz++)
                    if (Mth.square(dx / rx) + Mth.square(dy / ry) + Mth.square(dz / rz) <= 0.75 + random.nextFloat() * 0.35) set(x + dx, y + dy, z + dz, state);
    }

    /** Глыба, повисшая в пустоте; изредка со светящимся осколком. */
    void debris(int x, int y, int z) {
        double r = 1.4 + random.nextDouble() * 2;
        blob(x, y, z, r, r * 0.7, r, random.nextInt(3) == 0 ? STONE : BRICKS);
        if (random.nextBoolean()) set(x, y + Mth.ceil(r * 0.7) + 1, z, CRYSTAL);
    }

    RandomSource random() {
        return random;
    }

    /** Решётки соединяются с соседями — после того, как всё поставлено. */
    void finish() {
        for (BlockPos pos : bars) {
            BlockState state = level.getBlockState(pos);
            if (state.is(GRATE.getBlock())) level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), FLAGS);
        }
    }
}
