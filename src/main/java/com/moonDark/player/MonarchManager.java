package com.moonDark.player;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Управление прогрессом Монарха
 * Хранит данные в PersistentData игрока (синхронизируется с клиентом)
 */
public class MonarchManager {

    private static final Map<Player, MonarchStats> stats = new WeakHashMap<>();
    private static final String STORAGE_TAG = "MonarchStats";

    /**
     * Получить статистику Монарха для игрока
     */
    public static MonarchStats get(Player player) {
        return stats.computeIfAbsent(player, p -> {
            MonarchStats s = new MonarchStats();
            CompoundTag tag = p.getPersistentData().getCompound(STORAGE_TAG);
            s.load(tag);
            return s;
        });
    }

    /**
     * Сохранить статистику Монарха для игрока
     */
    public static void save(Player player) {
        MonarchStats s = stats.get(player);
        if (s != null) {
            CompoundTag tag = new CompoundTag();
            s.save(tag);
            player.getPersistentData().put(STORAGE_TAG, tag);
        }
    }

    /**
     * Добавить опыт игроку
     */
    public static boolean addXp(Player player, int amount) {
        MonarchStats s = get(player);
        boolean leveledUp = s.addXp(amount);
        save(player);
        return leveledUp;
    }

    /**
     * Установить уровень (для команд)
     */
    public static void setLevel(Player player, int level) {
        MonarchStats s = get(player);
        s.setLevel(level);
        save(player);
    }

    /**
     * Сбросить прогресс
     */
    public static void reset(Player player) {
        MonarchStats s = get(player);
        s.reset();
        save(player);
    }

    /**
     * Очистить кэш (при выходе игрока)
     */
    public static void remove(Player player) {
        save(player);
        stats.remove(player);
    }
}