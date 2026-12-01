package com.moonDark.dungeon.chess;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.entity.figure.ArenaKnightEntity;
import com.moonDark.entity.figure.ArenaPawnEntity;
import com.moonDark.entity.figure.ArenaQueenEntity;
import com.moonDark.entity.figure.ArenaRookEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

import java.util.*;

/**
 * Испытание «Расчёт» (геймкарта, раздел 5): шахматная доска 8×8, клетки по 5 блоков.
 * <p>
 * Раунд: фигуры появляются и <b>сразу показывают свой ход</b> красной разметкой
 * (путь и конечная клетка) → игрок выбирает безопасную клетку → вокруг центральной
 * зоны 3×3 его клетки встаёт барьер → фигуры ходят → кто оказался на опасной
 * клетке, погибает. Раунды из {@link CalculationRounds}: первый — учебный.
 */
public class ChessArenaController {

    private static final ChessArenaController INSTANCE = new ChessArenaController();

    public static final int BOARD_SIZE = 8;
    public static final int CELL_SIZE = 5;
    /** Половина зоны игрока: барьер на расстоянии 2 от центра даёт свободную зону 3×3. */
    private static final int ZONE_BARRIER_OFFSET = 2;
    private static final int BARRIER_HEIGHT = 4;
    /** Как часто обновлять разметку опасных клеток, тики. */
    private static final int TELEGRAPH_INTERVAL = 4;

