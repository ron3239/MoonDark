package com.moonDark.entity.figure;

import com.mojang.blaze3d.vertex.PoseStack;
import com.moonDark.entity.figure.ArenaRookEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ArenaRookRenderer extends GeoEntityRenderer<ArenaRookEntity> {

    private static final float SCALE = 5.0f;

    public ArenaRookRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new ArenaRookModel());
        this.shadowRadius = 0f;
    }

    @Override
    public RenderType getRenderType(ArenaRookEntity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(ArenaRookEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();

        poseStack.scale(SCALE, SCALE, SCALE);
        poseStack.translate(0, 0, 0);

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        poseStack.popPose();
    }
}