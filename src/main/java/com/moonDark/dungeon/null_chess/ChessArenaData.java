package com.moonDark.dungeon.null_chess;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class ChessArenaData {

    // ===== КОНСТАНТЫ =====
    public static final int ARENA_SIZE = 8;          // 8x8 клеток
    public static final int CELL_SIZE = 5;           // 5 блоков на клетку
    public static final int TOTAL_WAVES = 5;         // 5 волн

    // ===== ПОЗИЦИИ =====
    private BlockPos cornerPos;                      // ЛЕВЫЙ НИЖНИЙ УГОЛ (начало отсчета)
    private BlockPos playerCell;                     // Клетка где стоит игрок (центр клетки)
    private List<BlockPos> dangerCells = new ArrayList<>();
    private List<ChessPieceData> pieces = new ArrayList<>();

    // ===== СОСТОЯНИЕ =====
    private int currentWave = 0;
    private int selectionTicks = 0;
    private boolean isSelectionPhase = true;
    private boolean isArenaActive = false;
    private boolean isCompleted = false;

    public ChessArenaData() {
        this.cornerPos = new BlockPos(0, 100, 0);
        this.currentWave = 0;
        this.selectionTicks = 0;
        this.isSelectionPhase = true;
    }

    // ===== ПОЛУЧИТЬ ЦЕНТР КЛЕТКИ ПО ИНДЕКСАМ =====
    public BlockPos getCellCenter(int cellX, int cellZ) {
        // cellX и cellZ от 0 до 7
        int x = cornerPos.getX() + cellX * CELL_SIZE + CELL_SIZE / 2;
        int z = cornerPos.getZ() + cellZ * CELL_SIZE + CELL_SIZE / 2;
        return new BlockPos(x, cornerPos.getY(), z);
    }

    // ===== ПОЛУЧИТЬ ИНДЕКСЫ КЛЕТКИ ПО ПОЗИЦИИ =====
    public int[] getCellIndex(BlockPos pos) {
        int x = (pos.getX() - cornerPos.getX()) / CELL_SIZE;
        int z = (pos.getZ() - cornerPos.getZ()) / CELL_SIZE;
        return new int[]{x, z};
    }

    // ===== ПРОВЕРИТЬ, ВНУТРИ ЛИ ПОЗИЦИЯ КЛЕТКИ =====
    public boolean isInCell(BlockPos playerPos, int cellX, int cellZ) {
        BlockPos center = getCellCenter(cellX, cellZ);
        int half = CELL_SIZE / 2;
        return playerPos.getX() >= center.getX() - half &&
                playerPos.getX() < center.getX() + half &&
                playerPos.getZ() >= center.getZ() - half &&
                playerPos.getZ() < center.getZ() + half;
    }

    // ===== ПОЛУЧИТЬ КЛЕТКУ, В КОТОРОЙ НАХОДИТСЯ ИГРОК =====
    public BlockPos getPlayerCell(BlockPos playerPos) {
        for (int x = 0; x < ARENA_SIZE; x++) {
            for (int z = 0; z < ARENA_SIZE; z++) {
                if (isInCell(playerPos, x, z)) {
                    return getCellCenter(x, z);
                }
            }
        }
        return null;
    }

    // ===== ПОЛУЧИТЬ ВСЕ КЛЕТКИ =====
    public List<BlockPos> getAllCells() {
        List<BlockPos> cells = new ArrayList<>();
        for (int x = 0; x < ARENA_SIZE; x++) {
            for (int z = 0; z < ARENA_SIZE; z++) {
                cells.add(getCellCenter(x, z));
            }
        }
        return cells;
    }

    // ===== ПОЛУЧИТЬ СЛУЧАЙНУЮ КЛЕТКУ =====
    public BlockPos getRandomCell() {
        List<BlockPos> cells = getAllCells();
        return cells.get(new java.util.Random().nextInt(cells.size()));
    }

    // ===== ПОЛУЧИТЬ СЛУЧАЙНУЮ КЛЕТКУ (КРОМЕ УКАЗАННОЙ) =====
    public BlockPos getRandomCell(BlockPos exclude) {
        List<BlockPos> cells = getAllCells();
        cells.remove(exclude);
        return cells.get(new java.util.Random().nextInt(cells.size()));
    }

    // ===== ГЕТТЕРЫ / СЕТТЕРЫ =====
    public BlockPos getCornerPos() { return cornerPos; }
    public void setCornerPos(BlockPos cornerPos) { this.cornerPos = cornerPos; }

    public BlockPos getPlayerCell() { return playerCell; }
    public void setPlayerCell(BlockPos cell) { this.playerCell = cell; }

    public List<BlockPos> getDangerCells() { return dangerCells; }
    public void setDangerCells(List<BlockPos> cells) { this.dangerCells = cells; }
    public void clearDangerCells() { this.dangerCells.clear(); }
    public void addDangerCell(BlockPos cell) { this.dangerCells.add(cell); }

    public List<ChessPieceData> getPieces() { return pieces; }
    public void setPieces(List<ChessPieceData> pieces) { this.pieces = pieces; }
    public void clearPieces() { this.pieces.clear(); }
    public void addPiece(ChessPieceData piece) { this.pieces.add(piece); }

    public int getCurrentWave() { return currentWave; }
    public void setCurrentWave(int wave) { this.currentWave = wave; }
    public void nextWave() { this.currentWave++; }

    public int getSelectionTicks() { return selectionTicks; }
    public void setSelectionTicks(int ticks) { this.selectionTicks = ticks; }
    public void tickSelection() { this.selectionTicks++; }
    public void resetSelectionTicks() { this.selectionTicks = 0; }

    public boolean isSelectionPhase() { return isSelectionPhase; }
    public void setSelectionPhase(boolean phase) { this.isSelectionPhase = phase; }

    public boolean isArenaActive() { return isArenaActive; }
    public void setArenaActive(boolean active) { this.isArenaActive = active; }

    public boolean isCompleted() { return isCompleted; }
    public void setCompleted(boolean completed) { this.isCompleted = completed; }

    public boolean isDead() {
        return currentWave > TOTAL_WAVES;
    }

    // ===== ПОЛУЧИТЬ ИМЯ КЛЕТКИ (ДЛЯ СООБЩЕНИЙ) =====
    public String getCellName(int cellX, int cellZ) {
        return "" + (char)('A' + cellX) + (cellZ + 1);
    }

    public String getCellName(BlockPos cell) {
        int[] index = getCellIndex(cell);
        return getCellName(index[0], index[1]);
    }
}