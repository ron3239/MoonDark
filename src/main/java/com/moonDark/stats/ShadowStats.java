package com.moonDark.stats;

import com.moonDark.MoonDark;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.common.Mod;



@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID)
public class ShadowStats {

    // Ключ для хранения в NBT игрока
    private static final String SHADOW_KILLS_KEY = "moondark_shadow_kills";
    private static final String TOTAL_KILLS_KEY = "moondark_total_kills";

    /**
     * Получить количество теневых убийств (убийств мечом)
     */
    public static int getShadowKills(Player player) {
        return player.getPersistentData().getInt(SHADOW_KILLS_KEY);
    }

    /**
     * Добавить теневое убийство
     */
    public static void addShadowKill(Player player) {
        int current = getShadowKills(player);
        player.getPersistentData().putInt(SHADOW_KILLS_KEY, current + 1);
        addTotalKill(player);
    }

    /**
     * Получить общее количество убийств (любым оружием)
     */
    public static int getTotalKills(Player player) {
        return player.getPersistentData().getInt(TOTAL_KILLS_KEY);
    }

    /**
     * Добавить общее убийство
     */
    private static void addTotalKill(Player player) {
        int current = getTotalKills(player);
        player.getPersistentData().putInt(TOTAL_KILLS_KEY, current + 1);
    }

    /**
     * Сбросить статистику игрока
     */
    public static void resetStats(Player player) {
        player.getPersistentData().putInt(SHADOW_KILLS_KEY, 0);
        player.getPersistentData().putInt(TOTAL_KILLS_KEY, 0);
    }

    /**
     * Получить ранг/титул по количеству убийств
     */
    public static String getRank(int kills) {
        if (kills >= 1000) return "§4§l[Владыка]";
        if (kills >= 500) return "§5§l[Легенда]";
        if (kills >= 250) return "§6§l[Мастер]";
        if (kills >= 100) return "§b§l[Воин]";
        if (kills >= 50) return "§a§l[Ученик]";
        if (kills >= 10) return "§7§l[Новичок]";
        return "§8§l[Начинающий]";
    }

    /**
     * Получить следующий порог для ранга
     */
    public static int getNextRankThreshold(int kills) {
        if (kills < 10) return 10;
        if (kills < 50) return 50;
        if (kills < 100) return 100;
        if (kills < 250) return 250;
        if (kills < 500) return 500;
        if (kills < 1000) return 1000;
        return kills;
    }

}