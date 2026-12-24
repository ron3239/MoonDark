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
 * Раунд: фигуры <b>сразу показывают свой ход</b> красной разметкой (путь и конечная
 * клетка) → игрок выбирает безопасную клетку → вокруг центральной зоны 3×3 его клетки
 * встаёт барьер → фигуры ходят → кто оказался на опасной клетке, погибает.
 * Фигуры копятся от раунда к раунду ({@link CalculationRounds}), первый раунд учебный.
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

    // ==================== РАУНД ====================

    /** Сколько клеток доски должно остаться безопасными после планирования ходов. */
    private static final int MIN_SAFE_CELLS = 8;
    /** Ладья и ферзь ходят на 1…MAX_SLIDE клеток. */
    private static final int MAX_SLIDE = 5;

    /**
     * Начало раунда. Фигуры копятся: прежние продолжают с клетки, где закончили ход,
     * новые выходят на свободные клетки. Пешка, дошедшая до последней горизонтали
     * (края доски со стороны входа), превращается в ферзя.
     */
    private void startRound(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        BlockPos corner = data.getCornerPos();
        data.clearDangerCells();
        data.setSelectionPhase(true);
        data.resetSelectionTicks();
        int round = data.getCurrentWave();

        // 1. Прежние фигуры
        List<ChessPieceData> next = new ArrayList<>();
        for (ChessPieceData old : data.getPieces()) {
            BlockPos cell = old.getTargetCell();
            if (old.getType() == ChessPieceType.PAWN && getCellIndex(corner, cell)[0] == 0) {
                removeEntity(level, data, old.getEntityId());
                next.add(new ChessPieceData(ChessPieceType.QUEEN, cell));
                player.sendSystemMessage(Component.translatable("message.moon_dark.calculation.promotion"));
                continue;
            }
            ChessPieceData moved = new ChessPieceData(old.getType(), cell);
            moved.setEntityId(old.getEntityId());
            next.add(moved);
        }

        // 2. Новые фигуры — на свободные клетки, не на игрока
        List<BlockPos> occupied = new ArrayList<>();
        for (ChessPieceData p : next) occupied.add(p.getStartCell());
        if (data.getPlayerCell() != null) occupied.add(data.getPlayerCell());
        for (ChessPieceType type : CalculationRounds.added(round)) {
            if (next.size() >= CalculationRounds.MAX_PIECES) break;
            BlockPos cell = getFreeCell(data, occupied);
            occupied.add(cell);
            next.add(new ChessPieceData(type, cell));
        }
        data.clearPieces();
        next.forEach(data::addPiece);

        // 3. Ходы всех фигур, затем 4. сущности: новые появляются, пешки перепрыгивают
        planAll(data);
        for (ChessPieceData piece : data.getPieces()) {
            ensureEntity(level, data, piece);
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
                // В данже 20-го дня победа открывает следующее испытание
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
     * Ходы всех фигур выбираются в начале раунда, чтобы игрок видел их до выбора клетки.
     * Фигуры не встают на одну клетку, ладья и ферзь не перепрыгивают другие фигуры.
     * Если безопасных клеток слишком мало, ходы перевыбираются короче.
     */
    private void planAll(ChessArenaData data) {
        for (int attempt = 0; attempt < 8; attempt++) {
            data.clearDangerCells();
            Set<BlockPos> current = new HashSet<>();
            for (ChessPieceData p : data.getPieces()) current.add(p.getStartCell());
            Set<BlockPos> reserved = new HashSet<>();
            int maxSlide = Math.max(1, MAX_SLIDE - attempt / 2);
            for (ChessPieceData piece : data.getPieces()) {
                planMove(data, piece, current, reserved, maxSlide);
            }
            if (safeCells(data) >= MIN_SAFE_CELLS) return;
        }
    }

    private int safeCells(ChessArenaData data) {
        Set<BlockPos> unsafe = new HashSet<>(data.getDangerCells());
        for (ChessPieceData p : data.getPieces()) unsafe.add(p.getTargetCell());
        return BOARD_SIZE * BOARD_SIZE - unsafe.size();
    }

    /** Опасны стартовая клетка, путь и конечная клетка; для пешки — клетка, куда она падает. */
    private void planMove(ChessArenaData data, ChessPieceData piece, Set<BlockPos> current, Set<BlockPos> reserved,
                          int maxSlide) {
        BlockPos corner = data.getCornerPos();
        BlockPos start = piece.getStartCell();
        int[] idx = getCellIndex(corner, start);
        List<BlockPos> danger = new ArrayList<>();
        List<BlockPos> path;

        if (piece.getType() == ChessPieceType.PAWN) {
            // Новая пешка падает на свою клетку; стоящая перепрыгивает на клетку к входу
            BlockPos landing = start;
            if (piece.getEntityId() >= 0 && onBoard(idx[0] - 1, idx[1])) {
                BlockPos forward = getCenterCell(corner, idx[0] - 1, idx[1]);
                if (!current.contains(forward) && !reserved.contains(forward)) landing = forward;
            }
            path = List.of();
            piece.setTargetCell(landing);
            danger.add(landing);
        } else {
            path = switch (piece.getType()) {
                case ROOK -> randomLine(corner, idx, ROOK_DIRS, current, reserved, maxSlide);
                case QUEEN -> randomLine(corner, idx, QUEEN_DIRS, current, reserved, maxSlide);
                case KNIGHT -> knightPath(corner, idx, current, reserved);
                default -> List.of();
            };
            piece.setTargetCell(path.isEmpty() ? start : path.get(path.size() - 1));
            danger.add(start);
            danger.addAll(path);
        }
        piece.setTargetPath(new ArrayList<>(path));
        piece.setDangerZone(danger);
        reserved.add(piece.getTargetCell());
        data.getDangerCells().addAll(danger);
    }

    /** Прямая в случайном направлении: до края доски, до чужой фигуры или на maxLen клеток. */
    private List<BlockPos> randomLine(BlockPos corner, int[] idx, int[][] dirs, Set<BlockPos> current,
                                      Set<BlockPos> reserved, int maxLen) {
        List<int[]> shuffled = new ArrayList<>(Arrays.asList(dirs));
        Collections.shuffle(shuffled, random);
        for (int[] d : shuffled) {
            int length = 1 + random.nextInt(maxLen);
            List<BlockPos> line = new ArrayList<>();
            int x = idx[0] + d[0];
            int z = idx[1] + d[1];
            while (onBoard(x, z) && line.size() < length) {
                BlockPos cell = getCenterCell(corner, x, z);
                if (current.contains(cell)) break; // фигуры не перепрыгивают друг друга
                line.add(cell);
                x += d[0];
                z += d[1];
            }
            while (!line.isEmpty() && reserved.contains(line.get(line.size() - 1))) {
                line.remove(line.size() - 1);
            }
            if (!line.isEmpty()) return line;
        }
        return List.of();
    }

    /** Ход конём; правило маршрута — сначала длинное плечо (2 клетки), затем короткое. */
    private List<BlockPos> knightPath(BlockPos corner, int[] idx, Set<BlockPos> current, Set<BlockPos> reserved) {
        List<int[]> moves = new ArrayList<>(Arrays.asList(KNIGHT_MOVES));
        Collections.shuffle(moves, random);
        for (int[] m : moves) {
            int nx = idx[0] + m[0];
            int nz = idx[1] + m[1];
            if (!onBoard(nx, nz)) continue;
            BlockPos end = getCenterCell(corner, nx, nz);
            if (current.contains(end) || reserved.contains(end)) continue;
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
            path.add(end);
            return path;
        }
        return List.of();
    }

    /** Создать сущность новой фигуры; пешку, которая перепрыгивает, — заново над клеткой падения. */
    private void ensureEntity(ServerLevel level, ChessArenaData data, ChessPieceData piece) {
        if (piece.getType() == ChessPieceType.PAWN) {
            boolean jumps = !piece.getTargetCell().equals(piece.getStartCell());
            if (piece.getEntityId() >= 0 && !jumps) return; // зажата — стоит на месте
            removeEntity(level, data, piece.getEntityId());
            BlockPos landing = piece.getTargetCell();
            ArenaPawnEntity pawn = new ArenaPawnEntity(level, landing.above(15), landing, 10.0);
            pawn.setWaitTicks(selectTicks());
            addEntity(level, data, piece, pawn);
            return;
        }
        if (piece.getEntityId() >= 0 && level.getEntity(piece.getEntityId()) != null) return;
        BlockPos cell = piece.getStartCell();
        Entity entity = switch (piece.getType()) {
            case ROOK -> new ArenaRookEntity(level, cell.below(), cell.below(), 15.0);
            case QUEEN -> new ArenaQueenEntity(level, cell.below(), 15.0);
            case KNIGHT -> new ArenaKnightEntity(level, cell.below(), cell.below(), 12.0);
            default -> throw new IllegalStateException();
        };
        addEntity(level, data, piece, entity);
    }

    private void addEntity(ServerLevel level, ChessArenaData data, ChessPieceData piece, Entity entity) {
        level.addFreshEntity(entity);
        data.addPieceEntityId(entity.getId());
        piece.setEntityId(entity.getId());
    }

    private void removeEntity(ServerLevel level, ChessArenaData data, int entityId) {
        if (entityId < 0) return;
        Entity entity = level.getEntity(entityId);
        if (entity != null) entity.discard();
        data.getPieceEntityIds().remove(entityId);
    }

    private void movePieces(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        for (ChessPieceData piece : data.getPieces()) {
            List<BlockPos> path = piece.getTargetPath();
            if (piece.getType() == ChessPieceType.PAWN || path == null || path.isEmpty()) continue; // пешка падает сама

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

    /**
     * В данже опасные клетки видны на самом полу: путь — тёмно-красный, конечная клетка — ярко-красная
     * с горящей серединой. На случайной местности (тренировка по команде) пол не трогаем — там частицы.
     */
    private void paintDanger(ServerLevel level, ChessArenaData data) {
        java.util.Map<BlockPos, Boolean> cells = new HashMap<>();
        for (ChessPieceData piece : data.getPieces()) {
            for (BlockPos cell : piece.getDangerZone()) cells.merge(cell, cell.equals(piece.getTargetCell()), Boolean::logicalOr);
        }
        cells.forEach((cell, end) -> {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos pos = cell.offset(dx, -2, dz);
                    var old = level.getBlockState(pos);
                    if (old.isAir()) continue;
                    boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    var state = (end ? dx == 0 && dz == 0 ? Blocks.REDSTONE_BLOCK : edge ? Blocks.RED_CONCRETE : Blocks.RED_GLAZED_TERRACOTTA
                            : edge ? Blocks.RED_NETHER_BRICKS : Blocks.RED_TERRACOTTA).defaultBlockState();
                    data.getPainted().putIfAbsent(pos, old);
                    level.setBlock(pos, state, 2);
                }
            }
        });
    }

    private void clearPaint(ServerLevel level, ChessArenaData data) {
        data.getPainted().forEach((pos, state) -> level.setBlock(pos, state, 2));
        data.getPainted().clear();
    }

    /** Красная разметка: путь и стартовая клетка — тонкая, конечная клетка — плотная. */
    private void showTelegraph(ServerPlayer player, ChessArenaData data) {
        ServerLevel level = arenaLevel(player, data);
        if (data.getMode() == ArenaMode.RAID) {
            if (data.getPainted().isEmpty()) paintDanger(level, data);
            return;
        }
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
        clearPaint(level, data);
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

    /** Для HUD: раунд, всего раундов, остаток времени на выбор клетки в сотых. */
    public int[] hud(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null) return new int[3];
        int bar = data.isSelectionPhase() ? 100 - 100 * data.getSelectionTicks() / Math.max(1, selectTicks()) : 0;
        return new int[]{Math.min(data.getCurrentWave(), ChessArenaData.RAID_TOTAL_WAVES), ChessArenaData.RAID_TOTAL_WAVES, Math.max(0, bar)};
    }

    public boolean isInArena(ServerPlayer player) {
        return arenaData.containsKey(player.getUUID());
    }

    // ==================== ДЛЯ ПРОВЕРОК ====================

    /** Раунд, число фигур на доске и фаза одной строкой, или «не идёт». */
    public String debugState(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null) return "не идёт";
        return "раунд=" + data.getCurrentWave() + " фигур=" + data.getPieces().size()
                + " выбор=" + data.isSelectionPhase() + " опасных=" + new HashSet<>(data.getDangerCells()).size();
    }

    public int pieceCount(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        return data == null ? -1 : data.getPieces().size();
    }

    public int round(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        return data == null ? -1 : data.getCurrentWave();
    }

    /** Центр безопасной клетки в фазе выбора (не опасна и не конечная клетка фигуры), или null. */
    @javax.annotation.Nullable
    public BlockPos safeCell(ServerPlayer player) {
        ChessArenaData data = arenaData.get(player.getUUID());
        if (data == null || !data.isSelectionPhase()) return null;
        Set<BlockPos> unsafe = new HashSet<>(data.getDangerCells());
        for (ChessPieceData p : data.getPieces()) {
            unsafe.add(p.getTargetCell());
            unsafe.add(p.getStartCell());
        }
        for (int x = 0; x < BOARD_SIZE; x++) {
            for (int z = 0; z < BOARD_SIZE; z++) {
                BlockPos cell = getCenterCell(data.getCornerPos(), x, z);
                if (!unsafe.contains(cell)) return cell;
            }
        }
        return null;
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
