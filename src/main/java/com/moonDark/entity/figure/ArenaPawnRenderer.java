package com.moonDark.entity.figure;


import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ArenaPawnRenderer extends GeoEntityRenderer<ArenaPawnEntity> {

    private static final float SCALE = 5.0f; // 5x увеличение

    public ArenaPawnRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new ArenaPawnModel());
        this.shadowRadius = 0f;
    }

    @Override
    public RenderType getRenderType(ArenaPawnEntity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(ArenaPawnEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();

        // Масштабируем пешку
        poseStack.scale(SCALE, SCALE, SCALE);

        // Центрируем модель
        poseStack.translate(0, 0, 0);

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        poseStack.popPose();
    }
}