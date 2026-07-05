package com.moonDark.entity.shadowRift;

import com.moonDark.entity.shadowRift.ShadowRiftEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

// Разлом невидимый, только частицы, поэтому просто пустой рендерер
public class ShadowRiftRenderer extends EntityRenderer<ShadowRiftEntity> {

    public ShadowRiftRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowRiftEntity entity) {
        return null; // Нет текстуры, только частицы
    }
}