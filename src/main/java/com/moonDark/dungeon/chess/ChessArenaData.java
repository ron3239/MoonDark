package com.moonDark.dungeon.chess;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class ChessArenaData {

    private BlockPos cornerPos;
    private int currentWave = 0;
    private int selectionTicks = 0;
    private boolean isSelectionPhase = true;
    private boolean isArenaActive = false;
    private boolean isCompleted = false;
    private BlockPos playerCell;
    private final List<ChessPieceData> pieces = new ArrayList<>();
    private final List<BlockPos> dangerCells = new ArrayList<>();

    private List<BlockPos> placeBarriers = new ArrayList<>();

    public BlockPos getCornerPos() { return cornerPos; }
    public void setCornerPos(BlockPos cornerPos) { this.cornerPos = cornerPos; }

    public List<BlockPos> getPlaceBarriers() { return placeBarriers; }
    public void setPlaceBarriers(List<BlockPos> cell) { this.placeBarriers = cell; }

    public int getCurrentWave() { return currentWave; }
    public void setCurrentWave(int wave) { this.currentWave = wave; }
    public void nextWave() { this.currentWave++; }
    public boolean isDead() { return currentWave > 5; }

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

    public BlockPos getPlayerCell() { return playerCell; }
    public void setPlayerCell(BlockPos cell) { this.playerCell = cell; }

    public List<ChessPieceData> getPieces() { return pieces; }
    public void clearPieces() { pieces.clear(); }
    public void addPiece(ChessPieceData piece) { pieces.add(piece); }

    public List<BlockPos> getDangerCells() { return dangerCells; }
    public void clearDangerCells() { dangerCells.clear(); }
    public void addDangerCell(BlockPos cell) { dangerCells.add(cell); }
    public void addAllDangerCells(List<BlockPos> cells) { dangerCells.addAll(cells); }
}