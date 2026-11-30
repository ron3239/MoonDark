package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.dungeon.DungeonManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class DreamEvents {

    private static long lastGlobalDay = -1;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        Level level = event.getLevel();
        if (level.isClientSide) return;
        if (level.dimension() != Level.OVERWORLD) return;

        long currentDay = level.getDayTime() / 24000;

        if (lastGlobalDay == -1) {
            lastGlobalDay = currentDay;
            return;
        }

        if (currentDay <= lastGlobalDay) return;

        long oldGlobalDay = lastGlobalDay;
        lastGlobalDay = currentDay;

        ServerLevel overworld = (ServerLevel) level;
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            DungeonManager dm = DungeonManager.getInstance();
            if (dm.isDreamCompleted(player)) continue;
            if (dm.isDreamTriggered(player)) continue;

            long lastDay = dm.getLastDayTime(player);
            if (lastDay == -1) {
                dm.setLastDayTime(player, currentDay);
                continue;
            }

            dm.setLastDayTime(player, currentDay);
            int count = dm.getDayCount(player) + 1;
            dm.setDayCount(player, count);

            if (count >= DungeonManager.DREAM_DAY) {
                player.sendSystemMessage(Component.literal("§5§l✦ Ты чувствуешь чужое присутствие... ✦"));
                player.sendSystemMessage(Component.literal("§7Что-то ждёт тебя во сне..."));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerSleep(CanPlayerSleepEvent event) {
        ServerPlayer player = event.getEntity();
        DungeonManager dm = DungeonManager.getInstance();

        if (!dm.isDreamReady(player)) return;

        event.setProblem(Player.BedSleepingProblem.OTHER_PROBLEM);

        dm.setDreamTriggered(player, true);
        dm.enterDungeon(player);

        player.displayClientMessage(Component.literal("§5§l✦ ИСКАЖЕНИЕ СНА! ✦"), false);
        player.displayClientMessage(Component.literal("§7Малхор втягивает тебя в Чистилище..."), false);
    }
}
