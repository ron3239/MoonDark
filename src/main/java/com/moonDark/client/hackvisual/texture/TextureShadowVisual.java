package com.moonDark.client.hackvisual.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.client.hackvisual.TeeConsumer;
import com.moonDark.MoonDark;
import com.moonDark.client.hackvisual.HackVisual;
import com.moonDark.client.hackvisual.HackVisuals;
import com.moonDark.client.hackvisual.RenderTypeInfo;
import com.moonDark.client.hackvisual.ShadowPass;
import com.moonDark.client.hackvisual.ShadowRenderTypes;
import com.moonDark.client.hackvisual.VertexRecorder;
import com.moonDark.client.hackvisual.VisualTestHarness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Вариант А — гибрид с генерацией текстур.
 * <ol>
 *     <li>Для каждой текстуры модели один раз генерируется теневая версия и маска свечения
 *     ({@link ShadowTextureFactory}); модель рисуется теневой текстурой вместо оригинала.</li>
 *     <li>Маска рисуется поверх той же геометрии как {@code eyes} — без освещения, со свечением.</li>
 *     <li>Если текстуру обработать нельзя (атлас предметов, особая текстура мода), оригинал
 *     рисуется как есть, а сверху — тёмно-фиолетовый слой (запасной Render Layer).</li>
 * </ol>
 * Кэш сбрасывается при перезагрузке ресурсов (F3+T, смена ресурспака).
 */
public final class TextureShadowVisual implements HackVisual, VisualTestHarness.HackVisualStats {

    private static final int FULL_BRIGHT = LightTexture.FULL_BRIGHT;
    /** Запасной слой: цвет и непрозрачность тени поверх оригинала. */
    private static final int FALLBACK_TINT = (200 << 24) | (28 << 16) | (10 << 8) | 46;

    /**
     * Обработанная текстура. {@code glowCoverage} — суммы по префиксам маски (summed-area table):
     * по ней за O(1) видно, есть ли свечение на участке UV грани, и пустые грани не записываются.
     */
    private record Entry(@Nullable ResourceLocation shadow, @Nullable ResourceLocation mask,
                         @Nullable int[] glowCoverage, int maskW, int maskH) {
        static final Entry FAILED = new Entry(null, null, null, 0, 0);

        boolean ok() {
            return shadow != null;
        }

        /** Есть ли светящиеся пиксели маски в прямоугольнике UV. */
        boolean glowsIn(float minU, float minV, float maxU, float maxV) {
            if (glowCoverage == null) return true;
            int x0 = clamp((int) Math.floor(minU * maskW), maskW - 1);
            int y0 = clamp((int) Math.floor(minV * maskH), maskH - 1);
            int x1 = clamp((int) Math.ceil(maxU * maskW) - 1, maskW - 1);
            int y1 = clamp((int) Math.ceil(maxV * maskH) - 1, maskH - 1);
            if (x1 < x0) x1 = x0;
            if (y1 < y0) y1 = y0;
            int w = maskW + 1;
            int sum = glowCoverage[(y1 + 1) * w + x1 + 1] - glowCoverage[y0 * w + x1 + 1]
                    - glowCoverage[(y1 + 1) * w + x0] + glowCoverage[y0 * w + x0];
            return sum > 0;
        }

        private static int clamp(int v, int max) {
            return v < 0 ? 0 : Math.min(v, max);
        }
    }

    private final Map<ResourceLocation, Entry> cache = new HashMap<>();
    private final List<ResourceLocation> registered = new ArrayList<>();

    // Статистика для отчёта
    private int processed;
    private int failed;
    private int manual;
    private long totalNanos;
    private long maxNanos;
    private String slowest = "";
    private final Set<String> failedTextures = new TreeSet<>();
    private final Set<String> atlasTinted = new TreeSet<>();
    /** Типы отрисовки, которые вариант не трогал (тени, надписи, особые типы модов). */
    private final Set<String> passedThrough = new TreeSet<>();

