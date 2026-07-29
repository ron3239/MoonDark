package com.moonDark.dungeon.chess;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class ChessPieceData {
    private final ChessPieceType type;
    private final BlockPos startCell;
    private BlockPos targetCell;
    private List<BlockPos> targetPath = new ArrayList<>(); // ← НОВОЕ ПОЛЕ
    private List<BlockPos> dangerZone = new ArrayList<>();

    public ChessPieceData(ChessPieceType type, BlockPos startCell) {
        this.type = type;
        this.startCell = startCell;
        this.targetCell = startCell;
    }

    public ChessPieceType getType() { return type; }
    public BlockPos getStartCell() { return startCell; }
    public BlockPos getTargetCell() { return targetCell; }
    public void setTargetCell(BlockPos target) { this.targetCell = target; }
    public List<BlockPos> getDangerZone() { return dangerZone; }
    public void setDangerZone(List<BlockPos> zone) { this.dangerZone = zone; }

    public List<BlockPos> getTargetPath() { return targetPath; }
    public void setTargetPath(List<BlockPos> path) { this.targetPath = path; }
}