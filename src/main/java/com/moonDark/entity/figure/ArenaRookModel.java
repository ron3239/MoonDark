package com.moonDark.entity.figure;

import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ArenaRookModel extends GeoModel<ArenaRookEntity> {

    @Override
    public ResourceLocation getModelResource(ArenaRookEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/arena_rook.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ArenaRookEntity object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/arena_rook.png");
    }

    @Override
    public ResourceLocation getAnimationResource(ArenaRookEntity animatable) {
        // Нет анимаций - возвращаем пустой
        return null;
    }
}