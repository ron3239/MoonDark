package com.moonDark.dungeon.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.*;

/**
 * Описание построенного зала: где появляется игрок и где стоят маркеры
 * ({@link HallMarkers}). Это всё, что логика испытания знает о помещении.
 * <p>
 * Создаётся залом ({@link TrialHall}) в локальных координатах и сдвигается
 * в мир методом {@link #offset(BlockPos)}.
 */
public final class HallLayout {

    private final BlockPos spawn;
    private final float spawnYaw;
    private final Map<String, List<BlockPos>> markers;
    private final HallStyle style;

    public HallLayout(BlockPos spawn, float spawnYaw, Map<String, List<BlockPos>> markers, HallStyle style) {
        this.spawn = spawn;
        this.spawnYaw = spawnYaw;
        Map<String, List<BlockPos>> copy = new LinkedHashMap<>();
        markers.forEach((k, v) -> copy.put(k, List.copyOf(v)));
        this.markers = Collections.unmodifiableMap(copy);
        this.style = style;
    }

    public BlockPos spawn() { return spawn; }
    public float spawnYaw() { return spawnYaw; }
    public HallStyle style() { return style; }

    /** Все маркеры: имя → позиции. */
    public Map<String, List<BlockPos>> markers() { return markers; }

    /** Позиции маркера по полному имени ({@code "rune"}, {@code "door:a"}). */
    public List<BlockPos> markers(String kind) {
        return markers.getOrDefault(kind, List.of());
    }

    /** Все id связей с данным префиксом: {@code linkIds("plate:") → [a, c]}. */
    public Set<String> linkIds(String prefix) {
        Set<String> ids = new TreeSet<>();
        for (String kind : markers.keySet()) {
            if (kind.startsWith(prefix)) ids.add(kind.substring(prefix.length()));
        }
        return ids;
    }

    public HallLayout offset(BlockPos origin) {
        Map<String, List<BlockPos>> moved = new LinkedHashMap<>();
        markers.forEach((k, list) -> moved.put(k, list.stream().map(p -> p.offset(origin)).toList()));
        return new HallLayout(spawn.offset(origin), spawnYaw, moved, style);
    }

    // ==================== СОСТОЯНИЕ ====================

    /** Привести изменяемые элементы в начальное состояние: двери закрыты, плиты и руны не активны. */
    public void resetState(ServerLevel level, int torchesLit) {
        for (String kind : markers.keySet()) {
            String prefix = HallMarkers.prefix(kind);
            for (BlockPos pos : markers(kind)) {
                switch (prefix) {
                    case HallMarkers.DOOR -> style.setDoor(level, pos, false);
                    case HallMarkers.TIMED_DOOR -> style.setDoor(level, pos, true);
                    case HallMarkers.PLATE, HallMarkers.JAM, HallMarkers.SACRIFICE ->
                            style.setPlate(level, pos, HallStyle.PlateState.IDLE);
                    default -> {
                    }
                }
            }
        }
        for (BlockPos rune : markers(HallMarkers.RUNE)) {
            style.setRune(level, rune, false);
        }
        setTorches(level, torchesLit);
    }

    public void setDoor(ServerLevel level, String doorKind, boolean open) {
        for (BlockPos pos : markers(doorKind)) {
            style.setDoor(level, pos, open);
        }
    }

    public void setTorches(ServerLevel level, int lit) {
        List<BlockPos> torches = markers(HallMarkers.TORCH);
        for (int i = 0; i < torches.size(); i++) {
            style.setTorch(level, torches.get(i), i < lit);
        }
    }

    // ==================== ГЕОМЕТРИЯ ====================

    /** Стоит ли сущность с ногами в {@code feet} на клетке маркера (с запасом на прыжок). */
    public static boolean standsOn(BlockPos cell, double x, double y, double z) {
        return (int) Math.floor(x) == cell.getX()
                && (int) Math.floor(z) == cell.getZ()
                && y >= cell.getY() - 0.01 && y < cell.getY() + 1.5;
    }

    /** Стоит ли точка на любой клетке маркера. */
    public boolean standsOnAny(String kind, double x, double y, double z) {
        for (BlockPos cell : markers(kind)) {
            if (standsOn(cell, x, y, z)) return true;
        }
        return false;
    }
}
