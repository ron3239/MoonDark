package com.moonDark.client.hackvisual;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import javax.annotation.Nullable;

/**
 * Отдаёт вершины в буфер и (по желанию) в запись слоя, при необходимости перекрашивая их.
 * <ul>
 *     <li>Полная вершина {@link #addVertex(float, float, float, int, float, float, int, int, float, float, float)}
 *     передаётся одним вызовом: {@code BufferBuilder} пишет её быстрым путём.</li>
 *     <li><b>Сам переоткрывает буфер.</b> Рендереры вроде GeckoLib посреди модели запрашивают
 *     другой тип отрисовки, и общий буфер закрывается. Ванильный {@code BufferBuilder} они
 *     после этого обновляют сами ({@code checkAndRefreshBuffer}), а обёртку распознать не могут.
 *     Поэтому обёртка перед каждой вершиной проверяет буфер и при закрытии берёт новый.</li>
 * </ul>
 */
public final class TeeConsumer implements VertexConsumer {

    /** Перекраска вершины: ARGB → ARGB. */
    @FunctionalInterface
    public interface Tint {
        int apply(int argb);
    }

    private final MultiBufferSource source;
    private final RenderType type;
    @Nullable
    private final VertexRecorder recorder;
    @Nullable
    private final Tint tint;
    private VertexConsumer buffer;

    public TeeConsumer(MultiBufferSource source, RenderType type, @Nullable VertexRecorder recorder, @Nullable Tint tint) {
        this.source = source;
        this.type = type;
        this.recorder = recorder;
        this.tint = tint;
        this.buffer = source.getBuffer(type);
    }

    /** Буфер и запись слоя. */
    public static TeeConsumer recording(MultiBufferSource source, RenderType type, VertexRecorder recorder) {
        return new TeeConsumer(source, type, recorder, null);
    }

    /** Буфер с перекраской вершин (без записи). */
    public static TeeConsumer tinted(MultiBufferSource source, RenderType type, Tint tint) {
        return new TeeConsumer(source, type, null, tint);
    }

    private VertexConsumer buffer() {
        if (buffer instanceof BufferBuilder builder && !builder.building) {
            buffer = source.getBuffer(type);
        }
        return buffer;
    }

    private int color(int argb) {
        return tint == null ? argb : tint.apply(argb);
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        buffer().addVertex(x, y, z, color(color), u, v, overlay, light, nx, ny, nz);
        if (recorder != null) recorder.addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        buffer().addVertex(x, y, z);
        if (recorder != null) recorder.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        if (tint == null) {
            buffer.setColor(r, g, b, a);
        } else {
            int c = tint.apply((a << 24) | (r << 16) | (g << 8) | b);
            buffer.setColor((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
        }
        if (recorder != null) recorder.setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        buffer.setUv(u, v);
        if (recorder != null) recorder.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        buffer.setUv1(u, v);
        if (recorder != null) recorder.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        buffer.setUv2(u, v);
        if (recorder != null) recorder.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        buffer.setNormal(x, y, z);
        if (recorder != null) recorder.setNormal(x, y, z);
        return this;
    }
}
