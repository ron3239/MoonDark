package com.moonDark.item.MoonDark;

import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public class MoonDarkSwordModel extends GeoModel<MoonDarkSword> {

    /** Облик рисуемого сейчас меча: ставит {@link MoonDarkSwordRenderer}. */
    SwordLook look = SwordLook.ECLIPSE;

    @Override
    public ResourceLocation getModelResource(MoonDarkSword animatable) {
        return look.geo;
    }

    @Override
    public ResourceLocation getTextureResource(MoonDarkSword animatable) {
        return look.texture;
    }

    @Override
    public ResourceLocation getAnimationResource(MoonDarkSword animatable) {
        return null;
    }

    /** «Осколок Пустоты»: обломки клинка медленно парят, каждый в своём такте. */
    @Override
    public void setCustomAnimations(MoonDarkSword animatable, long instanceId, AnimationState<MoonDarkSword> state) {
        if (look != SwordLook.SHARD) return;
        float t = Util.getMillis() % 1_000_000 / 1000F;
        for (int i = 1; i <= 5; i++) {
            var bone = getAnimationProcessor().getBone("shard" + i);
            if (bone == null) continue;
            bone.setPosY(Mth.sin(t * 1.7F + i * 1.3F) * 0.45F);
            bone.setPosX(Mth.sin(t * 1.1F + i * 2.1F) * 0.25F);
            bone.setRotZ(Mth.sin(t * 1.3F + i) * 0.035F);
        }
    }
}
