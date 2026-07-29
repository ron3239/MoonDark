package com.moonDark.block.MineController.entity;

import com.moonDark.block.MineController.manager.RaidManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * Чистое состояние блока без логики
 */
public class MineControllerState {

    // ===== СОСТОЯНИЕ БЛОКА =====
    private boolean isActive = false;
    private boolean hasPlayedRising = false;

    // ===== РЕЙД =====
    private boolean isRaidActive = false;
    private int currentWave = 0;
    private int mobsAlive = 0;
    private int waveCooldown = 0;
    private int raidId = 0;
    private boolean isWaveSpawning = false;

    // ===== ФАРМ =====
    private boolean isFarming = false;
    private int farmProgress = 0;
    private int farmTime = 0;
    private int workersCount = 0;

    // ===== ГЕТТЕРЫ =====
    public boolean isActive() { return isActive; }
    public boolean hasPlayedRising() { return hasPlayedRising; }
    public boolean isRaidActive() { return isRaidActive; }
    public int getCurrentWave() { return currentWave; }
    public int getMobsAlive() { return mobsAlive; }
    public int getWaveCooldown() { return waveCooldown; }
    public int getRaidId() { return raidId; }
    public boolean isWaveSpawning() { return isWaveSpawning; }
    public boolean isFarming() { return isFarming; }
    public int getFarmProgress() { return farmProgress; }
    public int getFarmTime() { return farmTime; }
    public int getWorkersCount() { return workersCount; }

    // ===== СЕТТЕРЫ =====
    public void setActive(boolean active) { isActive = active; }
    public void setHasPlayedRising(boolean hasPlayedRising) { this.hasPlayedRising = hasPlayedRising; }
    public void setRaidActive(boolean raidActive) { isRaidActive = raidActive; }
    public void setCurrentWave(int currentWave) { this.currentWave = currentWave; }
    public void setMobsAlive(int mobsAlive) { this.mobsAlive = mobsAlive; }
    public void setWaveCooldown(int waveCooldown) { this.waveCooldown = waveCooldown; }
    public void setRaidId(int raidId) { this.raidId = raidId; }
    public void setWaveSpawning(boolean waveSpawning) { isWaveSpawning = waveSpawning; }
    public void setFarming(boolean farming) { isFarming = farming; }
    public void setFarmProgress(int farmProgress) { this.farmProgress = farmProgress; }
    public void setFarmTime(int farmTime) { this.farmTime = farmTime; }
    public void setWorkersCount(int workersCount) { this.workersCount = workersCount; }

    // ===== NBT =====
    public CompoundTag save(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("IsActive", isActive);
        tag.putBoolean("HasPlayedRising", hasPlayedRising);
        tag.putBoolean("IsRaidActive", isRaidActive);
        tag.putInt("CurrentWave", currentWave);
        tag.putInt("MobsAlive", mobsAlive);
        tag.putInt("WaveCooldown", waveCooldown);
        tag.putInt("RaidId", raidId);
        tag.putBoolean("IsWaveSpawning", isWaveSpawning);
        tag.putBoolean("IsFarming", isFarming);
        tag.putInt("FarmProgress", farmProgress);
        tag.putInt("FarmTime", farmTime);
        tag.putInt("WorkersCount", workersCount);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider provider) {
        this.isActive = tag.getBoolean("IsActive");
        this.hasPlayedRising = tag.getBoolean("HasPlayedRising");
        this.isRaidActive = tag.getBoolean("IsRaidActive");
        this.currentWave = tag.getInt("CurrentWave");
        this.mobsAlive = tag.getInt("MobsAlive");
        this.waveCooldown = tag.getInt("WaveCooldown");
        this.raidId = tag.getInt("RaidId");
        this.isWaveSpawning = tag.getBoolean("IsWaveSpawning");
        this.isFarming = tag.getBoolean("IsFarming");
        this.farmProgress = tag.getInt("FarmProgress");
        this.farmTime = tag.getInt("FarmTime");
        this.workersCount = tag.getInt("WorkersCount");
    }

    // ===== ВСПОМОГАТЕЛЬНЫЕ =====
    public boolean isWavesComplete() {
        return currentWave >= RaidManager.TOTAL_WAVES && !isRaidActive;
    }
}