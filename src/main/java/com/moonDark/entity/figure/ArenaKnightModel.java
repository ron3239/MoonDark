package com.moonDark.entity.figure;

import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ArenaKnightModel extends GeoModel<ArenaKnightEntity> {

    @Override
    public ResourceLocation getModelResource(ArenaKnightEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/arena_knight.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ArenaKnightEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/arena_knight.png");
    }

    @Override
    public ResourceLocation getAnimationResource(ArenaKnightEntity animatable) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/arena_knight.animation.json");
    }
}