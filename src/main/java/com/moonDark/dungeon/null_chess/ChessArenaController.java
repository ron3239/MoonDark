//package com.moonDark.dungeon.chess;
//
//import com.moonDark.dungeon.DungeonData;
//import com.moonDark.dungeon.DungeonManager;
//import com.moonDark.entity.figure.ArenaKnightEntity;
//import com.moonDark.entity.figure.ArenaPawnEntity;
//import com.moonDark.entity.figure.ArenaRookEntity;
//import com.moonDark.world.ModDimensions;
//import net.minecraft.core.BlockPos;
//import net.minecraft.server.level.ServerLevel;
//import net.minecraft.server.level.ServerPlayer;
//import net.minecraft.world.entity.player.Player;
//import net.minecraft.world.level.Level;
//
//import java.util.*;
//
//public class ChessArenaController {
//
//    private static final ChessArenaController INSTANCE = new ChessArenaController();
//    private final Map<UUID, ChessArenaData> arenaData = new HashMap<>();
//
//    // ===== КОНСТАНТЫ =====
//    public static final int SELECTION_TIME = 100; // 5 секунд (20 тиков/сек)
//    public static final int ARENA_SIZE = 8;
//    public static final int CELL_SIZE = 5;
//
//    private ChessArenaController() {}
//
//    public static ChessArenaController getInstance() {
//        return INSTANCE;
//    }
//
//    // ===== НАЧАЛО ИСПЫТАНИЯ =====
//    public void startArena(ServerPlayer player, BlockPos cornerPos) {
//        UUID uuid = player.getUUID();
//
//        // Создаем данные с угловой точкой
//        ChessArenaData data = new ChessArenaData(cornerPos);
//        data.setArenaActive(true);
//        data.setSelectionPhase(true);
//        data.setCurrentWave(1);
//        data.setSelectionTicks(0);
//
//        // Начальная позиция игрока - центр поля (клетка 4,4 или 3,3)
//        BlockPos centerCell = data.getCellCenter(4, 4);
//        data.setPlayerCell(centerCell);
//
//        // Телепортируем игрока в центр
//        player.teleportTo(
//                player.server().getLevel(ModDimensions.DUNGEON_LEVEL),
//                centerCell.getX() + 0.5,
//                centerCell.getY() + 1,
//                centerCell.getZ() + 0.5,
//                0, 0
//        );
//
//        arenaData.put(uuid, data);
//
//        // Создаем фигуры для первой волны
//        spawnWave(player, data);
//
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§5§l✦ ИСПЫТАНИЕ НАЧАЛОСЬ! ✦")
//        );
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§7Волна §f" + data.getCurrentWave() + " §7из §f" + ChessArenaData.TOTAL_WAVES)
//        );
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§eУ тебя §f" + (SELECTION_TIME / 20) + " §eсекунд, чтобы найти безопасное место!")
//        );
//    }
//
//    // ===== СПАВН ФИГУР ДЛЯ ВОЛНЫ =====
//    private void spawnWave(ServerPlayer player, ChessArenaData data) {
//        data.clearPieces();
//        data.clearDangerCells();
//
//        int wave = data.getCurrentWave();
//        BlockPos center = data.getArenaCenter();
//        Level level = player.level();
//
//        // Количество фигур зависит от волны
//        int pieceCount = 1 + wave; // 2, 3, 4, 5, 6
//
//        // Создаем фигуры
//        List<BlockPos> usedCells = new ArrayList<>();
//        usedCells.add(data.getPlayerCell());
//
//        for (int i = 0; i < pieceCount; i++) {
//            // Выбираем случайную фигуру
//            ChessPiece type = getRandomPieceForWave(wave);
//            BlockPos cell = getFreeCell(center, usedCells);
//            usedCells.add(cell);
//
//            ChessPieceData pieceData = new ChessPieceData(type, cell);
//            data.addPiece(pieceData);
//
//            // Спавним визуальную сущность (силуэт)
//            spawnPieceEntity(player, type, cell);
//        }
//    }
//
//    private ChessPiece getRandomPieceForWave(int wave) {
//        Random random = new Random();
//        // Сложность растет с волнами
//        if (wave <= 2) {
//            // Только пешки
//            return ChessPiece.PAWN;
//        } else if (wave <= 3) {
//            // Пешки + кони
//            return random.nextBoolean() ? ChessPiece.PAWN : ChessPiece.KNIGHT;
//        } else {
//            // Все фигуры
//            ChessPiece[] pieces = ChessPiece.values();
//            return pieces[random.nextInt(pieces.length)];
//        }
//    }
//
//    private BlockPos getFreeCell(BlockPos center, List<BlockPos> used) {
//        List<BlockPos> allCells = ChessMoveHelper.getAllCells(center, ARENA_SIZE, CELL_SIZE);
//        allCells.removeAll(used);
//        return allCells.get(new Random().nextInt(allCells.size()));
//    }
//
//    private void spawnPieceEntity(ServerPlayer player, ChessPiece type, BlockPos cell) {
//        ServerLevel level = (ServerLevel) player.level();
//        BlockPos spawnPos = new BlockPos(cell.getX(), cell.getY() + 20, cell.getZ());
//
//        switch (type) {
//            case PAWN -> {
//                ArenaPawnEntity pawn = new ArenaPawnEntity(level, spawnPos, cell, 10.0);
//                level.addFreshEntity(pawn);
//            }
//            case QUEEN -> {
//                ArenaRookEntity queen = new ArenaRookEntity(level, spawnPos, cell, 15.0);
//                level.addFreshEntity(queen);
//            }
//            case KNIGHT -> {
//                ArenaKnightEntity knight = new ArenaKnightEntity(level, spawnPos, cell, 12.0);
//                level.addFreshEntity(knight);
//            }
//        }
//    }
//
//    // ===== ТИК КОНТРОЛЛЕРА =====
//    public void tick(ServerPlayer player) {
//        UUID uuid = player.getUUID();
//        ChessArenaData data = arenaData.get(uuid);
//
//        if (data == null || !data.isArenaActive()) return;
//
//        if (data.isSelectionPhase()) {
//            // ===== ФАЗА ВЫБОРА =====
//            data.tickSelection();
//
//            // Проверяем, обновил ли игрок свою позицию
//            updatePlayerCell(player, data);
//
//            if (data.getSelectionTicks() >= SELECTION_TIME) {
//                // Время выбора закончилось - переходим к атаке
//                data.setSelectionPhase(false);
//                data.resetSelectionTicks();
//
//                // Блокируем игрока на клетке
//                lockPlayer(player, data);
//
//                // Выполняем ходы фигур
//                executePiecesMove(player, data);
//            }
//        } else {
//            // ===== ФАЗА АТАКИ =====
//            data.tickSelection();
//
//            // Ждем завершения анимаций (2 секунды)
//            if (data.getSelectionTicks() >= 40) {
//                // Проверяем, жив ли игрок
//                if (!isPlayerSafe(player, data)) {
//                    // Игрок умер
//                    onPlayerDeath(player);
//                    return;
//                }
//
//                // Переход к следующей волне
//                nextWave(player, data);
//            }
//        }
//    }
//
//
//// Обновление позиции игрока:
//    private void updatePlayerCell(ServerPlayer player, ChessArenaData data) {
//        BlockPos playerPos = player.blockPosition();
//        BlockPos corner = data.getCornerPos();
//
//        BlockPos cell = ChessMoveHelper.getPlayerCell(playerPos, corner, ARENA_SIZE, CELL_SIZE);
//
//        if (cell != null && !cell.equals(data.getPlayerCell())) {
//            data.setPlayerCell(cell);
//            player.sendSystemMessage(
//                    net.minecraft.network.chat.Component.literal("§7Ты на клетке §f" + data.getCellName(cell))
//            );
//        }
//    }
//
//    private BlockPos getCellAt(BlockPos playerPos, BlockPos center) {
//        List<BlockPos> allCells = ChessMoveHelper.getAllCells(center, ARENA_SIZE, CELL_SIZE);
//        for (BlockPos cell : allCells) {
//            if (isInCell(playerPos, cell)) {
//                return cell;
//            }
//        }
//        return null;
//    }
//
//    private boolean isInCell(BlockPos playerPos, BlockPos cell) {
//        int half = CELL_SIZE / 2;
//        return playerPos.getX() >= cell.getX() - half &&
//                playerPos.getX() < cell.getX() + half &&
//                playerPos.getZ() >= cell.getZ() - half &&
//                playerPos.getZ() < cell.getZ() + half;
//    }
//
//    private String getCellDisplayName(BlockPos cell, BlockPos center) {
//        int[] index = ChessMoveHelper.getCellIndex(center, cell, ARENA_SIZE, CELL_SIZE);
//        return "(" + (char)('A' + index[0]) + (index[1] + 1) + ")";
//    }
//
//    // ===== БЛОКИРОВКА ИГРОКА =====
//    private void lockPlayer(ServerPlayer player, ChessArenaData data) {
//        // TODO: Создать барьеры вокруг клетки игрока
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§c§l✦ БАРЬЕРЫ АКТИВИРОВАНЫ! ✦")
//        );
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§7Фигуры начинают ход...")
//        );
//    }
//
//    // ===== ВЫПОЛНЕНИЕ ХОДОВ ФИГУР =====
//    private void executePiecesMove(ServerPlayer player, ChessArenaData data) {
//        data.clearDangerCells();
//        BlockPos center = data.getArenaCenter();
//
//        for (ChessPieceData piece : data.getPieces()) {
//            List<BlockPos> dangerZone = getDangerZone(piece, center);
//            data.getDangerCells().addAll(dangerZone);
//
//            // Визуализация опасных клеток
//            for (BlockPos dangerCell : dangerZone) {
//                // TODO: Визуальный эффект на клетке
//                player.sendSystemMessage(
//                        net.minecraft.network.chat.Component.literal("§c⚠ Опасная клетка: " + getCellDisplayName(dangerCell, center))
//                );
//            }
//        }
//    }
//
//    private List<BlockPos> getDangerZone(ChessPieceData piece, BlockPos center) {
//        return switch (piece.getType()) {
//            case PAWN -> {
//                // Пешка - только целевая клетка
//                BlockPos target = ChessMoveHelper.getPawnMove(
//                        center, ARENA_SIZE, CELL_SIZE, piece.getCurrentCell()
//                );
//                piece.setTargetCell(target);
//                yield List.of(target);
//            }
//            case QUEEN -> {
//                // Ферзь - вся линия
//                List<BlockPos> line = ChessMoveHelper.getQueenLine(
//                        center, piece.getCurrentCell(), ARENA_SIZE, CELL_SIZE
//                );
//                if (!line.isEmpty()) {
//                    piece.setTargetCell(line.get(line.size() - 1));
//                }
//                yield line;
//            }
//            case KNIGHT -> {
//                // Конь - путь буквой "Г"
//                List<BlockPos> path = ChessMoveHelper.getKnightPath(
//                        center, piece.getCurrentCell(), ARENA_SIZE, CELL_SIZE
//                );
//                if (!path.isEmpty()) {
//                    piece.setTargetCell(path.get(path.size() - 1));
//                }
//                yield path;
//            }
//        };
//    }
//
//    // ===== ПРОВЕРКА БЕЗОПАСНОСТИ ИГРОКА =====
//    private boolean isPlayerSafe(ServerPlayer player, ChessArenaData data) {
//        BlockPos playerCell = data.getPlayerCell();
//
//        for (BlockPos dangerCell : data.getDangerCells()) {
//            if (playerCell.equals(dangerCell)) {
//                player.sendSystemMessage(
//                        net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПОПАЛ ПОД УДАР! ✦")
//                );
//                return false;
//            }
//        }
//        return true;
//    }
//
//    // ===== СМЕРТЬ ИГРОКА =====
//    private void onPlayerDeath(ServerPlayer player) {
//        UUID uuid = player.getUUID();
//        ChessArenaData data = arenaData.get(uuid);
//
//        if (data == null) return;
//
//        data.setArenaActive(false);
//        arenaData.remove(uuid);
//
//        // Уменьшаем факел через DungeonManager
//        DungeonManager.getInstance().onPlayerDeath(player);
//
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПРОИГРАЛ ИСПЫТАНИЕ! ✦")
//        );
//    }
//
//    // ===== СЛЕДУЮЩАЯ ВОЛНА =====
//    private void nextWave(ServerPlayer player, ChessArenaData data) {
//        data.nextWave();
//        data.setSelectionPhase(true);
//        data.resetSelectionTicks();
//
//        // Снимаем барьеры
//        // TODO: Убрать барьеры
//
//        if (data.isDead()) {
//            // Все волны пройдены!
//            onArenaComplete(player);
//            return;
//        }
//
//        // Спавним новую волну
//        spawnWave(player, data);
//
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§a✦ Волна §f" + data.getCurrentWave() + " §aиз §f" + ChessArenaData.TOTAL_WAVES)
//        );
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§eУ тебя §f" + (SELECTION_TIME / 20) + " §eсекунд на выбор!")
//        );
//    }
//
//    // ===== ЗАВЕРШЕНИЕ ИСПЫТАНИЯ =====
//    private void onArenaComplete(ServerPlayer player) {
//        UUID uuid = player.getUUID();
//        ChessArenaData data = arenaData.get(uuid);
//
//        if (data == null) return;
//
//        data.setCompleted(true);
//        data.setArenaActive(false);
//        arenaData.remove(uuid);
//
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§5§l✦ ✦ ✦ ТЫ ПРОШЁЛ ВСЕ ВОЛНЫ! ✦ ✦ ✦")
//        );
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§d§lТы получаешь §f«Теневую Корону»§d§l!")
//        );
//
//        // TODO: Выдать награду
//        // TODO: Перевести в следующую комнату
//    }
//
//    // ===== ВЫХОД ИЗ ИСПЫТАНИЯ =====
//    public void exitArena(ServerPlayer player) {
//        UUID uuid = player.getUUID();
//        arenaData.remove(uuid);
//
//        player.sendSystemMessage(
//                net.minecraft.network.chat.Component.literal("§c✦ Ты покинул шахматную арену")
//        );
//    }
//
//    // ===== ПОЛУЧЕНИЕ ДАННЫХ =====
//    public ChessArenaData getData(Player player) {
//        return arenaData.get(player.getUUID());
//    }
//
//    public boolean isInArena(Player player) {
//        return arenaData.containsKey(player.getUUID());
//    }
//}