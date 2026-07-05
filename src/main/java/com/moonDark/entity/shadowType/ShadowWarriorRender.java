package com.moonDark.entity.shadowType;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ShadowWarriorRender extends GeoEntityRenderer<ShadowEntity> {

    public ShadowWarriorRender(EntityRendererProvider.Context renderManager) {
        super(renderManager, new ShadowWarriorModel());
    }

    private static class ShadowWarriorModel extends GeoModel<ShadowEntity> {

        @Override
        public ResourceLocation getModelResource(ShadowEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/shadow_warrior.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(ShadowEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/dark_warrior/texture_warrior.png");
        }

        @Override
        public ResourceLocation getAnimationResource(ShadowEntity animatable) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/warrior.animation.json");
        }
    }
}