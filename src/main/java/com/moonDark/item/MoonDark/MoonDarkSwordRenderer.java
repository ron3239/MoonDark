package com.moonDark.item.MoonDark;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class MoonDarkSwordRenderer extends GeoItemRenderer<MoonDarkSword> {

    public MoonDarkSwordRenderer(){
        super(new MoonDarkSwordModel());
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ((MoonDarkSwordModel) getGeoModel()).look = SwordLook.of(stack);
        super.renderByItem(stack, context, pose, buffers, light, overlay);
    }
}
