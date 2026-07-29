package com.moonDark.block.MineController.entity;

import com.moonDark.block.MineController.manager.FarmingManager;
import com.moonDark.block.MineController.manager.RaidManager;

/**
 * DTO для передачи данных клиенту
 */
public class MineData {

    private int wave = 0;
    private boolean isCleared = false;
    private int workersCount = 0;
    private boolean isFarming = false;
    private int farmProgress = 0;
    private int farmTime = 0;
    private int miningRate = 1;
    private int minerPower = 10;
    private int maxWorkers = 5;
    private int farmDuration = FarmingManager.FARM_DURATION;

    // ===== ГЕТТЕРЫ И СЕТТЕРЫ =====

    public int getWave() { return wave; }
    public void setWave(int wave) { this.wave = wave; }

    public boolean isCleared() { return isCleared; }
    public void setCleared(boolean cleared) { isCleared = cleared; }

    public int getWorkersCount() { return workersCount; }
    public void setWorkersCount(int count) { this.workersCount = Math.max(0, Math.min(count, maxWorkers)); }

    public boolean isFarming() { return isFarming; }
    public void setFarming(boolean farming) { isFarming = farming; }

    public int getFarmProgress() { return farmProgress; }
    public void setFarmProgress(int progress) { this.farmProgress = progress; }

    public int getFarmTime() { return farmTime; }
    public void setFarmTime(int time) { this.farmTime = time; }

    public int getMiningRate() { return miningRate; }
    public void setMiningRate(int rate) { this.miningRate = rate; }

    public int getMinerPower() { return minerPower; }
    public void setMinerPower(int power) { this.minerPower = power; }

    public int getMaxWorkers() { return maxWorkers; }
    public int getFarmDuration() { return farmDuration; }

    // ===== СОЗДАНИЕ ИЗ STATE =====

    public static MineData fromState(MineControllerState state) {
        MineData data = new MineData();
        data.setWave(state.getCurrentWave());
        data.setCleared(state.isWavesComplete());
        data.setWorkersCount(state.getWorkersCount());
        data.setFarming(state.isFarming());
        data.setFarmProgress(state.getFarmProgress());
        data.setFarmTime(state.getFarmTime());
        return data;
    }
}