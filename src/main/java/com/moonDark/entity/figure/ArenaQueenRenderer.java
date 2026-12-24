package com.moonDark.entity.figure;

import com.moonDark.MoonDark;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Ферзь арены: своя модель, поворот по ходу и светящиеся узоры. */
public class ArenaQueenRenderer extends GeoEntityRenderer<ArenaQueenEntity> {

    private static final float SCALE = 1.7F;

    public ArenaQueenRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.9F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(ArenaQueenEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        pose.pushPose();
        pose.scale(SCALE, SCALE, SCALE);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        super.render(entity, yaw, partialTick, pose, buffer, light);
        pose.popPose();
    }

    private static final class Model extends GeoModel<ArenaQueenEntity> {
        private static ResourceLocation id(String path) {
            return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, path);
        }

        @Override
        public ResourceLocation getModelResource(ArenaQueenEntity queen) {
            return id("geo/arena_queen.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(ArenaQueenEntity queen) {
            return id("textures/entity/arena/arena_queen.png");
        }

        @Override
        public ResourceLocation getAnimationResource(ArenaQueenEntity queen) {
            return id("animations/arena_queen.animation.json");
        }
    }
}
