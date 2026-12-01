package com.moonDark.entity.phantom;

import com.moonDark.MoonDark;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Фантом рисуется моделью игрока с полупрозрачной текстурой:
 * тень — чёрно-фиолетовый силуэт со светящимися глазами,
 * эхо — сиренево-синяя голограмма с линиями развёртки (геймкарта, раздел 12).
 */
public class TrialPhantomRenderer extends HumanoidMobRenderer<TrialPhantomEntity, PlayerModel<TrialPhantomEntity>> {

    public static final ResourceLocation SHADOW_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/trial_shadow.png");
    public static final ResourceLocation ECHO_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/trial_echo.png");

    private final ResourceLocation texture;

    private TrialPhantomRenderer(EntityRendererProvider.Context context, ResourceLocation texture) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.0F);
        this.texture = texture;
    }

    public static TrialPhantomRenderer shadow(EntityRendererProvider.Context context) {
        return new TrialPhantomRenderer(context, SHADOW_TEXTURE);
    }

    public static TrialPhantomRenderer echo(EntityRendererProvider.Context context) {
        return new TrialPhantomRenderer(context, ECHO_TEXTURE);
    }

    @Override
    public ResourceLocation getTextureLocation(TrialPhantomEntity entity) {
        return texture;
    }

    @Nullable
    @Override
    protected RenderType getRenderType(TrialPhantomEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return RenderType.entityTranslucent(texture);
    }
}
