package com.moonDark.bind;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.common.util.Lazy;

public class KeyBindings {

    // B - созвать всех воинов
    public static final Lazy<KeyMapping> SUMMON_ALL = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.summon_all",
            InputConstants.KEY_B,
            "key.categories.moon_dark"
    ));

    // N - захватить воина в коллекцию
    public static final Lazy<KeyMapping> CAPTURE = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.capture",
            InputConstants.KEY_N,
            "key.categories.moon_dark"
    ));

    // M - призвать всех элитных воинов
    public static final Lazy<KeyMapping> SUMMON_ELITE_ALL = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.summon_elite_all",
            InputConstants.KEY_C,
            "key.categories.moon_dark"
    ));
    // R - вернуть элитных воинов в коллекцию
    public static final Lazy<KeyMapping> RETURN_ELITE = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.return_elite",
            InputConstants.KEY_R,
            "key.categories.moon_dark"
    ));
    // J - открыть коллекцию
    public static final Lazy<KeyMapping> OPEN_COLLECTION = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.open_collection",
            InputConstants.KEY_J,
            "key.categories.moon_dark"
    ));
    public static final Lazy<KeyMapping> ENERGY_SPHERE = Lazy.of(() -> new KeyMapping(
            "key.moon_dark.energy_sphere",
            InputConstants.KEY_K,
            "key.categories.moon_dark"
    ));

}