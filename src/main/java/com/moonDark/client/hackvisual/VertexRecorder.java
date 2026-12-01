package com.moonDark.client.hackvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Arrays;

/**
 * Запоминает вершины, которые рендерер отдаёт в буфер, чтобы потом нарисовать
 * ту же геометрию ещё раз другим {@code RenderType} (слой свечения, вуаль).
 * <p>
 * Вершины приходят уже преобразованными (поза модели применена), поэтому повтор
 * точно ложится на оригинал — с теми же анимациями и UV.
 * <p>
 * Зачем запись, а не два буфера сразу: обычные entity-буферы в {@code BufferSource}
 * общие, и запрос второго закрывает первый. Повтор после {@code EntityRenderer.render}
 * этого не нарушает.
 */
public final class VertexRecorder implements VertexConsumer {

    /** На вершину: x y z, nx ny nz, u v (float); color, overlay, light (int). */
    private static final int F = 8;
    private static final int I = 3;

    private float[] floats = new float[F * 256];
    private int[] ints = new int[I * 256];
    private int count = -1;

    // Пул: рендер идёт в одном потоке, а записи нужны на время одного моба
    private static final java.util.ArrayDeque<VertexRecorder> POOL = new java.util.ArrayDeque<>();

    /** Взять пустую запись из пула. */
    public static VertexRecorder obtain() {
        VertexRecorder r = POOL.poll();
        if (r == null) r = new VertexRecorder();
        r.clear();
        return r;
    }

    /** Вернуть запись в пул после повтора. */
    public static void recycle(VertexRecorder recorder) {
        if (POOL.size() < 64) POOL.push(recorder);
    }

    public int size() {
        return count + 1;
    }

    public boolean isEmpty() {
        return count < 0;
    }

    public void clear() {
        count = -1;
        checked = 0;
        filter = null;
    }

    // ==================== ФИЛЬТР ГРАНЕЙ ====================

    /** Оставить ли грань с такими границами UV (например, есть ли на этом участке свечение). */
    @FunctionalInterface
    public interface QuadFilter {
        boolean keep(float minU, float minV, float maxU, float maxV);
    }

    private QuadFilter filter;
    /** Сколько вершин уже проверено фильтром. */
    private int checked;

    /** Отбрасывать грани, которые фильтр не пропускает (проверка при записи, до копирования). */
    public VertexRecorder filter(QuadFilter filter) {
        this.filter = filter;
        return this;
    }

    /** Проверить законченные, но ещё не проверенные грани (модели отдают вершины четвёрками). */
    private void checkQuads() {
        if (filter == null) return;
        int n = count + 1;
        while (checked + 4 <= n) {
            int first = checked;
            float minU = Float.MAX_VALUE, minV = Float.MAX_VALUE, maxU = -Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
            for (int k = first; k < first + 4; k++) {
                float u = floats[k * F + 6];
                float v = floats[k * F + 7];
                minU = Math.min(minU, u);
                maxU = Math.max(maxU, u);
                minV = Math.min(minV, v);
                maxV = Math.max(maxV, v);
            }
            if (filter.keep(minU, minV, maxU, maxV)) {
                checked += 4;
            } else {
                // Грань не нужна: сдвигаем хвост (обычно его нет — проверяем сразу)
                int tail = n - (first + 4);
                if (tail > 0) {
                    System.arraycopy(floats, (first + 4) * F, floats, first * F, tail * F);
                    System.arraycopy(ints, (first + 4) * I, ints, first * I, tail * I);
                }
                count -= 4;
                n -= 4;
            }
        }
    }

    /** Быстрый путь: вся вершина одним вызовом. */
    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        addVertex(x, y, z);
        int f = count * F;
        floats[f + 3] = nx;
        floats[f + 4] = ny;
        floats[f + 5] = nz;
        floats[f + 6] = u;
        floats[f + 7] = v;
        int i = count * I;
        ints[i] = color;
        ints[i + 1] = overlay;
        ints[i + 2] = light;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if (filter != null && (count + 1) % 4 == 0 && count >= 0) checkQuads();
        count++;
        if ((count + 1) * F > floats.length) {
            floats = Arrays.copyOf(floats, floats.length * 2);
            ints = Arrays.copyOf(ints, ints.length * 2);
        }
        int f = count * F;
        floats[f] = x;
        floats[f + 1] = y;
        floats[f + 2] = z;
        int i = count * I;
        ints[i] = 0xFFFFFFFF;
        ints[i + 1] = 0;
        ints[i + 2] = 0xF000F0;
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        ints[count * I] = (a << 24) | (r << 16) | (g << 8) | b;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        int f = count * F;
        floats[f + 6] = u;
        floats[f + 7] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        ints[count * I + 1] = (v << 16) | (u & 0xFFFF);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        ints[count * I + 2] = (v << 16) | (u & 0xFFFF);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        int f = count * F;
        floats[f + 3] = x;
        floats[f + 4] = y;
        floats[f + 5] = z;
        return this;
    }

    /** Как перекрасить вершину при повторе: исходный ARGB → новый ARGB. */
    @FunctionalInterface
    public interface ColorMap {
        int apply(int argb);

        ColorMap KEEP = argb -> argb;
    }

    /**
     * Нарисовать записанное в {@code target}.
     *
     * @param color перекраска вершин
     * @param light свет: -1 — исходный, иначе фиксированный (например, полный для свечения)
     */
    public void replay(VertexConsumer target, ColorMap color, int light) {
        checkQuads();
        for (int v = 0; v <= count; v++) {
            int f = v * F;
            int i = v * I;
            int argb = color.apply(ints[i]);
            target.addVertex(floats[f], floats[f + 1], floats[f + 2],
                    argb, floats[f + 6], floats[f + 7], ints[i + 1], light < 0 ? ints[i + 2] : light,
                    floats[f + 3], floats[f + 4], floats[f + 5]);
        }
    }
}
