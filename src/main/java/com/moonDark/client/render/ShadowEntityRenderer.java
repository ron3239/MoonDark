package com.moonDark.client.render;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class ShadowEntityRenderer extends HumanoidMobRenderer<ShadowEntity, HumanoidModel<ShadowEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/zombie.png");

    public ShadowEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
    }

    public ResourceLocation getTextureLocation(ShadowEntity entity) {
        return TEXTURE;
    }
}