    @Override
    public String id() {
        return "variant_a_texture";
    }

    @Override
    public MultiBufferSource wrap(Entity entity, MultiBufferSource buffers) {
        return new Pass(buffers);
    }

    @Override
    public void onResourceReload() {
        Minecraft mc = Minecraft.getInstance();
        for (ResourceLocation id : registered) {
            mc.getTextureManager().release(id);
        }
        registered.clear();
        cache.clear();
    }

    // ==================== ТЕКСТУРЫ ====================

    private Entry entry(ResourceLocation texture, boolean emissive) {
        Entry e = cache.get(texture);
        if (e == null) {
            e = build(texture, emissive);
            cache.put(texture, e);
        }
        return e;
    }

    private Entry build(ResourceLocation texture, boolean emissive) {
        if (RenderTypeInfo.isAtlas(texture)) {
            failedTextures.add(texture + " (атлас)");
            failed++;
            return Entry.FAILED;
        }
        ShadowTextureFactory.Result result;
        try {
            result = ShadowTextureFactory.create(texture, emissive);
        } catch (RuntimeException ex) {
            MoonDark.LOGGER.warn("Тень: ошибка обработки {}", texture, ex);
            result = null;
        }
        if (result == null) {
            failedTextures.add(texture.toString());
            failed++;
            return Entry.FAILED;
        }
        processed++;
        if (result.source().startsWith("manual")) manual++;
        totalNanos += result.nanos();
        if (result.nanos() > maxNanos) {
            maxNanos = result.nanos();
            slowest = texture + " " + result.shadow().getWidth() + "x" + result.shadow().getHeight();
        }

        Minecraft mc = Minecraft.getInstance();
        String base = "shadow_gen/" + texture.getNamespace() + "/" + texture.getPath();
        ResourceLocation shadowId = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, base);
        mc.getTextureManager().register(shadowId, new DynamicTexture(result.shadow()));
        registered.add(shadowId);

