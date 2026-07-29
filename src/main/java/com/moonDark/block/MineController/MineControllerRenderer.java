package com.moonDark.block.MineController;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class MineControllerRenderer extends GeoBlockRenderer<MineControllerBlockEntity> {

    public MineControllerRenderer(BlockEntityRendererProvider.Context context) {
        super(new MineControllerModel());
    }

    private static class MineControllerModel extends GeoModel<MineControllerBlockEntity> {

        @Override
        public ResourceLocation getModelResource(MineControllerBlockEntity object) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/mine_controller_block.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(MineControllerBlockEntity object) {
            if (object != null && object.isActive()) {
                return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/block/mine_controller_on.png");
            }
            return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/block/mine_controller_off.png");
        }

        @Override
        public ResourceLocation getAnimationResource(MineControllerBlockEntity animatable) {
            return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/mine_controller_block.animation.json");
        }
    }
}