package com.moonDark.entity.reaperKnight;

import com.moonDark.MoonDark;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ReaperKnightRenderer extends GeoEntityRenderer<ReaperKnightEntity> {

    public ReaperKnightRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new ReaperKnightModel());
    }

    private static class ReaperKnightModel extends GeoModel<ReaperKnightEntity> {

        @Override
        public ResourceLocation getModelResource(ReaperKnightEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/reaper_knight.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(ReaperKnightEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/reaper_knight.png");
        }

        @Override
        public ResourceLocation getAnimationResource(ReaperKnightEntity animatable) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/reaper_knight.animation.json");
        }
    }
}
