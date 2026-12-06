package com.moonDark.client;

import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import net.minecraft.client.Minecraft;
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

    // ===== HUD Монарха: КД считаются локально от момента получения =====
    private static long hudReceivedAt;
    private static int hudAuraCooldown;
    private static int hudAmuletCooldown;
    private static int hudFieldWarriors;

    public static void setMonarchHud(int auraCooldown, int amuletCooldown, int fieldWarriors) {
        hudReceivedAt = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0;
        hudAuraCooldown = auraCooldown;
        hudAmuletCooldown = amuletCooldown;
        hudFieldWarriors = fieldWarriors;
    }

    private static int elapsed() {
        return Minecraft.getInstance().level == null ? 0
                : (int) (Minecraft.getInstance().level.getGameTime() - hudReceivedAt);
    }

    public static int hudAuraCooldown() { return Math.max(0, hudAuraCooldown - elapsed()); }
    public static int hudAmuletCooldown() { return Math.max(0, hudAmuletCooldown - elapsed()); }
    public static int hudFieldWarriors() { return hudFieldWarriors; }

    @Nullable
    public static Player getLocalPlayer() {
        return Minecraft.getInstance().player;
    }

    /** Пришло состояние владений: режим камеры включается или выключается. */
    public static void onDomainState() {
        com.moonDark.client.domain.DomainRts.onState();
    }
}
