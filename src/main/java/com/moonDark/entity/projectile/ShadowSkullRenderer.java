package com.moonDark.entity.projectile;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.entity.projectile.ShadowSkullModel;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ShadowSkullRenderer extends GeoEntityRenderer<ShadowSkullProjectile> {

    public ShadowSkullRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new ShadowSkullModel());
        this.shadowRadius = 0.2f;
    }

    @Override
    public RenderType getRenderType(ShadowSkullProjectile animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(ShadowSkullProjectile entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {

        poseStack.pushPose();

        // ===== ПОВОРОТ В НАПРАВЛЕНИИ ДВИЖЕНИЯ =====
        Vec3 motion = entity.getDeltaMovement();
        if (motion.lengthSqr() > 0.001) {
            // Вычисляем углы
            float yaw = (float) (Math.atan2(motion.x, motion.z) * (180.0 / Math.PI));
            float pitch = (float) (Math.atan2(motion.y, Math.sqrt(motion.x * motion.x + motion.z * motion.z)) * (180.0 / Math.PI));

            // Применяем поворот к модели
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
        } else {
            // Если нет движения - используем стандартный поворот
            poseStack.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
        }

        // Масштаб
        poseStack.scale(0.5f, 0.5f, 0.5f);

        // Рендерим модель
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        poseStack.popPose();
    }

}