        ResourceLocation maskId = null;
        int[] coverage = null;
        int mw = 0;
        int mh = 0;
        NativeImage mask = result.mask();
        if (mask != null && ShadowTextureFactory.hasGlow(mask)) {
            mw = mask.getWidth();
            mh = mask.getHeight();
            coverage = new int[(mw + 1) * (mh + 1)];
            for (int y = 0; y < mh; y++) {
                for (int x = 0; x < mw; x++) {
                    int glowing = (mask.getPixelRGBA(x, y) & 0xFFFFFF) != 0 ? 1 : 0;
                    coverage[(y + 1) * (mw + 1) + x + 1] = glowing + coverage[y * (mw + 1) + x + 1]
                            + coverage[(y + 1) * (mw + 1) + x] - coverage[y * (mw + 1) + x];
                }
            }
            maskId = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, base.replace(".png", "_mask.png"));
            mc.getTextureManager().register(maskId, new DynamicTexture(mask));
            registered.add(maskId);
        } else if (mask != null) {
            mask.close();
        }
        return new Entry(shadowId, maskId, coverage, mw, mh);
    }

    /** Тот же тип отрисовки, но с теневой текстурой. */
    private static RenderType remap(RenderType type, ResourceLocation texture) {
        return switch (RenderTypeInfo.name(type)) {
            case "armor_cutout_no_cull" -> RenderType.armorCutoutNoCull(texture);
            case "entity_solid" -> RenderType.entitySolid(texture);
            case "entity_cutout" -> RenderType.entityCutout(texture);
            case "entity_cutout_no_cull_z_offset" -> RenderType.entityCutoutNoCullZOffset(texture);
            case "entity_smooth_cutout" -> RenderType.entitySmoothCutout(texture);
            case "entity_translucent" -> RenderType.entityTranslucent(texture);
            case "entity_translucent_cull" -> RenderType.entityTranslucentCull(texture);
            case "entity_translucent_emissive" -> RenderType.entityTranslucentEmissive(texture);
            case "entity_decal" -> RenderType.entityDecal(texture);
            case "entity_no_outline" -> RenderType.entityNoOutline(texture);
            case "item_entity_translucent_cull" -> RenderType.itemEntityTranslucentCull(texture);
            case "eyes" -> RenderType.eyes(texture);
            default -> RenderType.entityCutoutNoCull(texture);
        };
    }

    // ==================== ПРОХОД ====================

    private final class Pass implements ShadowPass {
        private final MultiBufferSource buffers;
        /** Слой свечения (маска, сдвиг брони) → вершины, на которые его наложить. */
        private final Map<RenderType, VertexRecorder> glow = new LinkedHashMap<>(4);
        /** Запасной слой для необработанной текстуры → вершины. */
        private final Map<RenderType, VertexRecorder> fallback = new LinkedHashMap<>(2);

        Pass(MultiBufferSource buffers) {
            this.buffers = buffers;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            if (!RenderTypeInfo.isModelLayer(type)) {
                passedThrough.add(RenderTypeInfo.name(type));
                return buffers.getBuffer(type);
            }
            Optional<ResourceLocation> texture = RenderTypeInfo.texture(type);
            if (texture.isEmpty()) {
                passedThrough.add(RenderTypeInfo.name(type) + " (без текстуры)");
                return buffers.getBuffer(type);
            }

            // Атлас предметов: перекрашивать весь атлас нельзя, а слой поверх не ляжет —
            // предметы сбрасываются фиксированным буфером после всех сущностей.
            // Поэтому затемняем прямо цвет вершин.
            if (RenderTypeInfo.isAtlas(texture.get())) {
                atlasTinted.add(texture.get().toString());
                return new TintConsumer(buffers.getBuffer(type));
            }
            Entry e = entry(texture.get(), RenderTypeInfo.isEmissive(type));
            if (!e.ok()) {
                VertexRecorder rec = fallback.computeIfAbsent(
                        ShadowRenderTypes.veil(texture.get(), RenderTypeInfo.isLayered(type)), k -> VertexRecorder.obtain());
                return new TeeConsumer(buffers.getBuffer(type), rec);
            }
            VertexConsumer base = buffers.getBuffer(remap(type, e.shadow()));
            if (e.mask() == null) return base;
            VertexRecorder rec = glow.computeIfAbsent(ShadowRenderTypes.glow(e.mask(), RenderTypeInfo.isLayered(type)),
                    k -> VertexRecorder.obtain().filter(e::glowsIn));
            return new TeeConsumer(base, rec);
        }

        @Override
        public void finish() {
            glow.forEach((layer, rec) -> {
                HackVisuals.emit(buffers, layer, rec, VertexRecorder.ColorMap.KEEP, FULL_BRIGHT);
                VertexRecorder.recycle(rec);
            });
            // Запасной слой сразу, а не в общем пакете: предметы рисуются полупрозрачными типами,
            // которые ванилла сбрасывает после общего пакета, и предмет лёг бы поверх слоя
            fallback.forEach((layer, rec) -> {
                rec.replay(buffers.getBuffer(layer), argb -> FALLBACK_TINT, -1);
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
            int r = ((argb >> 16) & 0xFF) * 70 / 255;
            int g = ((argb >> 8) & 0xFF) * 34 / 255;
            int b = (argb & 0xFF) * 110 / 255;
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
        return String.format(Locale.ROOT,
                "textures.processed=%d%ntextures.manual=%d%ntextures.fallback=%d%ntextures.total_ms=%.2f%n"
                        + "textures.avg_ms=%.3f%ntextures.max_ms=%.2f (%s)%ntextures.fallback_list=%s%n"
                        + "render_types.passed_through=%s%ntextures.atlas_tinted=%s",
                processed, manual, failed, totalNanos / 1e6, processed == 0 ? 0 : totalNanos / 1e6 / processed,
                maxNanos / 1e6, slowest, failedTextures, passedThrough, atlasTinted);
    }
}
