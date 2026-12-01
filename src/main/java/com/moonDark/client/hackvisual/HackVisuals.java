package com.moonDark.client.hackvisual;

import com.moonDark.MoonDark;
import com.moonDark.hackvisual.ShadowMark;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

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
        if (!ShadowMark.isMarked(entity)) return buffers;
        MultiBufferSource wrapped = active.wrap(entity, buffers);
        if (wrapped instanceof ShadowPass pass) pending = pass;
        return wrapped;
    }

    /** Сразу после {@code EntityRenderer.render}: дорисовать слои варианта. */
    public static void afterRender() {
        ShadowPass pass = pending;
        pending = null;
        if (pass != null) pass.finish();
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> active.onResourceReload());
    }
}
