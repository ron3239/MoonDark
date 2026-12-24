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

    public static void openStorageGate(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new com.moonDark.client.gui.StorageGateScreen(pos));
    }

    /** Окно блока-инструмента строителя. */
    public static void openToolScreen(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var be = mc.level.getBlockEntity(pos);
        if (be instanceof com.moonDark.structure.StructureConstructorBlockEntity c) mc.setScreen(new com.moonDark.client.tool.ConstructorScreen(c));
        else if (be instanceof com.moonDark.structure.SpawnPointBlockEntity s) mc.setScreen(new com.moonDark.client.tool.SpawnPointScreen(s));
    }

    public static void acceptNames(String kind, java.util.List<String> names) {
        com.moonDark.client.tool.NameBox.accept(kind, names);
    }

    /** Пришли цены Трансмутатора — обновить рецепты JEI. */
    public static void onTransmutationRates() {
        com.moonDark.compat.jei.JeiBridge.refreshRates();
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

    /** HUD данжа, читает {@link DungeonHudOverlay}. */
    private static com.moonDark.network.DungeonHudPacket dungeonHud = com.moonDark.network.DungeonHudPacket.NONE;

    public static void setDungeonHud(com.moonDark.network.DungeonHudPacket hud) {
        dungeonHud = hud;
    }

    public static com.moonDark.network.DungeonHudPacket dungeonHud() {
        return dungeonHud;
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

    /** Показывать или прятать ауру на моделях игроков (только вид); выбор пишется в клиентский конфиг. */
    public static void toggleAuraLook() {
        var option = com.moonDark.config.MoonDarkClientConfig.SHOW_AURA_LAYER;
        boolean on = !com.moonDark.config.MoonDarkClientConfig.get(option);
        option.set(on);
        com.moonDark.config.MoonDarkClientConfig.SPEC.save();
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                on ? net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME : net.minecraft.sounds.SoundEvents.CANDLE_EXTINGUISH, on ? 1.0F : 0.8F));
        if (mc.player != null) mc.player.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("message.moon_dark.aura_look." + (on ? "on" : "off")), true);
    }

    @Nullable
    public static Player getLocalPlayer() {
        return Minecraft.getInstance().player;
    }

    /** Пришло состояние владений: режим камеры включается или выключается. */
    public static void onDomainState() {
        com.moonDark.client.domain.DomainRts.onState();
    }
}
