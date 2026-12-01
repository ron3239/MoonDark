package com.moonDark.client.hackvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Отдаёт вершины сразу в буфер и в запись слоя.
 * <p>
 * В отличие от ванильного {@code VertexMultiConsumer}, пропускает «полный» вызов
 * {@link #addVertex(float, float, float, int, float, float, int, int, float, float, float)}
 * целиком: {@code BufferBuilder} пишет такую вершину быстрым путём, а модели
 * (ModelPart, GeckoLib) отдают вершины именно так.
 */
public final class TeeConsumer implements VertexConsumer {

    private final VertexConsumer buffer;
    private final VertexRecorder recorder;

    public TeeConsumer(VertexConsumer buffer, VertexRecorder recorder) {
        this.buffer = buffer;
        this.recorder = recorder;
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        buffer.addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
        recorder.addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        buffer.addVertex(x, y, z);
        recorder.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        buffer.setColor(r, g, b, a);
        recorder.setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        buffer.setUv(u, v);
        recorder.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        buffer.setUv1(u, v);
        recorder.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        buffer.setUv2(u, v);
        recorder.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        buffer.setNormal(x, y, z);
        recorder.setNormal(x, y, z);
        return this;
    }
}
