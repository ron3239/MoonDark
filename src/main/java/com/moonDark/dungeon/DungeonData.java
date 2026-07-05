package com.moonDark.dungeon;

import net.minecraft.core.BlockPos;

public class DungeonData {

    private int fuelCount = 3;          // Количество горящих факелов (3, 2, 1, 0)
    private int currentRoom = 0;        // Текущая комната (0, 1, 2, 3 - алтарь)
    private BlockPos spawnPos;          // Позиция спавна в данже
    private boolean isDungeonActive = true;

    public DungeonData(BlockPos spawnPos) {
        this.spawnPos = spawnPos;
    }

    public int getFuelCount() {
        return fuelCount;
    }

    public void setFuelCount(int fuelCount) {
        this.fuelCount = Math.max(0, Math.min(3, fuelCount));
    }

    public boolean hasFuel() {
        return fuelCount > 0;
    }

    public void decreaseFuel() {
        this.fuelCount = Math.max(0, this.fuelCount - 1);
    }

    public int getCurrentRoom() {
        return currentRoom;
    }

    public void setCurrentRoom(int currentRoom) {
        this.currentRoom = currentRoom;
    }

    public void nextRoom() {
        this.currentRoom++;
    }

    public BlockPos getSpawnPos() {
        return spawnPos;
    }

    public void setSpawnPos(BlockPos spawnPos) {
        this.spawnPos = spawnPos;
    }

    public boolean isDungeonActive() {
        return isDungeonActive;
    }

    public void setDungeonActive(boolean active) {
        this.isDungeonActive = active;
    }

    public boolean isDead() {
        return fuelCount <= 0;
    }
}