    private static final DustParticleOptions DANGER_PATH = new DustParticleOptions(new Vector3f(1.0F, 0.1F, 0.1F), 1.4F);
    private static final DustParticleOptions DANGER_END = new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.0F), 2.2F);

    private static final int[][] ROOK_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] QUEEN_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] KNIGHT_MOVES = {{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

    private final Map<UUID, ChessArenaData> arenaData = new HashMap<>();
    private final Random random = new Random();

    private ChessArenaController() {
    }

    public static ChessArenaController getInstance() {
        return INSTANCE;
    }

    private static int selectTicks() {
        return MoonDarkConfig.CALCULATION_SELECT_TICKS.get();
    }

    private static int moveTicks() {
        return MoonDarkConfig.CALCULATION_MOVE_TICKS.get();
    }

    // ==================== СТАРТ ====================

    public void startArena(ServerPlayer player, BlockPos cornerPos, ArenaMode mode) {
        exitArena(player);

        ChessArenaData data = new ChessArenaData();
        data.setMode(mode);
        data.setCornerPos(cornerPos);
        data.setDimension(player.level().dimension());
        data.setArenaActive(true);
        data.setCurrentWave(1);
        data.setPlayerCell(getCenterCell(cornerPos, 4, 4));
        arenaData.put(player.getUUID(), data);

        if (mode == ArenaMode.RAID) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.start",
                    ChessArenaData.RAID_TOTAL_WAVES));
        } else {
            player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.farm_start"));
        }
        startRound(player, data);
    }

    // ==================== ТИК ====================

    public void tick(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null || !data.isArenaActive()) return;

        data.tickSelection();
        if (data.getMode() == ArenaMode.FARM) {
            data.tickFarmTimer();
        }

        if (data.isSelectionPhase()) {
            tickSelection(player, data);
        } else if (data.getSelectionTicks() >= moveTicks()) {
            // Ход окончен: проверяем, где стоит игрок
            if (!isPlayerSafe(data)) {
                handlePlayerDeath(player);
                return;
            }
            finishRound(player, data);
        }
    }

    private void tickSelection(ServerPlayer player, ChessArenaData data) {
        int ticks = data.getSelectionTicks();
        int total = selectTicks();
        int secondsLeft = Math.max(0, (total - ticks + 19) / 20);
        String color = secondsLeft > 3 ? "§a" : secondsLeft > 1 ? "§e" : "§c";
        player.displayClientMessage(Component.literal("⏱ " + color + secondsLeft + "с " + buildProgressBar(ticks, total)), true);

        updatePlayerCell(player, data);
        if (ticks % TELEGRAPH_INTERVAL == 0) {
            showTelegraph(player, data);
        }

        if (ticks >= total) {
            data.setSelectionPhase(false);
            data.resetSelectionTicks();
            lockPlayer(player, data);
            movePieces(player, data);
        }
    }

    private String buildProgressBar(int current, int max) {
        int totalBars = 10;
        int filledBars = Math.min(totalBars, (int) ((float) current / max * totalBars));
        StringBuilder bar = new StringBuilder("§7[");
        for (int i = 0; i < totalBars; i++) {
            bar.append(i < filledBars ? "§a█" : "§7░");
        }
        return bar.append("§7]").toString();
    }

    // ==================== РАУНД ====================

    private void startRound(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        removeAllPieces(level, data);
        data.clearDangerCells();
        data.setSelectionPhase(true);
        data.resetSelectionTicks();

        int round = data.getCurrentWave();
        List<BlockPos> occupied = new ArrayList<>();
        for (ChessPieceType type : CalculationRounds.pieces(round)) {
            BlockPos cell = getFreeCell(data, occupied);
            occupied.add(cell);
            ChessPieceData piece = new ChessPieceData(type, cell);
            data.addPiece(piece);
            planMove(data, piece);
            spawnPieceEntity(level, data, piece);
        }

        if (data.getMode() == ArenaMode.RAID) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.round",
                    round, ChessArenaData.RAID_TOTAL_WAVES));
        }
        if (CalculationRounds.isTraining(round)) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.hint"));
        }
    }

    private void finishRound(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        removeBarriers(level, data);
        data.nextWave();

        if (data.isDead()) {
            removeAllPieces(level, data);
            data.setCompleted(true);
            data.setArenaActive(false);
            arenaData.remove(player.getUUID());
            if (data.getMode() == ArenaMode.RAID) {
                player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.complete"));
                // В данже 40-го дня победа открывает следующее испытание
                DungeonManager.getInstance().onTrialCompleted(player, DungeonTrial.CALCULATION);
            } else {
                player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.farm_complete"));
            }
            return;
        }
        startRound(player, data);
    }

    // ==================== ХОДЫ ФИГУР ====================

    /**
     * Ход фигуры выбирается в начале раунда, чтобы игрок видел его до выбора клетки.
     * Опасны стартовая клетка, путь и конечная клетка.
     */
    private void planMove(ChessArenaData data, ChessPieceData piece) {
        BlockPos corner = data.getCornerPos();
        BlockPos start = piece.getStartCell();
        int[] idx = getCellIndex(corner, start);
        List<BlockPos> path = switch (piece.getType()) {
            case PAWN -> List.of();
            case ROOK -> randomLine(corner, idx, ROOK_DIRS);
            case QUEEN -> randomLine(corner, idx, QUEEN_DIRS);
            case KNIGHT -> knightPath(corner, idx);
        };

        List<BlockPos> danger = new ArrayList<>();
        danger.add(start);
        danger.addAll(path);
        piece.setTargetPath(new ArrayList<>(path));
        piece.setTargetCell(path.isEmpty() ? start : path.get(path.size() - 1));
        piece.setDangerZone(danger);
        data.getDangerCells().addAll(danger);
    }

    /** Прямая до края доски в случайном направлении, где есть хотя бы одна клетка. */
    private List<BlockPos> randomLine(BlockPos corner, int[] idx, int[][] dirs) {
        List<int[]> shuffled = new ArrayList<>(Arrays.asList(dirs));
        Collections.shuffle(shuffled, random);
        for (int[] d : shuffled) {
            List<BlockPos> line = new ArrayList<>();
            int x = idx[0] + d[0];
            int z = idx[1] + d[1];
            while (onBoard(x, z)) {
                line.add(getCenterCell(corner, x, z));
                x += d[0];
                z += d[1];
            }
            if (!line.isEmpty()) return line;
        }
        return List.of();
    }

    /** Ход конём; правило маршрута — сначала длинное плечо (2 клетки), затем короткое. */
    private List<BlockPos> knightPath(BlockPos corner, int[] idx) {
        List<int[]> moves = new ArrayList<>(Arrays.asList(KNIGHT_MOVES));
        Collections.shuffle(moves, random);
        for (int[] m : moves) {
            int nx = idx[0] + m[0];
            int nz = idx[1] + m[1];
            if (!onBoard(nx, nz)) continue;
            List<BlockPos> path = new ArrayList<>();
            if (Math.abs(m[0]) == 2) {
                int step = Integer.signum(m[0]);
                path.add(getCenterCell(corner, idx[0] + step, idx[1]));
                path.add(getCenterCell(corner, idx[0] + m[0], idx[1]));
            } else {
                int step = Integer.signum(m[1]);
                path.add(getCenterCell(corner, idx[0], idx[1] + step));
                path.add(getCenterCell(corner, idx[0], idx[1] + m[1]));
            }
            path.add(getCenterCell(corner, nx, nz));
            return path;
        }
        return List.of();
    }

    private void spawnPieceEntity(ServerLevel level, ChessArenaData data, ChessPieceData piece) {
        BlockPos cell = piece.getStartCell();
        Entity entity = switch (piece.getType()) {
            case PAWN -> {
                // Пешка висит над своей клеткой всё время выбора и падает на неё
                ArenaPawnEntity pawn = new ArenaPawnEntity(level, cell.above(15), cell, 10.0);
                pawn.setWaitTicks(selectTicks());
                yield pawn;
            }
            case ROOK -> new ArenaRookEntity(level, cell.below(), cell.below(), 15.0);
            case QUEEN -> new ArenaQueenEntity(level, cell.below(), 15.0);
            case KNIGHT -> new ArenaKnightEntity(level, cell.below(), cell.below(), 12.0);
        };
        level.addFreshEntity(entity);
        data.addPieceEntityId(entity.getId());
        piece.setEntityId(entity.getId());
    }

    private void movePieces(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        for (ChessPieceData piece : data.getPieces()) {
            List<BlockPos> path = piece.getTargetPath();
            if (path == null || path.isEmpty()) continue; // пешка падает сама по таймеру

            Entity entity = level.getEntity(piece.getEntityId());
            BlockPos start = piece.getStartCell().below();
            List<BlockPos> fixedPath = new ArrayList<>();
            for (BlockPos p : path) {
                fixedPath.add(p.below());
            }
            if (entity instanceof ArenaKnightEntity knight) {
                knight.startMovePath(start, fixedPath);
            } else if (entity instanceof ArenaRookEntity rook) {
                rook.startMovePath(start, fixedPath);
            }
        }
    }

    /** Красная разметка: путь и стартовая клетка — тонкая, конечная клетка — плотная. */
    private void showTelegraph(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        double spread = CELL_SIZE * 0.3;
        for (ChessPieceData piece : data.getPieces()) {
            BlockPos end = piece.getTargetCell();
            for (BlockPos cell : piece.getDangerZone()) {
                boolean isEnd = cell.equals(end);
                level.sendParticles(player, isEnd ? DANGER_END : DANGER_PATH, true,
                        cell.getX() + 0.5, cell.getY() + 0.15, cell.getZ() + 0.5,
                        isEnd ? 10 : 5, spread, 0.05, spread, 0);
            }
        }
    }

    // ==================== ИГРОК ====================

    private void updatePlayerCell(ServerPlayer player, ChessArenaData data) {
        BlockPos cell = getCellAt(data.getCornerPos(), player.blockPosition());
        if (cell != null) {
            data.setPlayerCell(cell);
        }
    }

    /** Ход сделан: игрок ставится в центр своей клетки, вокруг зоны 3×3 встаёт барьер. */
    private void lockPlayer(ServerPlayer player, ChessArenaData data) {
        BlockPos center = data.getPlayerCell();
        if (center == null) return;

        player.teleportTo(center.getX() + 0.5, player.getY(), center.getZ() + 0.5);
        player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.locked"));

        ServerLevel level = arenaLevel(player, data);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> placed = new ArrayList<>();
        int minX = center.getX() - ZONE_BARRIER_OFFSET;
        int maxX = center.getX() + ZONE_BARRIER_OFFSET;
        int minZ = center.getZ() - ZONE_BARRIER_OFFSET;
        int maxZ = center.getZ() + ZONE_BARRIER_OFFSET;
        int startY = center.getY() - 1;

        for (int y = startY; y < startY + BARRIER_HEIGHT; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                    if (!edge) continue;
                    pos.set(x, y, z);
                    if (!level.getBlockState(pos).isAir()) continue; // не трогаем постройку
                    level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), 3);
                    placed.add(pos.immutable());
                }
            }
        }
        data.setPlaceBarriers(placed);
    }

    private void removeBarriers(ServerLevel level, ChessArenaData data) {
        if (data.getPlaceBarriers() == null) return;
        for (BlockPos pos : data.getPlaceBarriers()) {
            if (level.getBlockState(pos).is(Blocks.BARRIER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        data.getPlaceBarriers().clear();
    }

    private boolean isPlayerSafe(ChessArenaData data) {
        return !data.getDangerCells().contains(data.getPlayerCell());
    }

    /** Игрок погиб на доске: арена убирается, факел гасит общий обработчик смерти в данже. */
    public void handlePlayerDeath(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null || data.hasPlayerDied()) return;
        data.setPlayerDied(true);

        ServerLevel level = arenaLevel(player, data);
        removeBarriers(level, data);
        removeAllPieces(level, data);
        arenaData.remove(player.getUUID());

        player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.lost"));
        player.hurt(player.damageSources().magic(), Float.MAX_VALUE);
    }

    private void removeAllPieces(ServerLevel level, ChessArenaData data) {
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
        ChessArenaData data = arenaData.remove(player.getUUID());
        if (data != null) {
            ServerLevel level = arenaLevel(player, data);
            removeBarriers(level, data);
            removeAllPieces(level, data);
        }
    }

    public boolean isInArena(ServerPlayer player) {
        return arenaData.containsKey(player.getUUID());
    }

    // ==================== КЛЕТКИ ====================

    private static boolean onBoard(int x, int z) {
        return x >= 0 && x < BOARD_SIZE && z >= 0 && z < BOARD_SIZE;
    }

    public static BlockPos getCenterCell(BlockPos corner, int cellX, int cellZ) {
        return new BlockPos(
                corner.getX() + cellX * CELL_SIZE + CELL_SIZE / 2,
                corner.getY(),
                corner.getZ() + cellZ * CELL_SIZE + CELL_SIZE / 2
        );
    }

    private BlockPos getCellAt(BlockPos corner, BlockPos pos) {
        int dx = pos.getX() - corner.getX();
        int dz = pos.getZ() - corner.getZ();
        if (dx < 0 || dz < 0) return null;
        int x = dx / CELL_SIZE;
        int z = dz / CELL_SIZE;
        if (!onBoard(x, z)) return null;
        return getCenterCell(corner, x, z);
    }

    private int[] getCellIndex(BlockPos corner, BlockPos cell) {
        return new int[]{
                (cell.getX() - corner.getX()) / CELL_SIZE,
                (cell.getZ() - corner.getZ()) / CELL_SIZE
        };
    }

    private BlockPos getFreeCell(ChessArenaData data, List<BlockPos> used) {
        List<BlockPos> free = new ArrayList<>();
        for (int x = 0; x < BOARD_SIZE; x++) {
            for (int z = 0; z < BOARD_SIZE; z++) {
                BlockPos cell = getCenterCell(data.getCornerPos(), x, z);
                if (!used.contains(cell)) free.add(cell);
            }
        }
        return free.get(random.nextInt(free.size()));
    }

    private ServerLevel arenaLevel(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = player.server.getLevel(data.getDimension());
        return level != null ? level : (ServerLevel) player.level();
    }
}
