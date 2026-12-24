package com.moonDark.playerclass;

import com.moonDark.MoonDark;
import com.moonDark.attachment.DreamData;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.network.SyncPlayerClassPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchLeveling;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowStats;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Работа с классом игрока: чтение, выдача, сброс, проверки доступа.
 * <p>
 * Правила (геймкарта, раздел 1): у игрока ровно один класс; смена класса —
 * только командой администратора, прогресс прежнего класса при этом сбрасывается.
 * Уникальность класса в мире включается конфигом {@code classes.uniquePerWorld}.
 */
public final class PlayerClasses {

    /** Ключ в PersistentData клиентской копии игрока. */
    public static final String CLIENT_TAG = "MoonDarkClass";

    public enum AssignResult {
        OK,
        ALREADY_HAS,
        /** Класс занят другим игроком, а уникальность включена. */
        TAKEN
    }

    private PlayerClasses() {
    }

    // ==================== ЧТЕНИЕ ====================

    public static PlayerClassData data(Player player) {
        return player.getData(ModAttachments.PLAYER_CLASS);
    }

    public static PlayerClass get(Player player) {
        return data(player).getPlayerClass();
    }

    public static boolean hasClass(Player player) {
        return !get(player).isNone();
    }

    public static boolean isMonarch(Player player) {
        return get(player) == PlayerClass.MONARCH;
    }

    /**
     * Проверка для механик Монарха. Если игрок не Монарх, пишет ему
     * сообщение над хотбаром и возвращает false.
     */
    public static boolean requireMonarch(Player player) {
        if (isMonarch(player)) return true;
        player.displayClientMessage(Component.translatable("message.moon_dark.class.monarch_only"), true);
        return false;
    }

    /** Класс игрока на клиенте (по синхронизированной копии). */
    public static PlayerClass getClient(Player player) {
        return PlayerClass.byId(player.getPersistentData().getString(CLIENT_TAG));
    }

    public static Optional<UUID> holderOf(MinecraftServer server, PlayerClass playerClass) {
        return ClassWorldData.get(server).getHolder(playerClass);
    }

    /** Сколько игроков может занимать класс при текущем режиме распределения. */
    public static int limit(PlayerClass playerClass) {
        return switch (MoonDarkConfig.CLASS_DISTRIBUTION.get()) {
            case UNIQUE -> 1;
            case LIMITED -> MoonDarkConfig.CLASS_LIMITS.get(playerClass).get();
            case UNLIMITED -> Integer.MAX_VALUE;
        };
    }

    /** Может ли игрок взять класс: есть свободное место или он его уже занимает. */
    public static boolean canTake(MinecraftServer server, PlayerClass playerClass, UUID player) {
        if (playerClass.isNone()) return true;
        Set<UUID> holders = ClassWorldData.get(server).getHolders(playerClass);
        if (holders.contains(player)) return true;
        return holders.size() < limit(playerClass);
    }

    // ==================== ИЗМЕНЕНИЕ ====================

    /**
     * Выдать игроку класс. Прежний класс снимается вместе с прогрессом.
     */
    public static AssignResult assign(ServerPlayer player, PlayerClass newClass) {
        return assign(player, player.server, newClass);
    }

    /**
     * Выдать класс любому игроку на сервере (в том числе mock-игроку GameTest).
     * Клиенту изменения отправляются, только если это настоящий {@link ServerPlayer}.
     */
    public static AssignResult assign(Player player, MinecraftServer server, PlayerClass newClass) {
        PlayerClass current = get(player);
        if (current == newClass) return AssignResult.ALREADY_HAS;

        ClassWorldData world = ClassWorldData.get(server);
        if (!newClass.isNone() && !canTake(server, newClass, player.getUUID())) {
            return AssignResult.TAKEN;
        }

        if (!current.isNone()) {
            resetProgress(player, current);
        }
        world.releaseAll(player.getUUID());
        if (!newClass.isNone()) {
            world.addHolder(newClass, player.getUUID());
        }

        data(player).setPlayerClass(newClass);
        if (player instanceof ServerPlayer serverPlayer) {
            sync(serverPlayer);
        }
        MoonDark.LOGGER.info("Игрок {} получил класс {} (был {})",
                player.getGameProfile().getName(), newClass.id(), current.id());
        return AssignResult.OK;
    }

    /** Снять класс и сбросить его прогресс. */
    public static void reset(ServerPlayer player) {
        assign(player, PlayerClass.NONE);
    }

    public static void reset(Player player, MinecraftServer server) {
        assign(player, server, PlayerClass.NONE);
    }

    /**
     * Сброс прогресса класса: уровень и опыт, а для Монарха ещё армия,
     * счётчик убийств и данные сна (чтобы данж 20-го дня можно было пройти заново).
     */
    private static void resetProgress(Player player, PlayerClass oldClass) {
        MonarchManager.get(player).reset();

        if (oldClass == PlayerClass.MONARCH) {
            ShadowArmy army = ArmyManager.getArmy(player);
            army.killAll();
            army.clearCollection();
            ShadowStats.resetStats(player);
            DreamData dream = player.getData(ModAttachments.DREAM_DATA);
            dream.reset();
            dream.setDreamCompleted(false);
        }
    }

    /**
     * Старые сохранения (до появления классов): игрок уже прокачивал Монарха,
     * поэтому при первом входе он получает класс Монарха, если тот свободен.
     */
    public static void migrateLegacy(ServerPlayer player) {
        migrateLegacy(player, player.server);
    }

    public static void migrateLegacy(Player player, MinecraftServer server) {
        PlayerClassData data = data(player);
        if (data.isLegacyChecked()) return;
        data.setLegacyChecked(true);
        if (!data.getPlayerClass().isNone()) return;

        MonarchStats stats = MonarchManager.get(player);
        ShadowArmy army = ArmyManager.getArmy(player);
        boolean wasMonarch = stats.getTotalXp() > 0 || stats.getLevel() > MonarchLeveling.MIN_LEVEL
                || army.getCollectionSize() > 0
                || player.getData(ModAttachments.DREAM_DATA).isDreamCompleted();
        if (!wasMonarch) return;

        if (assign(player, server, PlayerClass.MONARCH) == AssignResult.OK) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.class.legacy_monarch"));
        } else {
            MoonDark.LOGGER.warn("Миграция: класс Монарха уже занят, {} остаётся без класса",
                    player.getGameProfile().getName());
        }
    }

    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SyncPlayerClassPacket(get(player).id()));
    }
}
