package com.moonDark.item.MoonDark;

import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class MoonDarkSwordModel extends GeoModel<MoonDarkSword> {

    @Override
    public ResourceLocation getModelResource(MoonDarkSword animatable) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/moondark_sword.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(MoonDarkSword animatable) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/item/moondark_sword.png");
    }

    @Override
    public ResourceLocation getAnimationResource(MoonDarkSword animatable) {
        //return ResourceLocation.parse(MoonDark.MOD_ID + ":animations/moondark_sword.animation.json");
        return null;
    }
}