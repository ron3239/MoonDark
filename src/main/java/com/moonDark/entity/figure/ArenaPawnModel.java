package com.moonDark.entity.figure;

import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ArenaPawnModel extends GeoModel<ArenaPawnEntity> {

    @Override
    public ResourceLocation getModelResource(ArenaPawnEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/arena_pawn.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ArenaPawnEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/arena_pawn.png");
    }

    @Override
    public ResourceLocation getAnimationResource(ArenaPawnEntity animatable) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/arena_pawn.animation.json");
    }
}