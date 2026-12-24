package com.moonDark.client.rift;

import com.moonDark.rift.RiftMob;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Рендерер мобов разломов: модель GeckoLib и светящиеся схемы (маска свечения). */
public class RiftMobRenderer<T extends RiftMob> extends GeoEntityRenderer<T> {

    /** @param scale во сколько раз модель меньше настоящего размера (большие боссы нарисованы мельче) */
    public RiftMobRenderer(EntityRendererProvider.Context context, float shadow, float scale) {
        this(context, shadow);
        withScale(scale);
    }

    public RiftMobRenderer(EntityRendererProvider.Context context, float shadow) {
        super(context, new RiftMobModel<>());
        this.shadowRadius = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Свою смерть модель играет анимацией — без ванильного заваливания на бок. */
    @Override
    protected float getDeathMaxRotation(T animatable) {
        return animatable.hasReactionAnimations() ? 0 : super.getDeathMaxRotation(animatable);
    }
}
