package com.moonDark.dungeon.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Зал, построенный по текстовому плану (вид сверху, одна строка — один ряд по Z).
 * <p>
 * Символы:
 * <pre>
 *   ' '  пусто          '#'  стена          '.'  пол
 *   'S'  появление      'L'  факел          'R'  рунный маяк      'E'  выход
 * </pre>
 * Остальные символы задаёт легенда: символ → имя маркера ({@link HallMarkers}),
 * клетка с маркером — проходимый пол. Высота стен {@value #WALL_HEIGHT}, потолка нет.
 */
public final class AsciiHall implements TrialHall {

    public static final int WALL_HEIGHT = 6;
    /** Через сколько клеток ставить невидимый свет. */
    private static final int LIGHT_STEP = 4;
    /** Шаг комнат в планах: на пересечениях стен встают колонны. */
    private static final int ROOM = 9;

    private final String id;
    private final String[] rows;
    private final Map<Character, String> legend;
    private final float spawnYaw;
    private final HallStyle style;

    public AsciiHall(String id, float spawnYaw, Map<Character, String> legend, HallStyle style, String... rows) {
        this.id = id;
        this.rows = rows;
        this.spawnYaw = spawnYaw;
        this.style = style;
        Map<Character, String> full = new HashMap<>(legend);
        full.put('S', HallMarkers.SPAWN);
        full.put('L', HallMarkers.TORCH);
        full.put('R', HallMarkers.RUNE);
        full.put('E', HallMarkers.EXIT);
        this.legend = Collections.unmodifiableMap(full);
    }

    @Override
    public String id() {
        return id;
    }

    public int width() {
        int w = 0;
        for (String row : rows) w = Math.max(w, row.length());
        return w;
    }

    public int depth() {
        return rows.length;
    }

    /** Символ плана в клетке или пробел за пределами. */
    public char at(int x, int z) {
        if (z < 0 || z >= rows.length || x < 0 || x >= rows[z].length()) return ' ';
        return rows[z].charAt(x);
    }

    /** Проходима ли клетка плана (двери считаются открытыми). */
    public boolean walkable(int x, int z) {
        char c = at(x, z);
        return c != ' ' && c != '#' && c != 'R';
    }

    /** Имя маркера для символа или {@code null}. */
    public String markerOf(char c) {
        return legend.get(c);
    }

    // ==================== РАЗБОР ====================

    /** Маркеры в локальных координатах: пол на y = 0, ноги на y = 1. */
    public HallLayout parse() {
        Map<String, List<BlockPos>> markers = new LinkedHashMap<>();
        BlockPos spawn = null;
        for (int z = 0; z < rows.length; z++) {
            String row = rows[z];
            for (int x = 0; x < row.length(); x++) {
                String kind = legend.get(row.charAt(x));
                if (kind == null) continue;
                BlockPos pos = new BlockPos(x, 1, z);
                markers.computeIfAbsent(kind, k -> new ArrayList<>()).add(pos);
                if (kind.equals(HallMarkers.SPAWN)) spawn = pos;
            }
        }
        if (spawn == null) {
            throw new IllegalStateException("В плане зала " + id + " нет точки появления 'S'");
        }
        return new HallLayout(spawn, spawnYaw, markers, style);
    }

    // ==================== ПОСТРОЙКА ====================

    @Override
    public HallLayout place(ServerLevel level, BlockPos origin) {
        HallLayout local = parse();
        clear(level, origin);

        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < rows.length; z++) {
            for (int x = 0; x < rows[z].length(); x++) {
                char c = rows[z].charAt(x);
                if (c == ' ') continue;

                set(level, pos.set(origin.getX() + x, origin.getY() - 1, origin.getZ() + z), style.foundation());
                if (c == '#') {
                    // Угол комнаты — колонна с кристаллом выше стены
                    boolean pillar = x % ROOM == 0 && z % ROOM == 0;
                    for (int y = 0; y <= (pillar ? WALL_HEIGHT + 2 : WALL_HEIGHT); y++) {
                        set(level, pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), style.wall(x, y, z, pillar));
                    }
                    continue;
                }
                set(level, pos.set(origin.getX() + x, origin.getY(), origin.getZ() + z), floorFor(markerOf(c), x, z));
                for (int y = 1; y <= WALL_HEIGHT; y++) {
                    set(level, pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), air);
                }
                String kind = markerOf(c);
                if (kind != null && (kind.startsWith(HallMarkers.DOOR) || kind.startsWith(HallMarkers.TIMED_DOOR))) {
                    // Над дверью — глухая перемычка
                    for (int y = HallStyle.DOOR_HEIGHT + 1; y <= WALL_HEIGHT; y++) {
                        set(level, pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), style.wall(x, y, z, false));
                    }
                } else if (x % LIGHT_STEP == 2 && z % LIGHT_STEP == 2) {
                    set(level, pos.set(origin.getX() + x, origin.getY() + 4, origin.getZ() + z), style.light());
                }
            }
        }

        HallLayout world = local.offset(origin);
        for (BlockPos rune : world.markers(HallMarkers.RUNE)) {
            style.buildRuneBase(level, rune);
        }
        world.resetState(level, 0);
        if (id.startsWith("generated/")) style.scenery(level, origin, width(), depth());
        return world;
    }

    private BlockState floorFor(String kind, int x, int z) {
        if (kind == null) return style.floor(x, z);
        return switch (HallMarkers.prefix(kind)) {
            case HallMarkers.TRAINING_END -> style.trainingFloor();
            case HallMarkers.TRAP -> style.trapFloor();
            case HallMarkers.RECORD -> style.recordFloor();
            case HallMarkers.EXIT -> style.exitFloor();
            case HallMarkers.TORCH_GATE -> style.torchGateFloor();
            default -> style.floor(x, z);
        };
    }

    /** Убрать прошлую постройку (и всё, что в ней осталось). */
    private void clear(ServerLevel level, BlockPos origin) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int w = width();
        for (int x = -1; x <= w; x++) {
            for (int z = -1; z <= rows.length; z++) {
                for (int y = -2; y <= WALL_HEIGHT + 3; y++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(pos).isAir()) set(level, pos, air);
                }
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, HallStyle.FLAGS);
    }
}
