package com.moonDark.entity.shadowType;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ShadowMageRender extends GeoEntityRenderer<ShadowMageEntity> {

    public ShadowMageRender(EntityRendererProvider.Context context) {
        super(context, new ShadowMageModel());
    }


    //TODO для получении локатора
//    @Override
//    public void render(ShadowMageEntity entity, float entityYaw, float partialTicks,
//                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
//        // Обновляем позицию локатора
//        updateLocatorPosition(entity, poseStack);
//
//        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
//    }
//
//    private void updateLocatorPosition(ShadowMageEntity animatable, PoseStack poseStack) {
//        GeoBone locator = this.model.getBone("locator").orElse(null);
//
//        if (locator != null) {
//            // Используем getWorldPosition() если доступен
//            Vector3d worldPos = locator.getWorldPosition();
//
//            if (worldPos != null) {
//                // Сохраняем мировые координаты
//                animatable.setLocatorPosition(new Vec3(worldPos.x, worldPos.y, worldPos.z));
//            }
//        }
//    }


    private static class ShadowMageModel extends GeoModel<ShadowMageEntity> {

        @Override
        public ResourceLocation getModelResource(ShadowMageEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/shadow_mage.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(ShadowMageEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/dark_warrior/texture_mage.png");
        }

        @Override
        public ResourceLocation getAnimationResource(ShadowMageEntity animatable) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/mage.animation.json");
        }
    }


}