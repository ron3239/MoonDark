package com.moonDark.entity.shadowType;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class ShadowWarriorRender extends ShadowTemplateRender<ShadowWarriorEntity> {

    public ShadowWarriorRender(EntityRendererProvider.Context context) {
        super(context, "shadow_warrior", "texture_warrior", "warrior", "Head");
    }
}
