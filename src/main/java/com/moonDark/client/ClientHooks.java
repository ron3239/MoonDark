package com.moonDark.client;

import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.client.gui.MineScreen;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/**
 * Единая точка вызова клиентского кода из общих классов (предметы, блоки, пакеты).
 * <p>
 * Общие классы обращаются к клиенту только через этот класс и только
 * внутри проверки {@code level.isClientSide()} или в обработчиках S2C-пакетов,
 * поэтому на выделенном сервере классы клиента не загружаются.
 */
public final class ClientHooks {

    private ClientHooks() {
    }

    public static void openCollectionScreen() {
        Minecraft.getInstance().setScreen(new CollectionScreen());
    }

    public static void openMineScreen(BlockPos pos) {
        Minecraft.getInstance().setScreen(new MineScreen(pos));
    }

    /** Помечает открытый экран шахты для перерисовки после синхронизации армии. */
    public static void refreshMineScreen() {
        if (Minecraft.getInstance().screen instanceof MineScreen screen) {
            screen.needsRefresh = true;
        }
    }

    public static void onSwordUseStart() {
        ClientCastlingHandler.isCanceled = false;
        ClientCastlingHandler.clearTarget();
    }

    public static void onSwordReleased(Player player) {
        ClientCastlingHandler.onRelease(player);
    }

    /** Уровень Монарха локального игрока по синхронизированным данным или 0. */
    public static int localMonarchLevel() {
        Player player = getLocalPlayer();
        if (player == null) return 0;
        MonarchStats stats = MonarchManager.getClientStats(player);
        return stats.getLevel();
    }

    /** Близость тени в испытании «Тень», 0…1; читает {@link TrialPressureOverlay}. */
    private static float trialPressure;

    public static void setTrialPressure(float pressure) {
        trialPressure = Math.max(0, Math.min(1, pressure));
    }

    public static float trialPressure() {
        return trialPressure;
    }

    @Nullable
    public static Player getLocalPlayer() {
        return Minecraft.getInstance().player;
    }
}
