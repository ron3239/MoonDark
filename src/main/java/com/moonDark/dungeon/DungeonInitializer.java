package com.moonDark.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DungeonInitializer {

    private static final Map<UUID, DungeonData> dungeonData = new HashMap<>();

    public static void initDungeon(Player player) {
        UUID uuid = player.getUUID();

        DungeonData data = new DungeonData();
        data.fuelCount = 3;
        data.currentRoom = 0;
        data.spawnPos = player.blockPosition();

        dungeonData.put(uuid, data);

        createRoom(player, 0);
    }

    private static void createRoom(Player player, int roomIndex) {
        switch (roomIndex) {
            case 0:
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal("§8✦ Испытание 1: Тьма")
                );
                break;
            case 1:
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal("§8✦ Испытание 2: Тени")
                );
                break;
            case 2:
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal("§8✦ Испытание 3: Пустота")
                );
                break;
            default:
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal("§5✦ Ты достиг Алтаря!")
                );
                giveReward(player);
                break;
        }
    }

    private static void giveReward(Player player) {
        player.sendSystemMessage(
                net.minecraft.network.chat.Component.literal("§5§l✦ ПОЗДРАВЛЯЮ! Ты прошёл все испытания! ✦")
        );
        player.sendSystemMessage(
                net.minecraft.network.chat.Component.literal("§d§lТы получил Меч «Черная Луна»!")
        );
    }

    public static DungeonData getData(Player player) {
        return dungeonData.get(player.getUUID());
    }

    public static void removeData(Player player) {
        dungeonData.remove(player.getUUID());
    }

    public static class DungeonData {
        public int fuelCount;
        public int currentRoom;
        public BlockPos spawnPos;
    }
}