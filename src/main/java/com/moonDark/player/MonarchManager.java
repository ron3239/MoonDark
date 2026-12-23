package com.moonDark.player;

import com.moonDark.attachment.ModAttachments;
import com.moonDark.network.SyncMonarchStatsPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

public class MonarchManager {

    public static MonarchStats get(Player player) {
        return player.getData(ModAttachments.MONARCH_STATS);
    }

    private static CompoundTag clientTag;
    private static MonarchStats clientStats;

    /**
     * Синхронизированная копия на клиенте (только чтение). HUD спрашивает её каждый кадр, поэтому она
     * разбирается один раз на присланный пакет.
     */
    public static MonarchStats getClientStats(Player player) {
        CompoundTag tag = player.getPersistentData().getCompound("MonarchStats");
        if (tag.isEmpty()) return new MonarchStats();
        if (tag != clientTag) {
            MonarchStats stats = new MonarchStats();
            stats.load(tag);
            clientTag = tag;
            clientStats = stats;
        }
        return clientStats;
    }

    public static void syncToClient(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            MonarchStats stats = get(serverPlayer);
            CompoundTag tag = new CompoundTag();
            stats.save(tag);
            SyncMonarchStatsPacket packet = new SyncMonarchStatsPacket(tag);
            PacketDistributor.sendToPlayer(serverPlayer, packet);
        }
    }

    public static boolean addXp(Player player, int amount) {
        MonarchStats s = get(player);
        return s.addXp(amount);
    }

    public static void setLevel(Player player, int level) {
        MonarchStats s = get(player);
        s.setLevel(level);
    }

    public static void reset(Player player) {
        MonarchStats s = get(player);
        s.reset();
    }
}
