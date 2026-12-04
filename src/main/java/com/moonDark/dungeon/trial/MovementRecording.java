package com.moonDark.dungeon.trial;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * Запись движения игрока по тикам — общая для «Тени» и «Эха» (геймкарта: «Запись позиций общая»).
 * <ul>
 *     <li>«Тень» идёт по записи <b>по пройденному расстоянию</b>: {@link #positionAtDistance(double)};</li>
 *     <li>«Эхо» воспроизводит запись <b>по времени</b>: {@link #position(int)} для тика.</li>
 * </ul>
 * Хранится в массивах примитивов: за 10 минут погони набирается ~12 000 точек.
 */
public final class MovementRecording {

    private double[] xs = new double[256];
    private double[] ys = new double[256];
    private double[] zs = new double[256];
    private float[] yaws = new float[256];
    /** Длина пути от начала записи до точки i. */
    private double[] dist = new double[256];
    private int size;

    public void add(Vec3 pos, float yaw) {
        add(pos.x, pos.y, pos.z, yaw);
    }

    public void add(double x, double y, double z, float yaw) {
        if (size == xs.length) grow();
        double d = 0;
        if (size > 0) {
            int last = size - 1;
            double dx = x - xs[last];
            double dy = y - ys[last];
            double dz = z - zs[last];
            d = dist[last] + Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        xs[size] = x;
        ys[size] = y;
        zs[size] = z;
        yaws[size] = yaw;
        dist[size] = d;
        index(size, x, z);
        size++;
    }

    // ==================== ПЕРЕСЕЧЕНИЯ СЛЕДА ====================

    /** Индексы точек по клеткам 1×1 по горизонтали: быстро найти, где след проходит рядом. */
    private final java.util.HashMap<Long, int[]> cells = new java.util.HashMap<>();

    private static long cellKey(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private void index(int i, double x, double z) {
        long key = cellKey((int) Math.floor(x), (int) Math.floor(z));
        int[] list = cells.get(key);
        if (list == null) {
            list = new int[]{0, 0, 0, 0, 0};
        } else if (list[0] + 1 >= list.length) {
            list = Arrays.copyOf(list, list.length * 2);
        }
        list[++list[0]] = i;
        cells.put(key, list);
    }

    /**
     * Срез по петле: если след позже проходит рядом с точкой {@code pos} (игрок вернулся
     * сюда, пройдя круг), вернуть расстояние по следу до самой поздней такой точки.
     *
     * @param fromDistance где сейчас тень на следе
     * @param minAhead     насколько дальше по следу должна быть точка, чтобы считаться петлёй
     * @param radius       насколько близко по горизонтали
     * @return новое расстояние или -1, если петли нет
     */
    public double shortcut(Vec3 pos, double fromDistance, double minAhead, double radius) {
        int cx = (int) Math.floor(pos.x);
        int cz = (int) Math.floor(pos.z);
        int best = -1;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int[] list = cells.get(cellKey(cx + dx, cz + dz));
                if (list == null) continue;
                for (int k = 1; k <= list[0]; k++) {
                    int i = list[k];
                    if (i <= best || dist[i] < fromDistance + minAhead) continue;
                    double ddx = xs[i] - pos.x;
                    double ddz = zs[i] - pos.z;
                    if (ddx * ddx + ddz * ddz <= radius * radius && Math.abs(ys[i] - pos.y) < 1.0) best = i;
                }
            }
        }
        return best < 0 ? -1 : dist[best];
    }

    private void grow() {
        int n = xs.length * 2;
        xs = Arrays.copyOf(xs, n);
        ys = Arrays.copyOf(ys, n);
        zs = Arrays.copyOf(zs, n);
        yaws = Arrays.copyOf(yaws, n);
        dist = Arrays.copyOf(dist, n);
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /** Полная длина записанного пути, блоки. */
    public double length() {
        return size == 0 ? 0 : dist[size - 1];
    }

    // ==================== ПО ВРЕМЕНИ («Эхо») ====================

    /** Позиция в тик {@code tick} записи (за концом — последняя точка). */
    public Vec3 position(int tick) {
        int i = Mth.clamp(tick, 0, size - 1);
        return new Vec3(xs[i], ys[i], zs[i]);
    }

    public float yaw(int tick) {
        return yaws[Mth.clamp(tick, 0, size - 1)];
    }

    // ==================== ПО РАССТОЯНИЮ («Тень») ====================

    /** Точка на записанном пути, пройденном на {@code distance} блоков от начала. */
    public Vec3 positionAtDistance(double distance) {
        if (size == 0) return Vec3.ZERO;
        int i = segmentAt(distance);
        if (i >= size - 1) return position(size - 1);
        double segment = dist[i + 1] - dist[i];
        double t = segment <= 1e-9 ? 0 : Mth.clamp((distance - dist[i]) / segment, 0, 1);
        return new Vec3(
                Mth.lerp(t, xs[i], xs[i + 1]),
                Mth.lerp(t, ys[i], ys[i + 1]),
                Mth.lerp(t, zs[i], zs[i + 1]));
    }

    /** Направление взгляда в точке пути на расстоянии {@code distance}. */
    public float yawAtDistance(double distance) {
        if (size == 0) return 0;
        return yaws[Math.min(segmentAt(distance) + 1, size - 1)];
    }

    /** Индекс последней точки, до которой пройдено не больше {@code distance}. */
    private int segmentAt(double distance) {
        if (distance <= 0) return 0;
        int lo = 0;
        int hi = size - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (dist[mid] <= distance) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }
}
