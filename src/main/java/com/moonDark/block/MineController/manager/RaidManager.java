package com.moonDark.block.MineController.manager;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.block.MineController.entity.MineControllerState;
import com.moonDark.block.MineController.factory.RaidMobFactory;
import com.moonDark.network.SyncArmyStatusPacket;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Управляет рейдом: волны, спавн мобов, подсчет живых
 */
public class RaidManager {

    // ===== НАСТРОЙКИ =====
    public static final int TOTAL_WAVES = 10;
    private static final int COOLDOWN_TICKS = 30;

    private final MineControllerBlockEntity blockEntity;
    private final RaidMobFactory mobFactory;
    private final BossBarManager bossBarManager;  // ← ДОБАВИТЬ!

    // ===== СОСТОЯНИЕ =====
    private boolean isActive = false;
    private int currentWave = 0;
    private int mobsAlive = 0;
    private int waveCooldown = 0;
    private int raidId = 0;
    private boolean isWaveSpawning = false;

    public RaidManager(MineControllerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.mobFactory = new RaidMobFactory();
        this.bossBarManager = new BossBarManager(blockEntity);
    }

    // ==================== ТИК ====================

    public void tick(Level level) {
        // ===== ПЕРВАЯ СТРОЧКА В МЕТОДЕ =====
        //System.out.println("!!! RaidManager.tick() ВЫЗВАН !!!");

        if (!isActive) {
            //System.out.println("RaidManager.tick: isActive = false, пропускаем");
            return;
        }

        int previousMobsAlive = mobsAlive;
        mobsAlive = mobFactory.countAliveMobs(level, blockEntity.getBlockPos(), raidId);
//
//        System.out.println("===== RAID TICK =====");
//        System.out.println("currentWave: " + currentWave + "/" + TOTAL_WAVES);
//        System.out.println("mobsAlive: " + mobsAlive + " (было: " + previousMobsAlive + ")");
//        System.out.println("waveCooldown: " + waveCooldown);
//        System.out.println("isWaveSpawning: " + isWaveSpawning);
//        System.out.println("isActive: " + isActive);

        if (mobsAlive > 0) {
            MoonDark.LOGGER.debug("Есть живые мобы: " + mobsAlive);
        } else if (waveCooldown > 0) {
            MoonDark.LOGGER.debug("Кулдаун: " + waveCooldown + " -> " + (waveCooldown - 1));
            waveCooldown--;
        } else if (currentWave >= TOTAL_WAVES) {
            MoonDark.LOGGER.debug("ВСЕ ВОЛНЫ ЗАВЕРШЕНЫ! Завершаем рейд.");
            finishRaid(true, level);
        } else if (!isWaveSpawning) {
            MoonDark.LOGGER.debug("ВЫЗЫВАЕМ СЛЕДУЮЩУЮ ВОЛНУ! (currentWave: " + currentWave + ")");
            spawnWave(level);
        } else {
            MoonDark.LOGGER.debug("❌ НИ ОДНО УСЛОВИЕ НЕ СРАБОТАЛО!");
        }
        MoonDark.LOGGER.debug("=====================");
    }

    // ==================== ЗАПУСК ====================

    public void startRaid() {
        if (isActive || currentWave >= TOTAL_WAVES) {
            return;
        }

        MoonDark.LOGGER.debug("===== START RAID =====");
        this.raidId++;
        this.isActive = true;
        this.currentWave = 0;
        this.mobsAlive = 0;
        this.waveCooldown = 0;
        this.isWaveSpawning = false;


        blockEntity.setChanged();
        blockEntity.getBossBarManager().show();

        spawnWave(blockEntity.getLevel());
    }

    // ==================== ВОЛНЫ ====================

    private void spawnWave(Level level) {


        if (!isActive) {
            return;
        }

        if (currentWave >= TOTAL_WAVES) {
            finishRaid(true, level);
            return;
        }

        this.isWaveSpawning = true;
        currentWave++;

        MoonDark.LOGGER.debug("Новая волна: " + currentWave);

        int mobsToSpawn = mobFactory.getMobsForWave(currentWave);
        MoonDark.LOGGER.debug("Мобов для спавна: " + mobsToSpawn);

        int spawned = 0;
        for (int i = 0; i < mobsToSpawn; i++) {
            MoonDark.LOGGER.debug("Попытка " + (i+1) + "/" + mobsToSpawn);
            boolean result = mobFactory.spawnMob(level, blockEntity.getBlockPos(), currentWave, raidId);
            MoonDark.LOGGER.debug("Результат: " + result);
            if (result) {
                spawned++;
            }
        }

        mobsAlive = spawned;
        isWaveSpawning = false;
        blockEntity.setChanged();

        MoonDark.LOGGER.debug("Заспавнено мобов: " + spawned);
        MoonDark.LOGGER.debug("=====================");

        blockEntity.getBossBarManager().update(currentWave, mobsAlive);

        if (mobsAlive == 0) {
            waveCooldown = 10;
            MoonDark.LOGGER.debug("Мобов 0, ставим кулдаун 10 тиков");
        }
    }

