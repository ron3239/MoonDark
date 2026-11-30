package com.moonDark.block.MineController.manager;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.block.MineController.entity.MineControllerState;
import com.moonDark.item.Items;
import com.moonDark.network.SyncArmyStatusPacket;
import com.moonDark.network.SyncFarmingProgressPacket;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;

/**
 * Управляет фармингом: таймер, прогресс, награды
 */
public class FarmingManager {

    // ===== НАСТРОЙКИ =====
    public static final int FARM_DURATION = 12000; // 10 минут
    private static final int MAX_WORKERS = 5;
    private static final int BASE_MINING_RATE = 10;

    private final MineControllerBlockEntity blockEntity;

    // ===== СОСТОЯНИЕ =====
    private boolean isFarming = false;
    private int farmProgress = 0;
    private int farmTime = 0;
    private int workersCount = 0;
    private final Set<String> workerIds = new HashSet<>();

    public FarmingManager(MineControllerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    // ==================== ТИК ====================

    public void tick(Level level) {
        if (!isFarming) return;

        farmTime++;
        farmProgress = (int) ((float) farmTime / FARM_DURATION * 100);
        if (farmProgress > 100) farmProgress = 100;

        // ===== ОТПРАВЛЯЕМ ОБНОВЛЕНИЕ КАЖДУЮ СЕКУНДУ =====
        if (farmTime % 20 == 0) {
            sendProgressUpdate(level);
        }

        if (farmTime >= FARM_DURATION) {
            completeFarming(level);
        }
    }

    // ==================== ОТПРАВКА ОБНОВЛЕНИЙ ====================

    private void sendProgressUpdate(Level level) {
        if (level == null || level.isClientSide) return;

        MoonDark.LOGGER.debug("===== sendProgressUpdate =====");
        MoonDark.LOGGER.debug("isFarming: " + isFarming);
        MoonDark.LOGGER.debug("progress: " + farmProgress);
        MoonDark.LOGGER.debug("time: " + farmTime);

        SyncFarmingProgressPacket packet = new SyncFarmingProgressPacket(
                blockEntity.getBlockPos(),
                isFarming,
                farmProgress,
                farmTime,
                workersCount
        );

        int playersSent = 0;
        for (Player player : level.players()) {
            double dist = player.distanceToSqr(
                    blockEntity.getBlockPos().getX(),
                    blockEntity.getBlockPos().getY(),
                    blockEntity.getBlockPos().getZ()
            );
            if (dist <= 30 * 30 && player instanceof ServerPlayer serverPlayer) {
                PacketDistributor.sendToPlayer(serverPlayer, packet);
                playersSent++;
                MoonDark.LOGGER.debug("📤 Отправлено игроку: " + player.getName().getString());
            }
        }
        MoonDark.LOGGER.debug("Всего отправлено игрокам: " + playersSent);
    }

    // ==================== ЗАПУСК ====================

    public void startFarming() {
        if (isFarming) return;

        this.isFarming = true;
        this.farmTime = 0;
        this.farmProgress = 0;
        blockEntity.setChanged();
        blockEntity.syncToClient();

        // ===== ОТПРАВЛЯЕМ ПЕРВОЕ ОБНОВЛЕНИЕ СРАЗУ =====
        if (blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide) {
            sendProgressUpdate(blockEntity.getLevel());
        }
    }

    // ==================== ЗАВЕРШЕНИЕ ====================

    private void completeFarming(Level level) {
        if (!isFarming) return;

        MoonDark.LOGGER.debug("===== COMPLETE FARMING =====");

        int totalOre = calculateOre();
        distributeRewards(level, totalOre);

        // ===== 1. ОТПРАВЛЯЕМ ПАКЕТ С ПОСЛЕДНИМ ПРОГРЕССОМ =====
        // Отправляем с isFarming = true, чтобы клиент видел 100%
        sendProgressUpdate(level);
        MoonDark.LOGGER.debug("📤 Отправлен пакет с прогрессом 100%");

        // ===== 2. СБРАСЫВАЕМ СОСТОЯНИЕ =====
        this.isFarming = false;
        this.farmProgress = 0;
        this.farmTime = 0;
        this.workersCount = 0;

        blockEntity.setChanged();
        blockEntity.syncToClient();

        // ===== 3. ОТПРАВЛЯЕМ ПАКЕТ О ЗАВЕРШЕНИИ =====
        // Отправляем с isFarming = false, чтобы клиент скрыл прогресс-бар
        sendProgressUpdate(level);

        // ===== 4. СБРАСЫВАЕМ СТАТУС ВОИНОВ =====
        resetWorkers(level);

        MoonDark.LOGGER.debug("===== FARMING COMPLETE =====");
    }

    private void resetWorkers(Level level) {
        if (workerIds.isEmpty()) return;

        BlockPos pos = blockEntity.getBlockPos();

        for (Player player : level.players()) {
            double dist = player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ());

            if (dist <= 30 * 30) {
                ShadowArmy army = ArmyManager.getArmy(player);
                if (army == null) continue;

                boolean changed = false;
                for (String id : workerIds) {
                    ShadowRecord record = army.getFromCollection(id);
                    if (record != null && record.isWorking()) {
                        record.setWorking(false);
                        changed = true;
                    }
                }

                if (changed) {
                    SyncArmyStatusPacket syncPacket = SyncArmyStatusPacket.fromArmy(army);
                    if (player instanceof ServerPlayer serverPlayer) {
                        PacketDistributor.sendToPlayer(serverPlayer, syncPacket);
                    }
                    MoonDark.LOGGER.debug("📤 Отправлен SyncArmyStatusPacket (сброс working) игроку " + player.getName().getString());
                }
            }
        }

        workerIds.clear();
    }

