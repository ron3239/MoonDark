package com.moonDark.dungeon.chess;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class ChessBoardHelper {

    public static final int SIZE = 8;
    public static final int CELL_SIZE = 5;

    private final BlockPos cornerPos;
    private final BlockPos[][] cellCenters = new BlockPos[SIZE][SIZE];
    private final List<BlockPos> allCells = new ArrayList<>();

    public ChessBoardHelper(BlockPos cornerPos) {
        this.cornerPos = cornerPos;
        calculateAllCells();
    }

    private void calculateAllCells() {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                int centerX = cornerPos.getX() + x * CELL_SIZE + CELL_SIZE / 2;
                int centerZ = cornerPos.getZ() + z * CELL_SIZE + CELL_SIZE / 2;
                cellCenters[x][z] = new BlockPos(centerX, cornerPos.getY(), centerZ);
                allCells.add(cellCenters[x][z]);
            }
        }
    }

    public BlockPos getCellCenter(int cellX, int cellZ) {
        return cellCenters[cellX][cellZ];
    }

    public List<BlockPos> getAllCells() {
        return new ArrayList<>(allCells);
    }

    public BlockPos getRandomCell() {
        return allCells.get((int) (Math.random() * allCells.size()));
    }

    public BlockPos getRandomCell(BlockPos exclude) {
        List<BlockPos> available = new ArrayList<>(allCells);
        available.remove(exclude);
        return available.get((int) (Math.random() * available.size()));
    }
}