    // ==================== ОБРАБОТКА УБИЙСТВА ====================

    public void onMobKilled(Monster mob) {
        MoonDark.LOGGER.debug("!!! onMobKilled() ВЫЗВАН !!!");

        CompoundTag data = mob.getPersistentData();
        int mobRaidId = data.contains("RaidId") ? data.getInt("RaidId") : -1;

        MoonDark.LOGGER.debug("mobRaidId: " + mobRaidId);
        MoonDark.LOGGER.debug("this.raidId: " + this.raidId);
        MoonDark.LOGGER.debug("currentWave: " + currentWave);

        if (mobRaidId != this.raidId) {
            MoonDark.LOGGER.debug("onMobKilled: RaidId НЕ СОВПАДАЕТ! Пропускаем.");
            return;
        }

        mobsAlive = Math.max(0, mobsAlive - 1);
        MoonDark.LOGGER.debug("mobsAlive стало: " + mobsAlive);

        blockEntity.getBossBarManager().update(currentWave, mobsAlive);
        blockEntity.setChanged();
    }

    // ==================== ЗАВЕРШЕНИЕ ====================

    private void finishRaid(boolean victory, Level level) {
        if (!isActive) return;


        blockEntity.getBossBarManager().hide();
        // ===== СНАЧАЛА СБРАСЫВАЕМ РЕЙД =====
        isActive = false;
        isWaveSpawning = false;
        waveCooldown = 0;
        blockEntity.setChanged();

        if (victory) {
            MoonDark.LOGGER.debug("ПОБЕДА! Активируем блок");

            // ===== СИНХРОНИЗИРУЕМ СТАТУС ВОИНОВ =====
            // Находим всех игроков рядом и синхронизируем их армию
            level.players().forEach(player -> {
                double dist = player.distanceToSqr(
                        blockEntity.getBlockPos().getX(),
                        blockEntity.getBlockPos().getY(),
                        blockEntity.getBlockPos().getZ()
                );
                if (dist <= 30 * 30) {
                    ShadowArmy army = ArmyManager.getArmy(player);
                    if (army != null) {
                        // Отправляем синхронизацию текущего статуса
                        SyncArmyStatusPacket syncPacket = SyncArmyStatusPacket.fromArmy(army);
                        if (player instanceof ServerPlayer serverPlayer) {
                            PacketDistributor.sendToPlayer(serverPlayer, syncPacket);

                        }
                        MoonDark.LOGGER.debug("📤 Отправлен SyncArmyStatusPacket игроку " + player.getName().getString());
                    }

                    player.sendSystemMessage(
                            Component.literal("§a§l✅ Рейд завершен! Шахта активирована!")
                    );
                }
            });

            blockEntity.syncToClient();
        } else {
            MoonDark.LOGGER.debug("ПОРАЖЕНИЕ!");
            blockEntity.getState().setActive(false);
            blockEntity.syncToClient();
        }
    }

    // ==================== СОСТОЯНИЕ ====================

    public void loadFromState(MineControllerState state) {
        this.isActive = state.isRaidActive();
        this.currentWave = state.getCurrentWave();
        this.mobsAlive = state.getMobsAlive();
        this.waveCooldown = state.getWaveCooldown();
        this.raidId = state.getRaidId();
        this.isWaveSpawning = state.isWaveSpawning();

        if (isActive && currentWave < TOTAL_WAVES) {
            blockEntity.getBossBarManager().show();
            blockEntity.getBossBarManager().update(currentWave, mobsAlive);
        }
    }

    public boolean isWavesComplete() {
        return currentWave >= TOTAL_WAVES && !isActive;
    }

    // ==================== ГЕТТЕРЫ ====================

    public boolean isActive() { return isActive; }
    public int getCurrentWave() { return currentWave; }
    public int getMobsAlive() { return mobsAlive; }
    public int getWaveCooldown() { return waveCooldown; }
    public int getRaidId() { return raidId; }
    public boolean isWaveSpawning() { return isWaveSpawning; }
    public int getTotalWaves() { return TOTAL_WAVES; }

    // ==================== СЕТТЕРЫ ДЛЯ СИНХРОНИЗАЦИИ ====================

    public void setActive(boolean active) { this.isActive = active; }
    public void setCurrentWave(int wave) { this.currentWave = wave; }
    public void setMobsAlive(int count) { this.mobsAlive = count; }
}