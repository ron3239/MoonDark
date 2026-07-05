package com.moonDark.entity.projectile;

import com.moonDark.MoonDark;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ShadowSkullModel extends GeoModel<ShadowSkullProjectile> {

    @Override
    public ResourceLocation getModelResource(ShadowSkullProjectile object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/skelet_head.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ShadowSkullProjectile object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/skelet_head.png");
    }

    @Override
    public ResourceLocation getAnimationResource(ShadowSkullProjectile animatable) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/skelet_head.animation.json");
    }
}