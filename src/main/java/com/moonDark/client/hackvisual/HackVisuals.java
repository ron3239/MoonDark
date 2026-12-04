package com.moonDark.client.hackvisual;

import com.moonDark.MoonDark;
import com.moonDark.hackvisual.ShadowMark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ЭКСПЕРИМЕНТ (этап 3а): активный способ рисовать взломанных мобов.
 * Вызывается из {@code EntityRenderDispatcherMixin} для каждой сущности.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class HackVisuals {

    /** Вариант этой ветки. В базовой ветке взломанный моб рисуется как есть. */
    private static HackVisual active = new HackVisual() {
        @Override
        public String id() {
            return "original";
        }

        @Override
        public MultiBufferSource wrap(Entity entity, MultiBufferSource buffers) {
            return buffers;
        }
    };

    private HackVisuals() {
    }

    public static HackVisual active() {
        return active;
    }

    public static void setActive(HackVisual visual) {
        active = visual;
    }

    /** Проход взломанного моба, который надо завершить после его отрисовки. */
    private static ShadowPass pending;

    /** Источник буферов для отрисовки сущности: подменяется только у взломанных. */
    public static MultiBufferSource apply(Entity entity, MultiBufferSource buffers) {
        pending = null;
        if (!isShadow(entity)) return buffers;
        MultiBufferSource wrapped = active.wrap(entity, buffers);
        if (wrapped instanceof ShadowPass pass) pending = pass;
        return wrapped;
    }

    /**
     * Теневая ли сущность. Части составных мобов (сегменты наги, головы гидры) — отдельные
     * сущности {@link PartEntity}: они берут метку у родителя.
     */
    public static boolean isShadow(Entity entity) {
        if (ShadowMark.isMarked(entity)) return true;
        return entity instanceof PartEntity<?> part && part.getParent() != null && ShadowMark.isMarked(part.getParent());
    }

    /** Сразу после {@code EntityRenderer.render}: дорисовать слои варианта. */
    public static void afterRender() {
        ShadowPass pass = pending;
        pending = null;
        if (pass != null) pass.finish();
    }

    // ==================== ОТЛОЖЕННЫЕ СЛОИ ====================

    /**
     * Слои всех взломанных мобов кадра, сгруппированные по типу отрисовки.
     * Если дорисовывать слой сразу после каждого моба, общий буфер переключается
     * между типами и пакетная отрисовка рвётся: 400 мобов дают сотни лишних draw call.
     */
    private static final Map<RenderType, VertexRecorder> deferred = new LinkedHashMap<>();

    /**
     * Нарисовать записанную геометрию слоем {@code type}. В мире — одним пакетом после
     * всех сущностей; в остальных местах (инвентарь, превью) — сразу.
     */
    public static void emit(MultiBufferSource buffers, RenderType type, VertexRecorder vertices,
                            VertexRecorder.ColorMap color, int light) {
        if (buffers == Minecraft.getInstance().renderBuffers().bufferSource()) {
            vertices.replay(deferred.computeIfAbsent(type, t -> new VertexRecorder()), color, light);
        } else {
            vertices.replay(buffers.getBuffer(type), color, light);
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || deferred.isEmpty()) return;
        MultiBufferSource.BufferSource source = Minecraft.getInstance().renderBuffers().bufferSource();
        deferred.forEach((type, vertices) -> {
            if (vertices.isEmpty()) return;
            vertices.replay(source.getBuffer(type), VertexRecorder.ColorMap.KEEP, -1);
            source.endBatch(type);
            vertices.clear();
        });
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> active.onResourceReload());
    }
}
