package com.moonDark.stats;

import net.minecraft.world.entity.player.Player;

// @EventBusSubscriber удалён
public class ShadowStats {

    private static final String SHADOW_KILLS_KEY = "moondark_shadow_kills";
    private static final String TOTAL_KILLS_KEY = "moondark_total_kills";

    public static int getShadowKills(Player player) {
        return player.getPersistentData().getInt(SHADOW_KILLS_KEY);
    }

    public static void addShadowKill(Player player) {
        int current = getShadowKills(player);
        player.getPersistentData().putInt(SHADOW_KILLS_KEY, current + 1);
        addTotalKill(player);
    }

    public static int getTotalKills(Player player) {
        return player.getPersistentData().getInt(TOTAL_KILLS_KEY);
    }

    private static void addTotalKill(Player player) {
        int current = getTotalKills(player);
        player.getPersistentData().putInt(TOTAL_KILLS_KEY, current + 1);
    }

    public static void resetStats(Player player) {
        player.getPersistentData().putInt(SHADOW_KILLS_KEY, 0);
        player.getPersistentData().putInt(TOTAL_KILLS_KEY, 0);
    }

    public static String getRank(int kills) {
        if (kills >= 1000) return "§4§l[Владыка]";
        if (kills >= 500) return "§5§l[Легенда]";
        if (kills >= 250) return "§6§l[Мастер]";
        if (kills >= 100) return "§b§l[Воин]";
        if (kills >= 50) return "§a§l[Ученик]";
        if (kills >= 10) return "§7§l[Новичок]";
        return "§8§l[Начинающий]";
    }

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