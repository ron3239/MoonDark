package com.moonDark.client.hackvisual;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;

/**
 * ЭКСПЕРИМЕНТ (этап 3а): способ нарисовать взломанного моба теневым.
 * <p>
 * Рендерер моба (ванильный, GeckoLib или чужого мода) не меняется: хук в
 * {@code EntityRenderDispatcher} подменяет только источник буферов, через который
 * рендерер отдаёт вершины. Поэтому модель, геометрия и анимации остаются оригинальными.
 */
public interface HackVisual {

    /** Короткое имя варианта для логов и скриншотов. */
    String id();

    /**
     * Источник буферов для отрисовки взломанной сущности.
     * Вернуть {@code buffers}, если менять нечего.
     */
    MultiBufferSource wrap(Entity entity, MultiBufferSource buffers);

    /** Ресурсы перезагружены (F3+T, смена ресурспака): сбросить кэши. */
    default void onResourceReload() {
    }
}
