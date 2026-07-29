package com.moonDark.dungeon.null_chess;

import net.minecraft.core.BlockPos;

public class ChessPieceData {
    private ChessPiece type;
    private BlockPos currentCell;
    private BlockPos targetCell;
    private boolean isActive;

    public ChessPieceData(ChessPiece type, BlockPos currentCell) {
        this.type = type;
        this.currentCell = currentCell;
        this.targetCell = currentCell;
        this.isActive = true;
    }

    public ChessPiece getType() { return type; }
    public BlockPos getCurrentCell() { return currentCell; }
    public void setCurrentCell(BlockPos cell) { this.currentCell = cell; }
    public BlockPos getTargetCell() { return targetCell; }
    public void setTargetCell(BlockPos cell) { this.targetCell = cell; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { this.isActive = active; }
}