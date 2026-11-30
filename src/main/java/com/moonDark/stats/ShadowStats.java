package com.moonDark.stats;

import com.moonDark.attachment.ModAttachments;
import net.minecraft.world.entity.player.Player;

public class ShadowStats {

    public static int getShadowKills(Player player) {
        return player.getData(ModAttachments.KILL_DATA).getShadowKills();
    }

    public static void addShadowKill(Player player) {
        player.getData(ModAttachments.KILL_DATA).addShadowKill();
    }

    public static int getTotalKills(Player player) {
        return player.getData(ModAttachments.KILL_DATA).getTotalKills();
    }

    public static void resetStats(Player player) {
        player.getData(ModAttachments.KILL_DATA).reset();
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
