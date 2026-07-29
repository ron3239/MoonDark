package com.moonDark.block.MineController.manager;

import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/**
 * Управляет босс-баром для рейда
 */
public class BossBarManager {

    private final MineControllerBlockEntity blockEntity;
    private ServerBossEvent bossBar;

    public BossBarManager(MineControllerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.bossBar = new ServerBossEvent(
                Component.literal("§c[0/0]"),
                BossEvent.BossBarColor.RED,
                BossEvent.BossBarOverlay.PROGRESS
        );
        this.bossBar.setVisible(false);
        this.bossBar.setDarkenScreen(true);
        this.bossBar.setCreateWorldFog(true);
    }

    public void show() {
        bossBar.setVisible(true);
        update(0, 0);
    }

    public void hide() {
        bossBar.setVisible(false);
        bossBar.removeAllPlayers();
    }

    public void update(int currentWave, int mobsAlive) {
        int totalWaves = RaidManager.TOTAL_WAVES;
        float progress = Math.min((float) currentWave / totalWaves, 1.0f);

        bossBar.setProgress(progress);
        bossBar.setName(Component.literal(
                "§c⚔️ Рейд §7[§6" + currentWave + "§7/§6" + totalWaves +
                        "§7] §fмобов: §c" + mobsAlive
        ));
    }

    public void addPlayer(ServerPlayer player) {
        if (bossBar != null) {
            bossBar.addPlayer(player);
        }
    }

    public void removePlayer(ServerPlayer player) {
        if (bossBar != null) {
            bossBar.removePlayer(player);
        }
    }
}