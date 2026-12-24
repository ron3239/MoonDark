package com.moonDark.entity.shadowType;

import com.moonDark.MoonDark;
import com.moonDark.client.rift.RiftMobModel;
import com.moonDark.entity.ShadowEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Рендерер шаблонных теневых воинов: модель, текстура и анимации по именам, голова следит за взглядом. */
public class ShadowTemplateRender<T extends ShadowEntity> extends GeoEntityRenderer<T> {

    /** Своя модель мода с маской свечения. */
    public ShadowTemplateRender(EntityRendererProvider.Context context, ShadowTemplateEntity.Kind kind) {
        this(context, kind.model(), kind.model(), kind.model(), "head");
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = kind == ShadowTemplateEntity.Kind.TANK ? 0.7F : 0.45F;
    }

    public ShadowTemplateRender(EntityRendererProvider.Context context, String geo, String texture, String animation, String head) {
        super(context, new GeoModel<>() {
            private final ResourceLocation geoFile = rl("geo/" + geo + ".geo.json");
            private final ResourceLocation textureFile = rl("textures/entity/dark_warrior/" + texture + ".png");
            private final ResourceLocation animationFile = rl("animations/" + animation + ".animation.json");

            @Override
            public ResourceLocation getModelResource(T animatable) {
                return geoFile;
            }

            @Override
            public ResourceLocation getTextureResource(T animatable) {
                return textureFile;
            }

            @Override
            public ResourceLocation getAnimationResource(T animatable) {
                return animationFile;
            }

            @Override
            public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> state) {
                if (!animatable.isDeadOrDying()) RiftMobModel.lookAt(getAnimationProcessor().getBone(head), state, 45);
            }
        });
        this.shadowRadius = 0.45F;
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, path);
    }

    /** Смерть воин играет сам — без ванильного заваливания на бок. */
    @Override
    protected float getDeathMaxRotation(T animatable) {
        return 0;
    }
}
