package com.moonDark.client.hackvisual.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.moonDark.MoonDark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Вариант А: из оригинальной текстуры моба делает теневую версию и маску свечения.
 * <ul>
 *     <li><b>Теневая текстура:</b> яркость каждого пикселя (с подчёркнутыми локальными
 *     деталями) переводится в чёрно-фиолетовую палитру. Альфа и раскладка UV не меняются,
 *     поэтому текстура подходит к той же модели.</li>
 *     <li><b>Маска свечения:</b> мелкие контрастные пятна (глаза), насыщенные яркие пиксели
 *     (кристаллы, руны) и тонкие трещины.</li>
 *     <li><b>Ручная правка:</b> если в ресурсах есть {@code <ns>:textures/shadow/<путь>}
 *     или {@code <ns>:textures/shadow_mask/<путь>}, они заменяют сгенерированные.</li>
 * </ul>
 * Если текстуру прочитать нельзя (атлас, особый класс текстуры), возвращается {@code null},
 * и вариант рисует запасной слой поверх оригинала.
 */
public final class ShadowTextureFactory {

    /**
     * Палитра от тёмного к светлому: почти чёрный → глубокий фиолетовый → сиреневый.
     * Середина между первой версией варианта А и «больше чёрного» (правки 2, п. 1):
     * тень остаётся тёмной, но детали модели читаются.
     */
    private static final int[][] PALETTE = {
            {3, 2, 7},
            {12, 6, 22},
            {28, 12, 48},
            {48, 21, 82},
            {96, 50, 152}
    };
    /** Цвет свечения: глаза и трещины. */
    private static final int[] GLOW_EYES = {200, 110, 255};
    private static final int[] GLOW_CRACK = {150, 60, 230};
    private static final int[] GLOW_CRYSTAL = {175, 95, 255};

    /** Результат: теневая текстура, маска (может отсутствовать) и время обработки. */
    public record Result(NativeImage shadow, @Nullable NativeImage mask, long nanos, String source) {
    }

    private ShadowTextureFactory() {
    }

    // ==================== ЧТЕНИЕ ====================

