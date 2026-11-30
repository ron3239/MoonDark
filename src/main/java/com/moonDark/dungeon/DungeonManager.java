package com.moonDark.dungeon;

import com.moonDark.MoonDark;
import com.moonDark.block.DungeonTorchBlock;
import com.moonDark.block.ModBlocks;
import com.moonDark.dungeon.chess.ChessArenaController;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import com.moonDark.attachment.DreamData;
import com.moonDark.attachment.ModAttachments;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class DungeonManager {

    private static final DungeonManager INSTANCE = new DungeonManager();

    private final Map<UUID, DungeonData> dungeonData = new HashMap<>();

    private BlockPos[] torchPositions = new BlockPos[3];

    public static final int DREAM_DAY = DreamData.DREAM_DAY;

    public static DungeonManager getInstance() {
        return INSTANCE;
    }

    // ===== ВХОД В ДАНЖ =====
    public void enterDungeon(ServerPlayer player) {
        ServerLevel dungeonLevel = player.getServer().getLevel(ModDimensions.DUNGEON_LEVEL);

        if (dungeonLevel == null) {
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§cОшибка: измерение данжа не найдено!")
            );
            return;
        }

        UUID uuid = player.getUUID();

        // Проверяем, есть ли данные игрока
        DungeonData data = dungeonData.get(uuid);

        if (data == null) {
            // Первый вход — создаём новые данные
            BlockPos spawnPos = new BlockPos(0, 100, 0);
            data = new DungeonData(spawnPos);
            dungeonData.put(uuid, data);


            loadDungeonStructure(player.server.overworld(), spawnPos);

            // Создаём факелы
            createTorches(dungeonLevel, spawnPos);


            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§5§l✦ Ты вошёл в Чистилище Малхора! ✦")
            );
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§7Три факела горят. Не дай им погаснуть...")
            );
        } else {
            // Возвращение в данж — обновляем факелы
            updateTorches(dungeonLevel, data);
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§5§l✦ Ты вернулся в Чистилище! ✦")
            );
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§7Горит §f" + data.getFuelCount() + " §7факела.")
            );
        }

        // Телепортируем игрока
        player.teleportTo(dungeonLevel, 4, 101, 21, -90, 0);
    }

    // ===== СОЗДАНИЕ ФАКЕЛОВ =====
    private void createTorches(ServerLevel level, BlockPos center) {
        torchPositions[0] = center.offset(-2, 0, -2);
        torchPositions[1] = center.offset(2, 0, -2);
        torchPositions[2] = center.offset(0, 0, 2);

        for (BlockPos pos : torchPositions) {
            level.setBlock(pos, ModBlocks.FLAME.get().defaultBlockState().setValue(DungeonTorchBlock.LIT, true), 3);
        }
    }

    // ===== ОБНОВЛЕНИЕ ФАКЕЛОВ =====
    private void updateTorches(ServerLevel level, DungeonData data) {
        int fuel = data.getFuelCount();

        for (int i = 0; i < torchPositions.length; i++) {
            BlockPos pos = torchPositions[i];
            boolean shouldBeLit = i < fuel;

            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DungeonTorchBlock) {
                level.setBlock(pos, state.setValue(DungeonTorchBlock.LIT, shouldBeLit), 3);
            }
        }
    }

    // ===== ОБРАБОТКА СМЕРТИ ИГРОКА =====
    public void onPlayerDeath(ServerPlayer player) {
        UUID uuid = player.getUUID();
        DungeonData data = dungeonData.get(uuid);

        if (data == null || !data.isDungeonActive()) return;

        // Уменьшаем количество факелов
        data.decreaseFuel();

        ServerLevel dungeonLevel = player.getServer().getLevel(ModDimensions.DUNGEON_LEVEL);

        if (dungeonLevel != null) {
            updateTorches(dungeonLevel, data);
        }

        // Проверяем, не погасли ли все факелы
        if (data.isDead()) {
            // Все факелы погасли — выгоняем игрока
            data.setDungeonActive(false);
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§c§l✦ ВСЕ ФАКЕЛЫ ПОГАСЛИ! ✦")
            );
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§7Малхор отвернулся от тебя...")
            );

            // Телепортируем в обычный мир (без блокировки сервера)
            exitDungeon(player);
        } else {
            // Возрождаем игрока в данже
            player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§c✦ Ты умер! Осталось §f" + data.getFuelCount() + " §cфакела.")
            );
            respawnInDungeon(player);
        }
    }

    // ===== ВОЗРОЖДЕНИЕ В ДАНЖЕ =====
    public void respawnInDungeon(ServerPlayer player) {
        UUID uuid = player.getUUID();
        DungeonData data = dungeonData.get(uuid);

        if (data == null) return;

        ServerLevel dungeonLevel = player.getServer().getLevel(ModDimensions.DUNGEON_LEVEL);

        if (dungeonLevel == null) return;

        player.teleportTo(dungeonLevel, 4, 101, 21, -90, 0);




        // Восстанавливаем здоровье
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);


        //Todo если креатив то креатив сохраняем
        //setCamera
        player.setGameMode(GameType.ADVENTURE);
    }

    // ===== ВЫХОД ИЗ ДАНЖА =====
    public void exitDungeon(ServerPlayer player) {
        UUID uuid = player.getUUID();

        // Очищаем данные игрока
        dungeonData.remove(uuid);

        // Телепортируем в обычный мир
        ServerLevel overworld = player.getServer().overworld();
        BlockPos spawnPos = overworld.getSharedSpawnPos();
        player.teleportTo(overworld, spawnPos.getX() + 0.5, spawnPos.getY() + 1, spawnPos.getZ() + 0.5, 0, 0);

        //Todo если креатив то креатив сохраняем
        player.setGameMode(GameType.SURVIVAL);

        player.sendSystemMessage(
                net.minecraft.network.chat.Component.literal("§c§l✦ Ты изгнан из Чистилища! ✦")
        );
    }

    // ===== ПОЛУЧЕНИЕ ДАННЫХ =====
    public DungeonData getData(Player player) {
        return dungeonData.get(player.getUUID());
    }

    public boolean isInDungeon(Player player) {
        return dungeonData.containsKey(player.getUUID());
    }

    // ===== РЕГИСТРАЦИЯ ПОЗИЦИЙ ФАКЕЛОВ (ВЫЗЫВАЕТСЯ ПРИ СОЗДАНИИ ДАНЖА) =====
    public void setTorchPositions(BlockPos[] positions) {
        this.torchPositions = positions;
    }

    public BlockPos[] getTorchPositions() {
        return torchPositions;
    }

    // ===== DREAM DATA (ATTACHMENT) =====
    private DreamData dream(Player player) {
        return player.getData(ModAttachments.DREAM_DATA);
    }

    public int getDayCount(Player player) { return dream(player).getDayCount(); }
    public void setDayCount(Player player, int count) { dream(player).setDayCount(count); }

    public long getLastDayTime(Player player) { return dream(player).getLastDayTime(); }
    public void setLastDayTime(Player player, long time) { dream(player).setLastDayTime(time); }

    public boolean isDreamTriggered(Player player) { return dream(player).isDreamTriggered(); }
    public void setDreamTriggered(Player player, boolean triggered) { dream(player).setDreamTriggered(triggered); }

    public boolean isDreamCompleted(Player player) { return dream(player).isDreamCompleted(); }
    public void setDreamCompleted(Player player, boolean completed) { dream(player).setDreamCompleted(completed); }

    public boolean isDreamReady(Player player) { return dream(player).isDreamReady(); }

    public void resetDream(Player player) { dream(player).reset(); }

    // ===== СБРОС ПРОГРЕССА =====
    public void resetProgress(Player player) {
        dungeonData.remove(player.getUUID());
    }

    private void loadDungeonStructure(ServerLevel overworld, BlockPos portalPos) {
        try {
            ServerLevel dungeonLevel = overworld.getServer().getLevel(ModDimensions.DUNGEON_LEVEL);


            // Менеджер структур
            StructureTemplateManager manager = dungeonLevel.getStructureManager();
            ResourceLocation templateId = ResourceLocation.fromNamespaceAndPath("moon_dark", "test_table");
            Optional<StructureTemplate> template = manager.get(templateId);


            // Позиция в измерении данжа
            BlockPos spawnPos = new BlockPos(0, 99, 0);

            // Настройки размещения
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setRotation(Rotation.NONE)
                    .setMirror(Mirror.NONE)
                    .setIgnoreEntities(false);

            // ⬇️ РАЗМЕЩАЕМ В ИЗМЕРЕНИИ ДАНЖА
            template.get().placeInWorld(
                    dungeonLevel,              // ⬅️ НЕ overworld, а dungeonLevel!
                    spawnPos,
                    spawnPos,
                    settings,
                    dungeonLevel.random,
                    Block.UPDATE_ALL
            );


        } catch (Exception e) {
            System.err.println("❌ Ошибка загрузки структуры:");
            e.printStackTrace();
        }
    }
}


