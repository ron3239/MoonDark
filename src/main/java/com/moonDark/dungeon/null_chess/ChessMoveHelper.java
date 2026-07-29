package com.moonDark.dungeon.null_chess;

import net.minecraft.core.BlockPos;

import java.util.*;

public class ChessMoveHelper {

    private static final Random RANDOM = new Random();

    // ===== ПОЛУЧИТЬ ВСЕ КЛЕТКИ =====
    public static List<BlockPos> getAllCells(BlockPos corner, int size, int cellSize) {
        List<BlockPos> cells = new ArrayList<>();
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                int posX = corner.getX() + x * cellSize + cellSize / 2;
                int posZ = corner.getZ() + z * cellSize + cellSize / 2;
                cells.add(new BlockPos(posX, corner.getY(), posZ));
            }
        }
        return cells;
    }

    // ===== ПОЛУЧИТЬ КЛЕТКУ ПО КООРДИНАТАМ =====
    public static BlockPos getCellAt(BlockPos corner, int cellX, int cellZ, int cellSize) {
        int posX = corner.getX() + cellX * cellSize + cellSize / 2;
        int posZ = corner.getZ() + cellZ * cellSize + cellSize / 2;
        return new BlockPos(posX, corner.getY(), posZ);
    }

    // ===== ПОЛУЧИТЬ ИНДЕКС КЛЕТКИ =====
    public static int[] getCellIndex(BlockPos corner, BlockPos cell, int cellSize) {
        int cellX = (cell.getX() - corner.getX()) / cellSize;
        int cellZ = (cell.getZ() - corner.getZ()) / cellSize;
        return new int[]{cellX, cellZ};
    }

    // ===== ПРОВЕРИТЬ, ВНУТРИ ЛИ КЛЕТКИ =====
    public static boolean isInCell(BlockPos pos, BlockPos corner, int cellX, int cellZ, int cellSize) {
        BlockPos center = getCellAt(corner, cellX, cellZ, cellSize);
        int half = cellSize / 2;
        return pos.getX() >= center.getX() - half &&
                pos.getX() < center.getX() + half &&
                pos.getZ() >= center.getZ() - half &&
                pos.getZ() < center.getZ() + half;
    }

    // ===== ПОЛУЧИТЬ КЛЕТКУ, В КОТОРОЙ НАХОДИТСЯ ИГРОК =====
    public static BlockPos getPlayerCell(BlockPos playerPos, BlockPos corner, int size, int cellSize) {
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                if (isInCell(playerPos, corner, x, z, cellSize)) {
                    return getCellAt(corner, x, z, cellSize);
                }
            }
        }
        return null;
    }

    // ===== ВЫБРАТЬ СЛУЧАЙНУЮ КЛЕТКУ (КРОМЕ УКАЗАННОЙ) =====
    public static BlockPos getRandomCell(BlockPos corner, int size, int cellSize, BlockPos exclude) {
        List<BlockPos> cells = getAllCells(corner, size, cellSize);
        cells.remove(exclude);
        return cells.get(RANDOM.nextInt(cells.size()));
    }

    // ===== ХОД ПЕШКИ =====
    public static BlockPos getPawnMove(BlockPos corner, int size, int cellSize, BlockPos exclude) {
        return getRandomCell(corner, size, cellSize, exclude);
    }

    // ===== ХОД ФЕРЗЯ (ЛИНИЯ) =====
    public static List<BlockPos> getQueenLine(BlockPos corner, BlockPos startCell, int size, int cellSize) {
        List<BlockPos> line = new ArrayList<>();
        int[] index = getCellIndex(corner, startCell, cellSize);
        int cellX = index[0];
        int cellZ = index[1];

        int direction = RANDOM.nextInt(4);

        switch (direction) {
            case 0: // По X вправо
                for (int x = cellX + 1; x < size; x++) {
                    line.add(getCellAt(corner, x, cellZ, cellSize));
                }
                break;
            case 1: // По X влево
                for (int x = cellX - 1; x >= 0; x--) {
                    line.add(getCellAt(corner, x, cellZ, cellSize));
                }
                break;
            case 2: // По Z вперед
                for (int z = cellZ + 1; z < size; z++) {
                    line.add(getCellAt(corner, cellX, z, cellSize));
                }
                break;
            case 3: // По Z назад
                for (int z = cellZ - 1; z >= 0; z--) {
                    line.add(getCellAt(corner, cellX, z, cellSize));
                }
                break;
        }
        return line;
    }

    // ===== ХОД КОНЯ (БУКВОЙ "Г") =====
    public static List<BlockPos> getKnightPath(BlockPos corner, BlockPos startCell, int size, int cellSize) {
        List<BlockPos> path = new ArrayList<>();
        int[] index = getCellIndex(corner, startCell, cellSize);
        int cellX = index[0];
        int cellZ = index[1];

        int[][] moves = {
                {2, 1}, {2, -1}, {-2, 1}, {-2, -1},
                {1, 2}, {1, -2}, {-1, 2}, {-1, -2}
        };

        List<int[]> shuffled = Arrays.asList(moves);
        Collections.shuffle(shuffled);

        for (int[] move : shuffled) {
            int newX = cellX + move[0];
            int newZ = cellZ + move[1];

            if (newX >= 0 && newX < size && newZ >= 0 && newZ < size) {
                BlockPos target = getCellAt(corner, newX, newZ, cellSize);
                path.add(target);

                // Промежуточные клетки (для проверки попадания игрока)
                BlockPos intermediate1 = getCellAt(corner, cellX + (move[0] > 0 ? 1 : -1), cellZ, cellSize);
                BlockPos intermediate2 = getCellAt(corner, cellX + move[0], cellZ + (move[1] > 0 ? 1 : -1), cellSize);

                path.add(intermediate1);
                path.add(intermediate2);

                return path;
            }
        }

        path.add(startCell);
        return path;
    }
}