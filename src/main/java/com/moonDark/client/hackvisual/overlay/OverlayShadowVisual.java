package com.moonDark.client.hackvisual.overlay;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.client.hackvisual.HackVisual;
import com.moonDark.client.hackvisual.HackVisuals;
import com.moonDark.client.hackvisual.RenderTypeInfo;
import com.moonDark.client.hackvisual.ShadowPass;
import com.moonDark.client.hackvisual.ShadowRenderTypes;
import com.moonDark.client.hackvisual.TeeConsumer;
import com.moonDark.client.hackvisual.VertexRecorder;
import com.moonDark.client.hackvisual.VisualTestHarness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;

import java.io.InputStream;
import java.util.*;

/**
 * Вариант Б — наложение дополнительного слоя. Оригинальная текстура не меняется.
 * <p>
 * Модель рисуется как обычно, затем её геометрия повторяется ещё тремя слоями:
 * <ol>
 *     <li><b>вуаль</b> — та же оригинальная текстура, умноженная на тёмно-фиолетовый цвет,
 *     полупрозрачно: оттенки и рисунок оригинала проступают, прозрачные вырезы сохраняются;</li>
 *     <li><b>трещины</b> — процедурный рисунок в пространстве UV, светится (без освещения);</li>
 *     <li><b>свечение</b> — оригинальная текстура, слабо добавленная фиолетовым светом.</li>
 * </ol>
 * Глаза отдельно не ищутся: вариант не разбирает пиксели оригинала.
 */
public final class OverlayShadowVisual implements HackVisual, VisualTestHarness.HackVisualStats {

    private static final int FULL_BRIGHT = LightTexture.FULL_BRIGHT;
    /** Вуаль: ARGB-множитель оригинальной текстуры. */
    private static final int VEIL_R = 70, VEIL_G = 20, VEIL_B = 120, VEIL_A = 180;
    /** Свечение: насколько сильно оригинал «подсвечивается» фиолетовым. */
    private static final int GLOW = 0xFF000000 | (34 << 16) | (8 << 8) | 60;
    /** Цвет трещин в текстуре трещин. */
    private static final int[] CRACK = {165, 70, 245};

    /** Размер текстуры → текстура трещин того же размера (рисунок ложится на пиксели оригинала). */
    /** Текстура трещин и таблица сумм (summed-area table) её светящихся пикселей. */
    private record Cracks(ResourceLocation id, int[] coverage, int w, int h) {
        boolean glowsIn(float minU, float minV, float maxU, float maxV) {
            int x0 = clamp((int) Math.floor(minU * w), w - 1);
            int y0 = clamp((int) Math.floor(minV * h), h - 1);
            int x1 = Math.max(x0, clamp((int) Math.ceil(maxU * w) - 1, w - 1));
            int y1 = Math.max(y0, clamp((int) Math.ceil(maxV * h) - 1, h - 1));
            int s = w + 1;
            return coverage[(y1 + 1) * s + x1 + 1] - coverage[y0 * s + x1 + 1]
                    - coverage[(y1 + 1) * s + x0] + coverage[y0 * s + x0] > 0;
        }

        private static int clamp(int v, int max) {
            return v < 0 ? 0 : Math.min(v, max);
        }
    }

    private final Map<Long, Cracks> cracks = new HashMap<>();
    private final Map<ResourceLocation, long[]> sizes = new HashMap<>();
    private final List<ResourceLocation> registered = new ArrayList<>();
    private long setupNanos;
    private int texturesSeen;

    @Override
    public String id() {
        return "variant_b_overlay";
    }

    @Override
    public MultiBufferSource wrap(Entity entity, MultiBufferSource buffers) {
        return new Pass(buffers);
    }

    @Override
    public void onResourceReload() {
        for (ResourceLocation id : registered) {
            Minecraft.getInstance().getTextureManager().release(id);
        }
        registered.clear();
        cracks.clear();
        sizes.clear();
    }

    // ==================== ТРЕЩИНЫ ====================

