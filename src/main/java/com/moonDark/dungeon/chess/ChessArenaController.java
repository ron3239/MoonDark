package com.moonDark.dungeon.chess;

import com.moonDark.dungeon.DungeonManager;
import com.moonDark.entity.figure.ArenaKnightEntity;
import com.moonDark.entity.figure.ArenaPawnEntity;
import com.moonDark.entity.figure.ArenaRookEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.*;

public class ChessArenaController {

    private static final ChessArenaController INSTANCE = new ChessArenaController();
    private final Map<UUID, ChessArenaData> arenaData = new HashMap<>();
    private final Random random = new Random();

    public static final int SELECTION_TIME = 100; // 5 секунд
    public static final int TOTAL_WAVES = 5;
    public static final int ATTACK_DELAY = 80;    // ← 4 секунды (было 40)

    private ChessArenaController() {
    }

    public static ChessArenaController getInstance() {
        return INSTANCE;
    }


    //TODo идея вынести общий класс фигур. Пусть каждая фигура перемещается по списку который она получает


    /*
     *
     *
     * игрок умер после прохождения
     * нужно сделать в классе фигур их передвижение
     * Зону начала испытания
     * В начале должны быть конь и ферзь а ближе к концу пешки
     * Те фигуры которые стояли в прошлом раунде они не перемещаются
     * После смерти кнопка возродится не активана
     * */


