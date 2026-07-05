package com.moonDark.item.MoonDark;


import net.minecraft.world.item.Tier;
import net.neoforged.neoforge.common.SimpleTier;

public class ModTiers {
    //бесконечная прочность так как -0 прочности при аттаке class damageItem
    public static final Tier MOON_TIER = new SimpleTier(
            null ,
            10,
            12,
            0,
            0,
            null
    );

}