    /** Размер оригинальной текстуры (только заголовок картинки, пиксели не разбираются). */
    private long size(ResourceLocation texture) {
        long[] cached = sizes.get(texture);
        if (cached != null) return cached[0];
        long start = System.nanoTime();
        long packed = 64L << 32 | 64L;
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open(); NativeImage img = NativeImage.read(in)) {
                packed = ((long) img.getWidth() << 32) | img.getHeight();
            } catch (Exception ignored) {
                // запасной размер 64×64
            }
        }
        sizes.put(texture, new long[]{packed});
        texturesSeen++;
        setupNanos += System.nanoTime() - start;
        return packed;
    }

    private Cracks cracksFor(ResourceLocation texture) {
        long size = size(texture);
        return cracks.computeIfAbsent(size, s -> {
            long start = System.nanoTime();
            int w = (int) (s >>> 32);
            int h = (int) (s & 0xFFFFFFFFL);
            NativeImage img = new NativeImage(w, h, true);
            img.fillRect(0, 0, w, h, 0xFF000000);
            Random random = new Random(w * 31L + h);
            int count = Math.max(2, w * h / 260);
            for (int c = 0; c < count; c++) {
                int x = random.nextInt(w);
                int y = random.nextInt(h);
                int length = 3 + random.nextInt(Math.max(2, Math.min(w, h) / 8));
                int dx = random.nextBoolean() ? 1 : -1;
                int dy = random.nextBoolean() ? 1 : -1;
                for (int i = 0; i < length && x >= 0 && y >= 0 && x < w && y < h; i++) {
                    float fade = 1F - i / (float) (length + 1) * 0.6F;
                    img.setPixelRGBA(x, y, 0xFF000000 | ((int) (CRACK[2] * fade) << 16)
                            | ((int) (CRACK[1] * fade) << 8) | (int) (CRACK[0] * fade));
                    if (random.nextInt(3) == 0) {
                        if (random.nextBoolean()) x += dx;
                        else y += dy;
                    } else {
                        x += dx;
                        y += dy;
                    }
                    if (random.nextInt(5) == 0) dx = -dx;
                }
            }
            int[] coverage = new int[(w + 1) * (h + 1)];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int lit = (img.getPixelRGBA(x, y) & 0xFFFFFF) != 0 ? 1 : 0;
                    coverage[(y + 1) * (w + 1) + x + 1] = lit + coverage[y * (w + 1) + x + 1]
                            + coverage[(y + 1) * (w + 1) + x] - coverage[y * (w + 1) + x];
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "shadow_overlay/cracks_" + w + "x" + h);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            registered.add(id);
            setupNanos += System.nanoTime() - start;
            return new Cracks(id, coverage, w, h);
        });
    }

    // ==================== ПРОХОД ====================

    private final class Pass implements ShadowPass {
        private final MultiBufferSource buffers;
        /** Текстура и сдвиг (броня) → вершины; сдвиг нужен, чтобы слои легли на броню. */
        private record Key(ResourceLocation texture, boolean layered) {
        }

        private final Map<Key, VertexRecorder> layers = new LinkedHashMap<>(4);
        /** Отдельная запись для трещин: в неё попадают только грани, где есть трещины. */
        private final Map<Key, VertexRecorder> crackLayers = new LinkedHashMap<>(4);

        Pass(MultiBufferSource buffers) {
            this.buffers = buffers;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            VertexConsumer original = buffers.getBuffer(type);
            // Свечение оригинала (глаза паука и т.п.) уже светится — вуаль на него не кладём
            if (!RenderTypeInfo.isModelLayer(type) || RenderTypeInfo.isEmissive(type)) return original;
            Optional<ResourceLocation> texture = RenderTypeInfo.texture(type);
            if (texture.isEmpty()) return original;
            // Предметы из атласа сбрасываются фиксированным буфером после всех сущностей,
            // слой поверх них не ляжет — затемняем цвет вершин (как в варианте А)
            if (RenderTypeInfo.isAtlas(texture.get())) return new TintConsumer(original);
            Key key = new Key(texture.get(), RenderTypeInfo.isLayered(type));
            VertexRecorder rec = layers.computeIfAbsent(key, k -> VertexRecorder.obtain());
            Cracks c = cracksFor(texture.get());
            VertexRecorder crackRec = crackLayers.computeIfAbsent(key, k -> VertexRecorder.obtain().filter(c::glowsIn));
            return new TeeConsumer(new TeeConsumer(original, rec), crackRec);
        }

        @Override
        public void finish() {
            layers.forEach((key, rec) -> {
                ResourceLocation texture = key.texture();
                boolean layered = key.layered();
                // 1. Вуаль: оригинал × тёмно-фиолетовый, альфа оригинала сохраняется
                HackVisuals.emit(buffers, ShadowRenderTypes.veil(texture, layered), rec, argb -> {
                    int a = (argb >>> 24) * VEIL_A / 255;
                    int r = ((argb >> 16) & 0xFF) * VEIL_R / 255;
                    int g = ((argb >> 8) & 0xFF) * VEIL_G / 255;
                    int b = (argb & 0xFF) * VEIL_B / 255;
                    return (a << 24) | (r << 16) | (g << 8) | b;
                }, -1);
                // 2. Свечение: оригинал, добавленный слабым фиолетовым светом
                HackVisuals.emit(buffers, ShadowRenderTypes.glow(texture, layered), rec, argb -> GLOW, FULL_BRIGHT);
                VertexRecorder.recycle(rec);
            });
            // 3. Трещины — только грани, где они есть
            crackLayers.forEach((key, rec) -> {
                HackVisuals.emit(buffers, ShadowRenderTypes.glow(cracksFor(key.texture()).id(), key.layered()), rec,
                        VertexRecorder.ColorMap.KEEP, FULL_BRIGHT);
                VertexRecorder.recycle(rec);
            });
        }
    }

    /** Затемняет цвет вершин в тёмно-фиолетовый (для предметов из атласа). */
    private static final class TintConsumer implements VertexConsumer {
        private final VertexConsumer delegate;

        TintConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        private static int tint(int argb) {
            int r = ((argb >> 16) & 0xFF) * 110 / 255;
            int g = ((argb >> 8) & 0xFF) * 60 / 255;
            int b = (argb & 0xFF) * 150 / 255;
            return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
            delegate.addVertex(x, y, z, tint(color), u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            int c = tint((a << 24) | (r << 16) | (g << 8) | b);
            delegate.setColor((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    // ==================== ОТЧЁТ ====================

    @Override
    public String stats() {
        return String.format(Locale.ROOT, "overlay.textures_seen=%d%noverlay.crack_textures=%d%noverlay.setup_ms=%.2f",
                texturesSeen, cracks.size(), setupNanos / 1e6);
    }
}