    // ===== НАЧАЛО =====
    public void startArena(ServerPlayer player, BlockPos cornerPos) {
        UUID uuid = player.getUUID();
        ChessArenaData data = new ChessArenaData();
        data.setCornerPos(cornerPos);
        data.setArenaActive(true);
        data.setSelectionPhase(true);
        data.setCurrentWave(1);
        data.setSelectionTicks(0);
        data.setPlayerCell(getCenterCell(cornerPos, 4, 4));

        arenaData.put(uuid, data);
        spawnWave(player, data);

        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ ИСПЫТАНИЕ НАЧАЛОСЬ! ✦"));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§7Волна §f1 §7из §f" + TOTAL_WAVES));
    }

    // ===== ТИК =====
    public void tick(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ChessArenaData data = arenaData.get(uuid);
        if (data == null || !data.isArenaActive()) return;

        if (data.isSelectionPhase()) {
            data.tickSelection();

            int ticks = data.getSelectionTicks();
            int secondsLeft = Math.max(0, (SELECTION_TIME - ticks) / 20);

            int totalBars = 10;
            int filledBars = (int) ((float) ticks / SELECTION_TIME * totalBars);
            StringBuilder bar = new StringBuilder("§7[");
            for (int i = 0; i < totalBars; i++) {
                bar.append(i < filledBars ? "§a█" : "§7░");
            }
            bar.append("§7]");

            String color = secondsLeft > 3 ? "§a" : secondsLeft > 1 ? "§e" : "§c";

            player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal(
                            "⏱ " + color + secondsLeft + "с " + bar.toString()
                    ),
                    true
            );

            updatePlayerCell(player, data);

            if (data.getSelectionTicks() >= SELECTION_TIME) {
                data.setSelectionPhase(false);
                data.resetSelectionTicks();
                lockPlayer(player);
                executePiecesMove(data);
                movePieces(player, data);
            }
        } else {
            data.tickSelection();
            if (data.getSelectionTicks() >= ATTACK_DELAY) { // ← Используй ATTACK_DELAY
                if (!isPlayerSafe(player, data)) {
                    onPlayerDeath(player);
                    return;
                }
                nextWave(player, data);
            }
        }
    }

    // ===== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ =====
    private BlockPos getCenterCell(BlockPos corner, int cellX, int cellZ) {
        return new BlockPos(
                corner.getX() + cellX * 5 + 2,
                corner.getY(),
                corner.getZ() + cellZ * 5 + 2
        );
    }

    private BlockPos getCellAt(BlockPos corner, BlockPos pos) {
        int x = (pos.getX() - corner.getX()) / 5;
        int z = (pos.getZ() - corner.getZ()) / 5;
        if (x < 0 || x >= 8 || z < 0 || z >= 8) return null;
        return getCenterCell(corner, x, z);
    }

    private void updatePlayerCell(ServerPlayer player, ChessArenaData data) {
        BlockPos cell = getCellAt(data.getCornerPos(), player.blockPosition());
        if (cell != null && !cell.equals(data.getPlayerCell())) {
            data.setPlayerCell(cell);
        }
    }

    private void lockPlayer(ServerPlayer player) {
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l✦ БАРЬЕРЫ АКТИВИРОВАНЫ! ✦"));

        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null) return;

        BlockPos centerPos = data.getPlayerCell();
        if (centerPos == null) return;

        ServerLevel level = (ServerLevel) player.level();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> placedBarriers = new ArrayList<>();

        int minX = centerPos.getX() - 3;
        int maxX = centerPos.getX() + 3;
        int minZ = centerPos.getZ() - 3;
        int maxZ = centerPos.getZ() + 3;

        int startY = centerPos.getY() - 1; // ← Y-1 (пол)
        int height = 4; // ← высота 4 блока (от пола до Y+3)

        for (int y = startY; y < startY + height; y++) {
            for (int x = minX; x <= maxX; x++) {
                pos.set(x, y, minZ);
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 3);
                placedBarriers.add(pos.immutable());

                pos.set(x, y, maxZ);
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 3);
                placedBarriers.add(pos.immutable());
            }

            for (int z = minZ + 1; z < maxZ; z++) {
                pos.set(minX, y, z);
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 3);
                placedBarriers.add(pos.immutable());

                pos.set(maxX, y, z);
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 3);
                placedBarriers.add(pos.immutable());
            }
        }

        data.setPlaceBarriers(placedBarriers);
    }

    private void removeBarriers(ServerLevel level, ChessArenaData data) {
        if (data.getPlaceBarriers() != null) {
            for (BlockPos pos : data.getPlaceBarriers()) {
                // Заменяем барьеры обратно на воздух
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            data.getPlaceBarriers().clear();
        }
    }


    // ===== СПАВН ВОЛНЫ =====
    private void spawnWave(ServerPlayer player, ChessArenaData data) {
        data.clearPieces();
        data.clearDangerCells();

        int wave = data.getCurrentWave();
        int pieceCount = 1 + wave;
        List<BlockPos> usedCells = new ArrayList<>();
        usedCells.add(data.getPlayerCell());

        for (int i = 0; i < pieceCount; i++) {
            ChessPieceType type = getRandomPieceType(wave);
            BlockPos cell = getFreeCell(data, usedCells);
            usedCells.add(cell);
            data.addPiece(new ChessPieceData(type, cell));
            spawnPieceEntity(player, type, cell);
        }
    }

    private ChessPieceType getRandomPieceType(int wave) {
        if (wave <= 2) return ChessPieceType.PAWN;
        if (wave <= 3) return random.nextBoolean() ? ChessPieceType.PAWN : ChessPieceType.KNIGHT;
        ChessPieceType[] types = ChessPieceType.values();
        return types[random.nextInt(types.length)];
    }

    private BlockPos getFreeCell(ChessArenaData data, List<BlockPos> used) {
        List<BlockPos> all = getAllCells(data.getCornerPos());
        all.removeAll(used);
        return all.get(random.nextInt(all.size()));
    }

    private List<BlockPos> getAllCells(BlockPos corner) {
        List<BlockPos> cells = new ArrayList<>();
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                cells.add(getCenterCell(corner, x, z));
            }
        }
        return cells;
    }

    private void spawnPieceEntity(ServerPlayer player, ChessPieceType type, BlockPos cell) {
        ServerLevel level = (ServerLevel) player.level();

        switch (type) {
            case PAWN -> {
                // Пешка - спавн сверху (падает)
                BlockPos spawnPos = new BlockPos(cell.getX(), cell.getY() + 15, cell.getZ());
                ArenaPawnEntity pawn = new ArenaPawnEntity(level, spawnPos, cell, 10.0);
                level.addFreshEntity(pawn);
            }
            case ROOK -> {
                BlockPos spawnCell = new BlockPos(cell.getX(), cell.getY() - 1, cell.getZ());
                ArenaRookEntity rook = new ArenaRookEntity(level, spawnCell, spawnCell, 15.0);
                rook.setPos(spawnCell.getX() + 0.5, spawnCell.getY(), spawnCell.getZ() + 0.5);
                level.addFreshEntity(rook);
            }
            case KNIGHT -> {
                BlockPos spawnCell = new BlockPos(cell.getX(), cell.getY() - 1, cell.getZ());
                ArenaKnightEntity knight = new ArenaKnightEntity(level, spawnCell, spawnCell, 12.0);
                knight.setPos(spawnCell.getX() + 0.5, spawnCell.getY(), spawnCell.getZ() + 0.5);
                level.addFreshEntity(knight);
            }
        }
    }

    // ===== ХОДЫ ФИГУР =====
    private void executePiecesMove(ChessArenaData data) {
        data.clearDangerCells();
        BlockPos corner = data.getCornerPos();

        for (ChessPieceData piece : data.getPieces()) {
            List<BlockPos> danger = new ArrayList<>();

            switch (piece.getType()) {
                case PAWN -> {
                    BlockPos target = getRandomCell(corner, piece.getStartCell());
                    piece.setTargetCell(target);
                    danger.add(target);
                }
                case ROOK -> {
                    List<BlockPos> line = getRookLine(corner, piece.getStartCell());
                    danger.addAll(line);
                    if (!line.isEmpty()) {
                        piece.setTargetCell(line.get(line.size() - 1)); // ← ЦЕЛЬ ДЛЯ ДВИЖЕНИЯ
                    }
                }
                case KNIGHT -> {
                    // Конь: вычисляет путь буквой "Г"
                    List<BlockPos> path = getKnightPath(corner, piece.getStartCell());
                    danger.addAll(path);
                    if (!path.isEmpty()) {
                        // ⚠️ НЕЛЬЗЯ брать только path.get(0) - это только конечная клетка!
                        // Нужно сохранить ВЕСЬ ПУТЬ для движения
                        piece.setTargetPath(path);  // ← Новый метод - сохраняем весь путь
                    }
                }
            }

            piece.setDangerZone(danger);
            data.getDangerCells().addAll(danger);
        }
    }

    public void killPlayer(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        DungeonManager.getInstance().onPlayerDeath(player);
        if (data != null) {
            // 1. Очищаем мир (барьеры, фигуры)
            ServerLevel level = (ServerLevel) player.level();
            removeBarriers(level, data);
            removeAllPieces(level, data);

            // 2. Обязательно удаляем данные ДО убийства
            arenaData.remove(player.getUUID());
        }

        // 3. Отправляем сообщение
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПРОИГРАЛ ИСПЫТАНИЕ! ✦"));

        // 4. Используем damage, который не «ломает» GUI (вместо player.kill())
        // Это более мягкий способ вызвать стандартный экран смерти
        player.hurt(player.damageSources().magic(), 1000.0F);

        // 5. Убедись, что после смерти арена не пытается его снова "подхватить"

    }
    public void onPlayerCaughtByPiece(ServerPlayer player) {
        ServerLevel level = player.serverLevel();

        // Планируем выполнение задачи на следующий игровой цикл
        level.getServer().execute(() -> {
            // Проверяем, что игрок еще жив и находится на арене
            if (player.isAlive() && arenaData.containsKey(player.getUUID())) {
                killPlayer(player);
            }
        });
    }


    // ===== ДВИЖЕНИЕ ФИГУР =====
    private void movePieces(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = (ServerLevel) player.level();

        for (ChessPieceData piece : data.getPieces()) {
            // ===== КОНЬ =====
            if (piece.getType() == ChessPieceType.KNIGHT) {
                List<BlockPos> path = piece.getTargetPath();
                if (path == null || path.isEmpty()) continue;

                var entities = level.getEntitiesOfClass(
                        Entity.class,
                        new AABB(piece.getStartCell()).inflate(2.0)
                );

                for (Entity entity : entities) {
                    if (entity instanceof ArenaKnightEntity knight) {
                        BlockPos startFixed = new BlockPos(
                                piece.getStartCell().getX(),
                                piece.getStartCell().getY() - 1,
                                piece.getStartCell().getZ()
                        );

                        List<BlockPos> fixedPath = new ArrayList<>();
                        for (BlockPos p : path) {
                            fixedPath.add(new BlockPos(p.getX(), p.getY() - 1, p.getZ()));
                        }

                        knight.startMovePath(startFixed, fixedPath);
                        break;
                    }
                }
                continue;
            }

            // ===== ЛАДЬЯ =====
            if (piece.getType() == ChessPieceType.ROOK) {
                BlockPos target = piece.getTargetCell();
                if (target == null || target.equals(piece.getStartCell())) continue;

                var entities = level.getEntitiesOfClass(
                        Entity.class,
                        new AABB(piece.getStartCell()).inflate(2.0)
                );

                for (Entity entity : entities) {
                    if (entity instanceof ArenaRookEntity rook) {
                        rook.setPos(target.getX() + 0.5, target.getY() - 1, target.getZ() + 0.5);
                        break;
                    }
                }
            }
        }

        // ===== ПРОВЕРКА ПОСЛЕ ДВИЖЕНИЯ ВСЕХ ФИГУР =====
        // Если игрок на опасной клетке — убиваем
        if (!isPlayerSafe(player, data)) {
            onPlayerDeath(player);
        }
    }

    private BlockPos getRandomCell(BlockPos corner, BlockPos exclude) {
        List<BlockPos> all = getAllCells(corner);
        all.remove(exclude);
        return all.get(random.nextInt(all.size()));
    }

    private List<BlockPos> getRookLine(BlockPos corner, BlockPos start) {
        List<BlockPos> line = new ArrayList<>();
        int[] idx = getCellIndex(corner, start);
        int cellX = idx[0], cellZ = idx[1];
        int dir = random.nextInt(4);

        switch (dir) {
            case 0 -> {
                for (int x = cellX + 1; x < 8; x++) line.add(getCenterCell(corner, x, cellZ));
            }
            case 1 -> {
                for (int x = cellX - 1; x >= 0; x--) line.add(getCenterCell(corner, x, cellZ));
            }
            case 2 -> {
                for (int z = cellZ + 1; z < 8; z++) line.add(getCenterCell(corner, cellX, z));
            }
            case 3 -> {
                for (int z = cellZ - 1; z >= 0; z--) line.add(getCenterCell(corner, cellX, z));
            }
        }
        return line;
    }

    private List<BlockPos> getKnightPath(BlockPos corner, BlockPos start) {
        List<BlockPos> path = new ArrayList<>();
        int[] idx = getCellIndex(corner, start);
        int cellX = idx[0], cellZ = idx[1];

        // Все возможные ходы коня
        int[][] moves = {{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

        // Перемешиваем, чтобы каждый раз направление было случайным
        List<int[]> movesList = Arrays.asList(moves);
        Collections.shuffle(movesList);

        for (int[] move : movesList) {
            int newX = cellX + move[0];
            int newZ = cellZ + move[1];

            // Проверяем, что конечная точка лежит в пределах доски
            if (newX >= 0 && newX < 8 && newZ >= 0 && newZ < 8) {

                if (Math.abs(move[0]) == 2) {
                    // --- ВАРИАНТ 1: 2 шага по X, затем 1 шаг по Z ---
                    int stepX = move[0] > 0 ? 1 : -1;

                    path.add(getCenterCell(corner, cellX + stepX, cellZ));     // Прыжок 1 (на 1 клетку по X)
                    path.add(getCenterCell(corner, cellX + move[0], cellZ));   // Прыжок 2 (на 2 клетку по X - поворот)
                    path.add(getCenterCell(corner, newX, newZ));               // Прыжок 3 (финал, смещение по Z)
                } else {
                    // --- ВАРИАНТ 2: 2 шага по Z, затем 1 шаг по X ---
                    int stepZ = move[1] > 0 ? 1 : -1;

                    path.add(getCenterCell(corner, cellX, cellZ + stepZ));     // Прыжок 1 (на 1 клетку по Z)
                    path.add(getCenterCell(corner, cellX, cellZ + move[1]));   // Прыжок 2 (на 2 клетку по Z - поворот)
                    path.add(getCenterCell(corner, newX, newZ));               // Прыжок 3 (финал, смещение по X)
                }

                return path; // Возвращаем массив, где строго 3 разные клетки
            }
        }
        path.add(start);
        return path;
    }

    private int[] getCellIndex(BlockPos corner, BlockPos cell) {
        return new int[]{
                (cell.getX() - corner.getX()) / 5,
                (cell.getZ() - corner.getZ()) / 5
        };
    }

    // ===== ПРОВЕРКА БЕЗОПАСНОСТИ =====
    private boolean isPlayerSafe(ServerPlayer player, ChessArenaData data) {
        for (BlockPos danger : data.getDangerCells()) {
            if (data.getPlayerCell().equals(danger)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПОПАЛ ПОД УДАР! ✦"));
                return false;
            }
        }
        return true;
    }

    private void onPlayerDeath(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ChessArenaData data = arenaData.get(uuid);
        if (data != null) {
            ServerLevel level = (ServerLevel) player.level();
            removeBarriers(level, data); // ← Добавь
            removeAllPieces(level, data);
        }
        arenaData.remove(uuid);

        player.kill();
        DungeonManager.getInstance().onPlayerDeath(player);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПРОИГРАЛ ИСПЫТАНИЕ! ✦"));
    }

    private void nextWave(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = (ServerLevel) player.level();
        removeBarriers(level, data);

        data.nextWave();

        if (data.isDead()) {
            data.setCompleted(true);
            data.setArenaActive(false);
            arenaData.remove(player.getUUID());
            removeAllPieces(level, data); // ← Добавь
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ ✦ ✦ ТЫ ПРОШЁЛ ВСЕ ВОЛНЫ! ✦ ✦ ✦"));
            return;
        }

        data.setSelectionPhase(true);
        data.resetSelectionTicks();
        spawnWave(player, data);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✦ Волна §f" + data.getCurrentWave() + " §aиз §f" + TOTAL_WAVES));
    }

    private void removeAllPieces(ServerLevel level, ChessArenaData data) {
        if (data == null) return;

        // Удаляем все фигуры на уровне
        var entities = level.getEntitiesOfClass(
                Entity.class,
                new AABB(BlockPos.ZERO).inflate(1000)
        );

        for (Entity entity : entities) {
            if (entity instanceof ArenaPawnEntity ||
                    entity instanceof ArenaRookEntity ||
                    entity instanceof ArenaKnightEntity) {
                entity.discard();
            }
        }
        data.clearPieces();
    }

    public void exitArena(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data != null) {
            ServerLevel level = (ServerLevel) player.level();
            removeBarriers(level, data);
        }
        arenaData.remove(player.getUUID());
    }

    public boolean isInArena(ServerPlayer player) {
        return arenaData.containsKey(player.getUUID());
    }
}