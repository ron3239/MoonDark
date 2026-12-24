package com.moonDark.entity.shadowType;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class ShadowMageRender extends ShadowTemplateRender<ShadowMageEntity> {

    public ShadowMageRender(EntityRendererProvider.Context context) {
        super(context, "shadow_mage", "texture_mage", "mage", "Head");
    }
}
