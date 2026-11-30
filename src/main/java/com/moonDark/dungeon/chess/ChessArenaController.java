package com.moonDark.dungeon.chess;

import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.entity.figure.ArenaKnightEntity;
import com.moonDark.entity.figure.ArenaPawnEntity;
import com.moonDark.entity.figure.ArenaRookEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.util.*;

public class ChessArenaController {

    private static final ChessArenaController INSTANCE = new ChessArenaController();
    private final Map<UUID, ChessArenaData> arenaData = new HashMap<>();
    private final Random random = new Random();

    public static final int SELECTION_TIME = 100;
    public static final int ATTACK_DELAY = 80;

    private ChessArenaController() {
    }

    public static ChessArenaController getInstance() {
        return INSTANCE;
    }

    public void startArena(ServerPlayer player, BlockPos cornerPos, ArenaMode mode) {
        UUID uuid = player.getUUID();
        ChessArenaData data = new ChessArenaData();
        data.setMode(mode);
        data.setCornerPos(cornerPos);
        data.setDimension(player.level().dimension());
        data.setArenaActive(true);
        data.setSelectionPhase(true);
        data.setCurrentWave(1);
        data.setSelectionTicks(0);
        data.setPlayerCell(getCenterCell(cornerPos, 4, 4));

        arenaData.put(uuid, data);
        spawnWave(player, data);

        if (mode == ArenaMode.RAID) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ РЕЙД НАЧАЛСЯ! ✦"));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§7Волна §f1 §7из §f" + ChessArenaData.RAID_TOTAL_WAVES));
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ ФАРМ НАЧАЛСЯ! ✦"));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§7Выживай §f10 §7минут!"));
        }
    }

    public void tick(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ChessArenaData data = arenaData.get(uuid);
        if (data == null || !data.isArenaActive()) return;

        if (data.isSelectionPhase()) {
            data.tickSelection();

            int ticks = data.getSelectionTicks();
            int secondsLeft = Math.max(0, (SELECTION_TIME - ticks) / 20);

            String color = secondsLeft > 3 ? "§a" : secondsLeft > 1 ? "§e" : "§c";
            String bar = buildProgressBar(ticks, SELECTION_TIME);

            player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("⏱ " + color + secondsLeft + "с " + bar),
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

            if (data.getMode() == ArenaMode.FARM) {
                data.tickFarmTimer();
                int remainingTicks = ChessArenaData.FARM_TOTAL_TICKS - data.getFarmTimer();
                int minutes = remainingTicks / 1200;
                int seconds = (remainingTicks % 1200) / 20;
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                                "§e⏱ " + minutes + ":" + (seconds < 10 ? "0" : "") + seconds
                        ),
                        true
                );
            }

            if (data.getSelectionTicks() >= ATTACK_DELAY) {
                if (!isPlayerSafe(player, data)) {
                    handlePlayerDeath(player);
                    return;
                }
                nextWave(player, data);
            }
        }
    }

    private String buildProgressBar(int current, int max) {
        int totalBars = 10;
        int filledBars = (int) ((float) current / max * totalBars);
        StringBuilder bar = new StringBuilder("§7[");
        for (int i = 0; i < totalBars; i++) {
            bar.append(i < filledBars ? "§a█" : "§7░");
        }
        bar.append("§7]");
        return bar.toString();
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

        int startY = centerPos.getY() - 1;
        int height = 4;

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
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            data.getPlaceBarriers().clear();
        }
    }

    // ===== СПАВН ВОЛНЫ =====
    private void spawnWave(ServerPlayer player, ChessArenaData data) {
        data.clearDangerCells();

        int wave = data.getCurrentWave();
        List<BlockPos> occupied = new ArrayList<>();
        occupied.add(data.getPlayerCell());
        for (ChessPieceData existing : data.getPieces()) {
            occupied.add(existing.getStartCell());
        }

        int newPieces;
        if (wave == 1) {
            newPieces = 5;
        } else if (wave == 2) {
            newPieces = 3;
        } else {
            newPieces = 4;
        }

        for (int i = 0; i < newPieces; i++) {
            ChessPieceType type = getRandomPieceType(wave);
            BlockPos cell = getFreeCell(data, occupied);
            occupied.add(cell);
            ChessPieceData pieceData = new ChessPieceData(type, cell);
            data.addPiece(pieceData);
            spawnPieceEntity(player, type, cell, data, pieceData);
        }
    }

    private ChessPieceType getRandomPieceType(int wave) {
        List<ChessPieceType> available = new ArrayList<>();
        available.add(ChessPieceType.KNIGHT);
        available.add(ChessPieceType.ROOK);
        if (wave >= 3) {
            available.add(ChessPieceType.PAWN);
        }
        return available.get(random.nextInt(available.size()));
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

    private void spawnPieceEntity(ServerPlayer player, ChessPieceType type, BlockPos cell, ChessArenaData data, ChessPieceData pieceData) {
        ServerLevel level = (ServerLevel) player.level();

        switch (type) {
            case PAWN -> {
                BlockPos spawnPos = new BlockPos(cell.getX(), cell.getY() + 15, cell.getZ());
                ArenaPawnEntity pawn = new ArenaPawnEntity(level, spawnPos, cell, 10.0);
                level.addFreshEntity(pawn);
                data.addPieceEntityId(pawn.getId());
                pieceData.setEntityId(pawn.getId());
            }
            case ROOK -> {
                BlockPos spawnCell = new BlockPos(cell.getX(), cell.getY() - 1, cell.getZ());
                ArenaRookEntity rook = new ArenaRookEntity(level, spawnCell, spawnCell, 15.0);
                rook.setPos(spawnCell.getX() + 0.5, spawnCell.getY(), spawnCell.getZ() + 0.5);
                level.addFreshEntity(rook);
                data.addPieceEntityId(rook.getId());
                pieceData.setEntityId(rook.getId());
            }
            case KNIGHT -> {
                BlockPos spawnCell = new BlockPos(cell.getX(), cell.getY() - 1, cell.getZ());
                ArenaKnightEntity knight = new ArenaKnightEntity(level, spawnCell, spawnCell, 12.0);
                knight.setPos(spawnCell.getX() + 0.5, spawnCell.getY(), spawnCell.getZ() + 0.5);
                level.addFreshEntity(knight);
                data.addPieceEntityId(knight.getId());
                pieceData.setEntityId(knight.getId());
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
                        piece.setTargetCell(line.get(line.size() - 1));
                        piece.setTargetPath(line);
                    }
                }
                case KNIGHT -> {
                    List<BlockPos> path = getKnightPath(corner, piece.getStartCell());
                    danger.addAll(path);
                    if (!path.isEmpty()) {
                        piece.setTargetPath(path);
                    }
                }
            }

            piece.setDangerZone(danger);
            data.getDangerCells().addAll(danger);
        }
    }

    // ===== ДВИЖЕНИЕ ФИГУР =====
    private void movePieces(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = (ServerLevel) player.level();

        for (ChessPieceData piece : data.getPieces()) {
            Entity entity = level.getEntity(piece.getEntityId());
            if (entity == null) continue;

            if (piece.getType() == ChessPieceType.KNIGHT && entity instanceof ArenaKnightEntity knight) {
                List<BlockPos> path = piece.getTargetPath();
                if (path == null || path.isEmpty()) continue;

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
                continue;
            }

            if (piece.getType() == ChessPieceType.ROOK && entity instanceof ArenaRookEntity rook) {
                List<BlockPos> line = piece.getTargetPath();
                if (line == null || line.isEmpty()) continue;

                BlockPos startFixed = new BlockPos(
                        piece.getStartCell().getX(),
                        piece.getStartCell().getY() - 1,
                        piece.getStartCell().getZ()
                );

                List<BlockPos> fixedPath = new ArrayList<>();
                for (BlockPos p : line) {
                    fixedPath.add(new BlockPos(p.getX(), p.getY() - 1, p.getZ()));
                }

                rook.startMovePath(startFixed, fixedPath);
            }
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
            case 0 -> { for (int x = cellX + 1; x < 8; x++) line.add(getCenterCell(corner, x, cellZ)); }
            case 1 -> { for (int x = cellX - 1; x >= 0; x--) line.add(getCenterCell(corner, x, cellZ)); }
            case 2 -> { for (int z = cellZ + 1; z < 8; z++) line.add(getCenterCell(corner, cellX, z)); }
            case 3 -> { for (int z = cellZ - 1; z >= 0; z--) line.add(getCenterCell(corner, cellX, z)); }
        }
        return line;
    }

    private List<BlockPos> getKnightPath(BlockPos corner, BlockPos start) {
        List<BlockPos> path = new ArrayList<>();
        int[] idx = getCellIndex(corner, start);
        int cellX = idx[0], cellZ = idx[1];

        int[][] moves = {{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};
        List<int[]> movesList = Arrays.asList(moves);
        Collections.shuffle(movesList);

        for (int[] move : movesList) {
            int newX = cellX + move[0];
            int newZ = cellZ + move[1];

            if (newX >= 0 && newX < 8 && newZ >= 0 && newZ < 8) {
                if (Math.abs(move[0]) == 2) {
                    int stepX = move[0] > 0 ? 1 : -1;
                    path.add(getCenterCell(corner, cellX + stepX, cellZ));
                    path.add(getCenterCell(corner, cellX + move[0], cellZ));
                    path.add(getCenterCell(corner, newX, newZ));
                } else {
                    int stepZ = move[1] > 0 ? 1 : -1;
                    path.add(getCenterCell(corner, cellX, cellZ + stepZ));
                    path.add(getCenterCell(corner, cellX, cellZ + move[1]));
                    path.add(getCenterCell(corner, newX, newZ));
                }
                return path;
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
                return false;
            }
        }
        return true;
    }

    // ===== ЕДИНЫЙ МЕТОД СМЕРТИ =====
    public void handlePlayerDeath(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ChessArenaData data = arenaData.get(uuid);
        if (data == null || data.hasPlayerDied()) return;
        data.setPlayerDied(true);

        ServerLevel level = arenaLevel(player, data);
        removeBarriers(level, data);
        removeAllPieces(level, data);
        arenaData.remove(uuid);

        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l✦ ТЫ ПРОИГРАЛ ИСПЫТАНИЕ! ✦"));

        // Факел гасит общий обработчик смерти в данже (DungeonEvents)
        player.hurt(player.damageSources().magic(), Float.MAX_VALUE);
    }

    private void nextWave(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = (ServerLevel) player.level();
        removeBarriers(level, data);

        for (ChessPieceData piece : data.getPieces()) {
            if (piece.getTargetPath() != null && piece.getTargetPath().size() >= 2) {
                piece.setStartCell(piece.getTargetPath().get(piece.getTargetPath().size() - 1));
            } else if (piece.getTargetCell() != null) {
                piece.setStartCell(piece.getTargetCell());
            }
        }

        data.nextWave();

        if (data.isDead()) {
            removeAllPieces(level, data);
            removeBarriers(level, data);
            data.setCompleted(true);
            data.setArenaActive(false);
            arenaData.remove(player.getUUID());
            if (data.getMode() == ArenaMode.RAID) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ ✦ ✦ ТЫ ПРОШЁЛ ВСЕ ВОЛНЫ! ✦ ✦ ✦"));
                // В данже 40-го дня победа открывает следующее испытание
                DungeonManager.getInstance().onTrialCompleted(player, DungeonTrial.CALCULATION);
            } else {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§5§l✦ ✦ ✦ ТЫ ВЫЖИЛ 10 МИНУТ! ✦ ✦ ✦"));
            }
            return;
        }

        data.setSelectionPhase(true);
        data.resetSelectionTicks();

        if (data.getMode() == ArenaMode.RAID) {
            spawnWave(player, data);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✦ Волна §f" + data.getCurrentWave() + " §aиз §f" + ChessArenaData.RAID_TOTAL_WAVES));
        }
    }

    private void removeAllPieces(ServerLevel level, ChessArenaData data) {
        if (data == null) return;

        for (int entityId : data.getPieceEntityIds()) {
            Entity entity = level.getEntity(entityId);
            if (entity != null) {
                entity.discard();
            }
        }
        data.clearPieceEntityIds();
        data.clearPieces();
    }

    public void exitArena(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data != null) {
            ServerLevel level = arenaLevel(player, data);
            removeBarriers(level, data);
            removeAllPieces(level, data);
        }
        arenaData.remove(player.getUUID());
    }

    /** Мир доски; если измерение недоступно — текущий мир игрока. */
    private ServerLevel arenaLevel(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = player.server.getLevel(data.getDimension());
        return level != null ? level : (ServerLevel) player.level();
    }

    public boolean isInArena(ServerPlayer player) {
        return arenaData.containsKey(player.getUUID());
    }
}
