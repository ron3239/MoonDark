package com.moonDark.dungeon.chess;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ChessArenaData {

    /** Число раундов «Расчёта», см. {@link CalculationRounds}. */
    public static final int RAID_TOTAL_WAVES = CalculationRounds.count();
    public static final int FARM_TOTAL_TICKS = 12000;

    private ArenaMode mode = ArenaMode.RAID;
    private BlockPos cornerPos;
    /** Измерение, где стоит доска: барьеры и фигуры убираются именно там. */
    private ResourceKey<Level> dimension = Level.OVERWORLD;
    private int currentWave = 0;
    private int selectionTicks = 0;
    private int farmTimer = 0;
    private boolean isSelectionPhase = true;
    private boolean isArenaActive = false;
    private boolean isCompleted = false;
    private boolean hasPlayerDied = false;
    private BlockPos playerCell;
    private final List<ChessPieceData> pieces = new ArrayList<>();
    private final List<BlockPos> dangerCells = new ArrayList<>();
    private final Set<Integer> pieceEntityIds = new HashSet<>();
    private List<BlockPos> placeBarriers = new ArrayList<>();

    /** Пол, поверх которого показаны опасные клетки: что вернуть на место. */
    private final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> painted = new java.util.HashMap<>();

    public java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> getPainted() { return painted; }

    public ArenaMode getMode() { return mode; }
    public void setMode(ArenaMode mode) { this.mode = mode; }

    public ResourceKey<Level> getDimension() { return dimension; }
    public void setDimension(ResourceKey<Level> dimension) { this.dimension = dimension; }

    public BlockPos getCornerPos() { return cornerPos; }
    public void setCornerPos(BlockPos cornerPos) { this.cornerPos = cornerPos; }

    public List<BlockPos> getPlaceBarriers() { return placeBarriers; }
    public void setPlaceBarriers(List<BlockPos> cell) { this.placeBarriers = cell; }

    public int getCurrentWave() { return currentWave; }
    public void setCurrentWave(int wave) { this.currentWave = wave; }
    public void nextWave() { this.currentWave++; }
    public boolean isDead() {
        if (mode == ArenaMode.RAID) return currentWave > RAID_TOTAL_WAVES;
        return farmTimer >= FARM_TOTAL_TICKS;
    }

    public int getFarmTimer() { return farmTimer; }
    public void setFarmTimer(int ticks) { this.farmTimer = ticks; }
    public void tickFarmTimer() { this.farmTimer++; }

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

    public boolean hasPlayerDied() { return hasPlayerDied; }
    public void setPlayerDied(boolean died) { this.hasPlayerDied = died; }

    public BlockPos getPlayerCell() { return playerCell; }
    public void setPlayerCell(BlockPos cell) { this.playerCell = cell; }

    public List<ChessPieceData> getPieces() { return pieces; }
    public void clearPieces() { pieces.clear(); }
    public void addPiece(ChessPieceData piece) { pieces.add(piece); }

    public List<BlockPos> getDangerCells() { return dangerCells; }
    public void clearDangerCells() { dangerCells.clear(); }
    public void addDangerCell(BlockPos cell) { dangerCells.add(cell); }

    public Set<Integer> getPieceEntityIds() { return pieceEntityIds; }
    public void addPieceEntityId(int id) { pieceEntityIds.add(id); }
    public void clearPieceEntityIds() { pieceEntityIds.clear(); }
}
