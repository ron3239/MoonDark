package com.moonDark.client.hackvisual;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Типы отрисовки для слоёв взломанных мобов.
 * <p>
 * Ванильные {@code eyes} и {@code entity_translucent} сортируют грани при каждой
 * загрузке буфера — на сотне мобов это тысячи граней за кадр. Свечению порядок
 * не важен (сложение коммутативно), вуали почти не важен (лежит ровно на модели),
 * поэтому здесь те же состояния без сортировки.
 * <p>
 * Наследуется от {@link RenderType} только ради доступа к защищённым состояниям.
 */
public final class ShadowRenderTypes extends RenderType {

    private static final Map<ResourceLocation, RenderType> GLOW = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> VEIL = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> GLOW_LAYERED = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> VEIL_LAYERED = new HashMap<>();

    private ShadowRenderTypes() {
        super("moon_dark_dummy", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 0, false, false,
                () -> {
                }, () -> {
                });
    }

    /** Свечение: как {@code eyes} (без освещения, сложение цвета), без сортировки граней. */
    public static RenderType glow(ResourceLocation texture) {
        return glow(texture, false);
    }

    /**
     * @param layered исходный слой сдвинут к камере (броня, {@code *_z_offset}): слой поверх
     *                должен иметь тот же сдвиг, иначе он окажется «за» бронёй и не пройдёт тест глубины
     */
    public static RenderType glow(ResourceLocation texture, boolean layered) {
        return (layered ? GLOW_LAYERED : GLOW).computeIfAbsent(texture, t -> create("moon_dark_shadow_glow",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(layered ? VIEW_OFFSET_Z_LAYERING : NO_LAYERING)
                        .createCompositeState(false)));
    }

    /** Вуаль: как {@code entity_translucent}, без сортировки граней и без записи глубины. */
    public static RenderType veil(ResourceLocation texture) {
        return veil(texture, false);
    }

    public static RenderType veil(ResourceLocation texture, boolean layered) {
        return (layered ? VEIL_LAYERED : VEIL).computeIfAbsent(texture, t -> create("moon_dark_shadow_veil",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(layered ? VIEW_OFFSET_Z_LAYERING : NO_LAYERING)
                        .createCompositeState(false)));
    }

    /** Сбросить кэш (текстуры перерегистрированы после перезагрузки ресурсов). */
    public static void clear() {
        GLOW.clear();
        VEIL.clear();
        GLOW_LAYERED.clear();
        VEIL_LAYERED.clear();
    }
}
