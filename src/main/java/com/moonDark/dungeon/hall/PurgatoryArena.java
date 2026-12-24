package com.moonDark.dungeon.hall;

import com.moonDark.MoonDark;
import com.moonDark.block.DungeonTorchBlock;
import com.moonDark.entity.figure.ArenaFigureEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;

import static com.moonDark.dungeon.hall.PurgatoryKit.*;

/**
 * Арена Чистилища — «Расчёт» и вход в данж (геймкарта, раздел 12): шахматная доска из чёрных и
 * тёмно-фиолетовых плит в клетке аркад посреди пустоты, вокруг — расколотые фигуры павших партий.
 * Три больших огня на восточной стене и три у входа показывают, сколько смертей осталось.
 * <p>
 * Координаты от начала экземпляра: пол на y = 0, доска x 7…46, z 1…40, площадка входа x 0…6, z 15…26.
 * Автор может заменить арену структурой {@code moon_dark:hall/arena}.
 */
public final class PurgatoryArena {

    private static final ResourceLocation STRUCTURE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "hall/arena");
    private static final int X0 = 7, Z0 = 1, SIZE = 40;
    private static final int WEST = 5, EAST = 48, NORTH = -1, SOUTH = 42;
    private static final int GATE_FROM = 15, GATE_TO = 26;
    private static final int WALL_TOP = 9;

    /** Огни: три на дальней стене и три у входа; номер огня один и тот же. */
    private static final int[] FAR_TORCH_Z = {9, 20, 31}, NEAR_TORCH_Z = {17, 20, 23};

    private PurgatoryArena() {
    }

    public static void build(ServerLevel level, BlockPos origin) {
        // Фигуры и барьеры, оставшиеся от прерванной партии
        AABB box = new AABB(origin.getX() - 2, origin.getY() - 2, origin.getZ() - 3, origin.getX() + 52, origin.getY() + 20, origin.getZ() + 45);
        level.getEntitiesOfClass(ArenaFigureEntity.class, box).forEach(ArenaFigureEntity::discard);

        var template = level.getStructureManager().get(STRUCTURE);
        if (template.isPresent()) {
            template.get().placeInWorld(level, origin, origin, new StructurePlaceSettings().setRotation(Rotation.NONE).setMirror(Mirror.NONE), level.random, Block.UPDATE_ALL);
            return;
        }
        PurgatoryKit k = new PurgatoryKit(level, origin, 20);
        for (int x = X0 - 1; x < X0 + SIZE + 1; x++) for (int z = Z0 - 1; z < Z0 + SIZE + 1; z++) for (int y = 1; y <= 5; y++) k.set(x, y, z, AIR);
        board(k);
        arcade(k);
        entrance(k);
        surroundings(k);
        for (int x = X0 + 2; x < X0 + SIZE; x += 7) for (int z = Z0 + 2; z < Z0 + SIZE; z += 7) k.set(x, 7, z, light(14));
        k.finish();
    }

    /** Клетка 5 × 5: рамка, уголки зоны 3 × 3 (по ним встаёт барьер) и середина. */
    private static BlockState boardFloor(int x, int z) {
        boolean dark = (x / 5 + z / 5) % 2 == 0;
        int dx = Math.abs(x % 5 - 2), dz = Math.abs(z % 5 - 2);
        if (dark) return dx == 1 && dz == 1 ? PANEL : TILES;
        return dx == 1 && dz == 1 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.PURPLE_CONCRETE.defaultBlockState();
    }

    private static void board(PurgatoryKit k) {
        for (int x = X0 - 1; x <= X0 + SIZE; x++) {
            for (int z = Z0 - 1; z <= Z0 + SIZE; z++) {
                boolean frame = x < X0 || z < Z0 || x == X0 + SIZE || z == Z0 + SIZE;
                k.set(x, 0, z, !frame ? boardFloor(x - X0, z - Z0) : (x - X0 + 1) % 5 == 0 && (z - Z0 + 1) % 5 == 0 ? CHISELED : STONE);
                k.set(x, -1, z, BRICKS);
            }
        }
    }

    /** Стена аркад вокруг доски: низкий парапет с решёткой, колонны через пять блоков, балка сверху. */
    private static void arcade(PurgatoryKit k) {
        for (int x = WEST; x <= EAST; x++) {
            wall(k, x, NORTH, x - WEST);
            wall(k, x, SOUTH, x - WEST);
        }
        for (int z = NORTH + 1; z < SOUTH; z++) {
            if (z < GATE_FROM - 1 || z > GATE_TO + 1) wall(k, WEST, z, z);
            wall(k, EAST, z, z);
        }
        // Три огня на дальней стене: глухая плита, ниша и сам огонь
        for (int tz : FAR_TORCH_Z) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = 1; y <= 12 - Math.abs(dz); y++) {
                    boolean edge = Math.abs(dz) == 3 || y == 12 - Math.abs(dz);
                    k.set(EAST, y, tz + dz, edge ? PILLAR : k.masonry());
                    k.set(EAST + 1, y, tz + dz, BRICKS);
                }
            }
            k.torch(EAST - 1, 6, tz, Direction.WEST);
        }
    }

    private static void wall(PurgatoryKit k, int x, int z, int i) {
        k.set(x, -1, z, BRICKS);
        k.set(x, 0, z, BRICKS);
        if (Math.floorMod(i, 6) == 0) {
            k.column(x, z, 1, WALL_TOP, PILLAR);
            k.set(x, 1, z, CHISELED);
            k.set(x, 5, z, CHISELED);
            k.set(x, WALL_TOP + 1, z, CHISELED);
            k.set(x, WALL_TOP + 2, z, CRYSTAL);
            return;
        }
        boolean corbel = Math.floorMod(i, 6) == 1 || Math.floorMod(i, 6) == 5;
        k.set(x, 1, z, k.masonry());
        k.set(x, 2, z, GRATE);
        k.column(x, z, 3, WALL_TOP - 2, AIR);
        k.set(x, WALL_TOP - 1, z, corbel ? BRICKS : AIR);
        k.set(x, WALL_TOP, z, Math.floorMod(i, 6) == 3 ? INLAY : BRICKS);
    }

    /** Площадка входа: дорожка к доске, огни за спиной, на боковых стенах — схемы ходов. */
    private static void entrance(PurgatoryKit k) {
        for (int x = -1; x <= WEST; x++) {
            for (int z = GATE_FROM - 1; z <= GATE_TO + 1; z++) {
                boolean wall = x == -1 || z == GATE_FROM - 1 || z == GATE_TO + 1;
                k.set(x, -1, z, BRICKS);
                if (!wall) {
                    k.set(x, 0, z, z == 20 || z == 21 ? INLAY : (x + z) % 2 == 0 ? TILES : STONE);
                    k.column(x, z, 1, 8, AIR);
                    continue;
                }
                boolean post = x == -1 && (z - GATE_FROM + 1) % 13 == 0 || x == WEST;
                for (int y = 0; y <= 8; y++) k.set(x, y, z, post ? PILLAR : y == 8 ? INLAY : k.masonry());
                k.set(x, 9, z, post ? CRYSTAL : AIR);
            }
        }
        k.set(2, 7, 21, light(13));
        for (int tz : NEAR_TORCH_Z) k.torch(0, 4, tz, Direction.EAST);
        // Белым — где фигура стоит, красным — куда ударит; конь всегда идёт сначала длинным плечом
        String[] knight = {".....", "..rr.", "..r..", "..r..", "..w.."}, queen = {"r.r.r", ".rrr.", "rrwrr", ".rrr.", "r.r.r"};
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 5; col++) {
                k.set(col, 6 - row, GATE_FROM - 1, scheme(knight[row].charAt(col), row + col));
                k.set(col, 6 - row, GATE_TO + 1, scheme(queen[row].charAt(col), row + col));
            }
        }
    }

    private static BlockState scheme(char c, int i) {
        return (c == 'r' ? Blocks.RED_CONCRETE : c == 'w' ? Blocks.CHISELED_QUARTZ_BLOCK : i % 2 == 0 ? Blocks.BLACK_CONCRETE : Blocks.PURPLE_CONCRETE).defaultBlockState();
    }

    /** Павшие партии: расколотые фигуры на глыбах и обломки в пустоте. */
    private static void surroundings(PurgatoryKit k) {
        k.figure(14, -5, -13, PAWN, 1.0, 11, true);
        k.figure(30, -7, -16, QUEEN, 1.1, 40, true);
        k.figure(44, -4, -13, ROOK, 1.0, 9, true);
        k.figure(12, -6, 57, BISHOP, 1.1, 40, true);
        k.figure(28, -4, 55, ROOK, 1.1, 40, true);
        k.figure(43, -6, 57, PAWN, 1.0, 8, true);
        k.figure(66, -8, 21, QUEEN, 1.5, 22, true);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8 + k.random().nextDouble() * 0.3, r = 38 + k.random().nextInt(12);
            k.debris(27 + (int) (Math.cos(a) * (r + 6)), -4 + k.random().nextInt(20), 21 + (int) (Math.sin(a) * r));
        }
    }

    /** Огонь горит, если его номер меньше числа оставшихся; камни вокруг загораются и гаснут вместе с ним. */
    public static void setTorches(ServerLevel level, BlockPos origin, int lit) {
        for (int i = 0; i < 3; i++) {
            boolean on = i < lit;
            torch(level, origin.offset(0, 4, NEAR_TORCH_Z[i]), on);
            torch(level, origin.offset(EAST - 1, 6, FAR_TORCH_Z[i]), on);
            halo(level, origin.offset(-1, 6, NEAR_TORCH_Z[i]), on);
            for (int[] d : new int[][]{{8, 0}, {4, 0}, {6, 2}, {6, -2}}) halo(level, origin.offset(EAST, d[0], FAR_TORCH_Z[i] + d[1]), on);
        }
    }

    private static void torch(ServerLevel level, BlockPos pos, boolean on) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DungeonTorchBlock) level.setBlock(pos, state.setValue(DungeonTorchBlock.LIT, on), Block.UPDATE_ALL);
    }

    private static void halo(ServerLevel level, BlockPos pos, boolean on) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir()) level.setBlock(pos, on ? LAMP : PANEL, Block.UPDATE_ALL);
    }
}