    /** Прочитать пиксели оригинала: из ресурсов или из динамической текстуры. */
    @Nullable
    public static NativeImage readSource(ResourceLocation texture) {
        Minecraft mc = Minecraft.getInstance();
        Optional<Resource> resource = mc.getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open()) {
                return NativeImage.read(in);
            } catch (IOException e) {
                MoonDark.LOGGER.debug("Тень: не прочитать {}: {}", texture, e.toString());
                return null;
            }
        }
        AbstractTexture loaded = mc.getTextureManager().getTexture(texture, null);
        if (loaded instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
            NativeImage copy = new NativeImage(dynamic.getPixels().getWidth(), dynamic.getPixels().getHeight(), true);
            copy.copyFrom(dynamic.getPixels());
            return copy;
        }
        return null;
    }

    @Nullable
    private static NativeImage readOverride(ResourceManager manager, ResourceLocation texture, String folder) {
        String path = texture.getPath();
        if (!path.startsWith("textures/")) return null;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(texture.getNamespace(),
                "textures/" + folder + "/" + path.substring("textures/".length()));
        Optional<Resource> resource = manager.getResource(id);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open()) {
            return NativeImage.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    // ==================== ОБРАБОТКА ====================

    @Nullable
    /**
     * @param face  участок лица на текстуре (u0, v0, u1, v1 в долях) из головы модели или null —
     *              без поиска глаз
     * @param armor текстура брони: без свечения
     */
    public static Result create(ResourceLocation texture, boolean emissiveSource, @Nullable float[] face, boolean armor) {
        long start = System.nanoTime();
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        NativeImage manualShadow = readOverride(manager, texture, "shadow");
        NativeImage manualMask = readOverride(manager, texture, "shadow_mask");
        if (manualShadow != null) {
            return new Result(manualShadow, manualMask, System.nanoTime() - start, "manual");
        }

        NativeImage src = readSource(texture);
        if (src == null) return null;
        try {
            NativeImage shadow = emissiveSource ? recolorEmissive(src) : recolor(src);
            NativeImage mask = manualMask != null ? manualMask
                    : emissiveSource || armor ? null : buildMask(src, texture.toString().hashCode(), face);
            return new Result(shadow, mask, System.nanoTime() - start, manualMask != null ? "generated+mask" : "generated");
        } finally {
            src.close();
        }
    }

    /** Яркость 0…1 (перцептивная, по sRGB-значениям). */
    private static float luma(int abgr) {
        int r = abgr & 0xFF;
        int g = (abgr >> 8) & 0xFF;
        int b = (abgr >> 16) & 0xFF;
        return (0.2126F * r + 0.7152F * g + 0.0722F * b) / 255F;
    }

    private static float saturation(int abgr) {
        int r = abgr & 0xFF;
        int g = (abgr >> 8) & 0xFF;
        int b = (abgr >> 16) & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return max == 0 ? 0 : (max - min) / (float) max;
    }

    private static int alpha(int abgr) {
        return (abgr >>> 24) & 0xFF;
    }

    /** NativeImage хранит ABGR. */
    private static int abgr(int a, int r, int g, int b) {
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    /**
     * Перекраска: яркость с усиленными локальными деталями, растянутая на диапазон
     * этой текстуры (5…95 перцентиль), переводится в палитру. Альфа сохраняется.
     */
    static NativeImage recolor(NativeImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        float[] lum = new float[w * h];
        boolean[] opaque = new boolean[w * h];
        List<Float> values = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = src.getPixelRGBA(x, y);
                lum[y * w + x] = luma(p);
                opaque[y * w + x] = alpha(p) > 0;
                if (opaque[y * w + x]) values.add(lum[y * w + x]);
            }
        }
        float lo = 0;
        float hi = 1;
        if (values.size() > 8) {
            Collections.sort(values);
            lo = values.get((int) (values.size() * 0.05));
            hi = values.get((int) (values.size() * 0.95));
            if (hi - lo < 0.08F) {
                float mid = (hi + lo) / 2;
                lo = mid - 0.04F;
                hi = mid + 0.04F;
            }
        }

        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int p = src.getPixelRGBA(x, y);
                if (!opaque[i]) {
                    out.setPixelRGBA(x, y, 0);
                    continue;
                }
                // Нерезкая маска 3×3 по непрозрачным соседям: мелкие детали не тонут в темноте
                float sum = 0;
                int n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || !opaque[ny * w + nx]) continue;
                        sum += lum[ny * w + nx];
                        n++;
                    }
                }
                float local = n > 0 ? sum / n : lum[i];
                float detail = lum[i] + 0.8F * (lum[i] - local);
                float t = clamp((detail - lo) / (hi - lo));
                // Чёрного больше, чем фиолетового, но без провала в сплошной чёрный (было 1.15, затем 1.7)
                t = (float) Math.pow(t, 1.4);
                int[] c = palette(t);
                // Тёплые и насыщенные пятна чуть сохраняют свой оттенок (важные детали: глаза, нашивки)
                float sat = saturation(p);
                // Приглушённый оттенок оригинала: мобы узнаются (зомби чуть зеленоватый, пиглин тёплый)
                float keep = 0.07F + 0.06F * sat;
                float bright = Math.max(0.15F, t);
                int r = mix(c[0], (int) ((p & 0xFF) * 0.35F * bright), keep);
                int g = mix(c[1], (int) (((p >> 8) & 0xFF) * 0.35F * bright), keep);
                int b = mix(c[2], (int) (((p >> 16) & 0xFF) * 0.35F * bright), keep);
                out.setPixelRGBA(x, y, abgr(alpha(p), r, g, b));
            }
        }
        return out;
    }

    /** Свечение оригинала (глаза паука, эндермена): та же форма, фиолетовый цвет. */
    static NativeImage recolorEmissive(NativeImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = src.getPixelRGBA(x, y);
                float l = Math.max(luma(p), saturation(p) * 0.6F);
                out.setPixelRGBA(x, y, abgr(alpha(p),
                        (int) (GLOW_EYES[0] * l), (int) (GLOW_EYES[1] * l), (int) (GLOW_EYES[2] * l)));
            }
        }
        return out;
    }

    /**
     * Маска свечения: чёрный — не светится. Три источника:
     * <ol>
     *     <li>глаза — маленькие (до 6 пикселей) пятна, резко отличающиеся по яркости от окружения;</li>
     *     <li>кристаллы — насыщенные и яркие пиксели;</li>
     *     <li>трещины — тонкие ломаные линии по непрозрачным пикселям, рисунок зависит от текстуры.</li>
     * </ol>
     */
    static NativeImage buildMask(NativeImage src, int seed, @Nullable float[] face) {
        int w = src.getWidth();
        int h = src.getHeight();
        NativeImage mask = new NativeImage(w, h, true);
        mask.fillRect(0, 0, w, h, abgr(255, 0, 0, 0));
        boolean[] opaque = new boolean[w * h];
        float[] lum = new float[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = src.getPixelRGBA(x, y);
                opaque[y * w + x] = alpha(p) > 16;
                lum[y * w + x] = luma(p);
            }
        }
        if (face != null) markEyes(src, mask, opaque, lum, w, h, face);
        markCrystals(src, mask, opaque, lum, w, h);
        markCracks(mask, opaque, w, h, seed);
        return mask;
    }

    /**
     * Глаза — только на лице (передняя грань головы модели), в его верхних 65%:
     * пара симметричных маленьких пятен, резко отличающихся от лица по яркости.
     * Так не светятся рот, пятна крипера на теле и детали одежды.
     */
    private static void markEyes(NativeImage src, NativeImage mask, boolean[] opaque, float[] lum, int w, int h, float[] face) {
        int x0 = Math.max(0, (int) Math.floor(face[0] * w));
        int y0 = Math.max(0, (int) Math.floor(face[1] * h));
        int x1 = Math.min(w, (int) Math.ceil(face[2] * w));
        int y1 = Math.min(h, (int) Math.ceil(face[3] * h));
        if (x1 - x0 < 2 || y1 - y0 < 2) return;
        int yEyes = y0 + Math.max(1, (int) ((y1 - y0) * 0.65F));

        List<Float> faceLum = new ArrayList<>();
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) if (opaque[y * w + x]) faceLum.add(lum[y * w + x]);
        if (faceLum.size() < 8) return;
        Collections.sort(faceLum);
        float median = faceLum.get(faceLum.size() / 2);

        boolean[] distinct = new boolean[w * h];
        for (int y = y0; y < yEyes; y++) {
            for (int x = x0; x < x1; x++) {
                int i = y * w + x;
                distinct[i] = opaque[i] && Math.abs(lum[i] - median) > 0.22F;
            }
        }
        // Связные пятна
        List<List<Integer>> blobs = new ArrayList<>();
        boolean[] seen = new boolean[w * h];
        int maxBlob = Math.max(3, (x1 - x0) * (y1 - y0) / 12);
        for (int y = y0; y < yEyes; y++) {
            for (int x = x0; x < x1; x++) {
                int start = y * w + x;
                if (!distinct[start] || seen[start]) continue;
                List<Integer> blob = new ArrayList<>();
                ArrayDeque<Integer> queue = new ArrayDeque<>();
                queue.add(start);
                seen[start] = true;
                while (!queue.isEmpty()) {
                    int i = queue.poll();
                    blob.add(i);
                    int bx = i % w, by = i / w;
                    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : dirs) {
                        int nx = bx + d[0], ny = by + d[1];
                        if (nx < x0 || ny < y0 || nx >= x1 || ny >= yEyes) continue;
                        int j = ny * w + nx;
                        if (distinct[j] && !seen[j]) {
                            seen[j] = true;
                            queue.add(j);
                        }
                    }
                }
                if (blob.size() <= maxBlob) blobs.add(blob);
            }
        }
        // Самая симметричная пара относительно центра лица на одной высоте
        float cx = (x0 + x1) / 2F;
        List<Integer> best1 = null, best2 = null;
        float bestScore = Float.MAX_VALUE;
        for (int a = 0; a < blobs.size(); a++) {
            for (int b = a + 1; b < blobs.size(); b++) {
                float[] ca = centre(blobs.get(a), w);
                float[] cb = centre(blobs.get(b), w);
                if ((ca[0] - cx) * (cb[0] - cx) >= 0) continue; // по разные стороны от центра
                float score = Math.abs((ca[0] - cx) + (cb[0] - cx)) + Math.abs(ca[1] - cb[1]) * 2;
                if (score < bestScore) {
                    bestScore = score;
                    best1 = blobs.get(a);
                    best2 = blobs.get(b);
                }
            }
        }
        if (best1 == null || bestScore > (x1 - x0) * 0.35F) return;
        for (List<Integer> blob : List.of(best1, best2)) {
            for (int i : blob) mask.setPixelRGBA(i % w, i / w, abgr(255, GLOW_EYES[0], GLOW_EYES[1], GLOW_EYES[2]));
        }
    }

    private static float[] centre(List<Integer> blob, int w) {
        float sx = 0, sy = 0;
        for (int i : blob) {
            sx += i % w;
            sy += i / w;
        }
        return new float[]{sx / blob.size(), sy / blob.size()};
    }

    /**
     * Кристаллы и руны — насыщенные яркие пиксели, которые заметно отличаются от соседей.
     * Жёлто-оранжевые оттенки (золото, дерево, огонь) исключены: это металл и материалы, а не магия.
     */
    private static void markCrystals(NativeImage src, NativeImage mask, boolean[] opaque, float[] lum, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (!opaque[i]) continue;
                int p = src.getPixelRGBA(x, y);
                if (saturation(p) < 0.7F || lum[i] < 0.5F) continue;
                float hue = hue(p);
                if (hue >= 20 && hue <= 75) continue;
                float sum = 0;
                int n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if ((dx == 0 && dy == 0) || nx < 0 || ny < 0 || nx >= w || ny >= h || !opaque[ny * w + nx]) continue;
                        sum += lum[ny * w + nx];
                        n++;
                    }
                }
                if (n > 0 && lum[i] - sum / n > 0.15F) {
                    mask.setPixelRGBA(x, y, abgr(255, GLOW_CRYSTAL[0], GLOW_CRYSTAL[1], GLOW_CRYSTAL[2]));
                }
            }
        }
    }

    /** Оттенок 0…360°. */
    private static float hue(int abgr) {
        float r = (abgr & 0xFF) / 255F, g = ((abgr >> 8) & 0xFF) / 255F, b = ((abgr >> 16) & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float d = max - min;
        if (d < 1e-6) return 0;
        float hue;
        if (max == r) hue = ((g - b) / d) % 6;
        else if (max == g) hue = (b - r) / d + 2;
        else hue = (r - g) / d + 4;
        hue *= 60;
        return hue < 0 ? hue + 360 : hue;
    }

    /** Тонкие трещины по непрозрачным пикселям, ~1 на 450 пикселей. */
    private static void markCracks(NativeImage mask, boolean[] opaque, int w, int h, int seed) {
        Random random = new Random(seed);
        int opaqueCount = 0;
        for (boolean o : opaque) if (o) opaqueCount++;
        int cracks = Math.max(1, opaqueCount / 450);
        for (int c = 0; c < cracks; c++) {
            int x = random.nextInt(w);
            int y = random.nextInt(h);
            if (!opaque[y * w + x]) continue;
            int length = 3 + random.nextInt(Math.max(2, Math.min(w, h) / 8));
            int dx = random.nextBoolean() ? 1 : -1;
            int dy = random.nextBoolean() ? 1 : -1;
            for (int st = 0; st < length; st++) {
                if (x < 0 || y < 0 || x >= w || y >= h || !opaque[y * w + x]) break;
                float fade = 1F - st / (float) (length + 1) * 0.6F;
                if ((mask.getPixelRGBA(x, y) & 0xFFFFFF) == 0) {
                    mask.setPixelRGBA(x, y, abgr(255, (int) (GLOW_CRACK[0] * fade),
                            (int) (GLOW_CRACK[1] * fade), (int) (GLOW_CRACK[2] * fade)));
                }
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
    }

    /** Есть ли в маске хоть один светящийся пиксель. */
    public static boolean hasGlow(NativeImage mask) {
        for (int y = 0; y < mask.getHeight(); y++) {
            for (int x = 0; x < mask.getWidth(); x++) {
                if ((mask.getPixelRGBA(x, y) & 0xFFFFFF) != 0) return true;
            }
        }
        return false;
    }

    private static int[] palette(float t) {
        float pos = t * (PALETTE.length - 1);
        int i = Math.min(PALETTE.length - 2, (int) pos);
        float f = pos - i;
        return new int[]{
                mix(PALETTE[i][0], PALETTE[i + 1][0], f),
                mix(PALETTE[i][1], PALETTE[i + 1][1], f),
                mix(PALETTE[i][2], PALETTE[i + 1][2], f)};
    }

    private static int mix(int a, int b, float t) {
        return Math.round(a + (b - a) * t);
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }
}