    // ==================== РАСЧЕТЫ ====================

    private int calculateOre() {
        int baseAmount = BASE_MINING_RATE + workersCount * 3;
        int minOre = (int) (baseAmount * 0.7);
        int maxOre = (int) (baseAmount * 1.3);

        int total = 0;
        for (int i = 0; i < workersCount; i++) {
            total += minOre + (int) (Math.random() * (maxOre - minOre + 1));
        }
        return Math.max(total, 1);
    }

    private void distributeRewards(Level level, int totalOre) {
        int blackCount = level.random.nextInt(totalOre + 1);
        int whiteCount = totalOre - blackCount;

        ItemStack blackStack = new ItemStack(Items.BLACK_SHARD.get(), blackCount);
        ItemStack whiteStack = new ItemStack(Items.WHITE_SHARD.get(), whiteCount);

        BlockPos pos = blockEntity.getBlockPos();

        level.players().forEach(player -> {
            double dist = player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ());

            if (dist <= 30 * 30) {
                if (!player.getInventory().add(blackStack)) {
                    player.drop(blackStack, false);
                }
                if (!player.getInventory().add(whiteStack)) {
                    player.drop(whiteStack, false);
                }

                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                "§a⛏ Фарм завершен! Получено §f" + totalOre + " §aшардов!"
                        )
                );
            }
        });
    }

    // ==================== РАБОЧИЕ ====================

    public boolean addWorker(String warriorId) {
        if (workersCount >= MAX_WORKERS) return false;
        workersCount++;
        workerIds.add(warriorId);
        blockEntity.setChanged();
        blockEntity.syncToClient();
        return true;
    }

    public boolean removeWorker(String warriorId) {
        if (workersCount <= 0) return false;
        workersCount--;
        workerIds.remove(warriorId);
        blockEntity.setChanged();
        blockEntity.syncToClient();
        return true;
    }

    // ==================== СОСТОЯНИЕ ====================

    public void loadFromState(MineControllerState state) {
        this.isFarming = state.isFarming();
        this.farmProgress = state.getFarmProgress();
        this.farmTime = state.getFarmTime();
        this.workersCount = state.getWorkersCount();
    }

    // ==================== ГЕТТЕРЫ/СЕТТЕРЫ ====================

    public boolean isFarming() { return isFarming; }
    public int getProgress() { return farmProgress; }
    public int getTime() { return farmTime; }
    public int getWorkersCount() { return workersCount; }
    public int getMaxWorkers() { return MAX_WORKERS; }
    public int getFarmDuration() { return FARM_DURATION; }

    public void setFarming(boolean farming) { this.isFarming = farming; }
    public void setFarmProgress(int progress) { this.farmProgress = progress; }
    public void setFarmTime(int time) { this.farmTime = time; }
    public void setWorkersCount(int count) { this.workersCount = Math.max(0, Math.min(count, MAX_WORKERS)); }
}