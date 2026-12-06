package com.moonDark.client.castellan;

import com.moonDark.rift.castellan.CastellanConstruct;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Рендерер конструктов Цитадели: модель GeckoLib и светящиеся схемы (маска свечения). */
public class CastellanRenderer<T extends CastellanConstruct> extends GeoEntityRenderer<T> {

    public CastellanRenderer(EntityRendererProvider.Context context, float shadow) {
        super(context, new CastellanModel<>());
        this.shadowRadius = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
