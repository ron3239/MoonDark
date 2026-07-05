package com.moonDark.item.MoonDark;

import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class MoonDarkSwordRenderer extends GeoItemRenderer<MoonDarkSword> {

    public MoonDarkSwordRenderer(){
        super(new MoonDarkSwordModel());
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

}