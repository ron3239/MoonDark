package com.moonDark.bind;

import com.mojang.blaze3d.platform.InputConstants;
import com.moonDark.MoonDark;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class KeyBindings {

    // B - созвать всех воинов
    public static final KeyMapping SUMMON_ALL = new KeyMapping(
            "key.moon_dark.summon_all",
            InputConstants.KEY_B,
            "key.categories.moon_dark"
    );

    // N - захватить воина в коллекцию
    public static final KeyMapping CAPTURE = new KeyMapping(
            "key.moon_dark.capture",
            InputConstants.KEY_N,
            "key.categories.moon_dark"
    );

    // C - призвать всех элитных воинов
    public static final KeyMapping SUMMON_ELITE_ALL = new KeyMapping(
            "key.moon_dark.summon_elite_all",
            InputConstants.KEY_C,
            "key.categories.moon_dark"
    );

    // R - вернуть элитных воинов в коллекцию
    public static final KeyMapping RETURN_ELITE = new KeyMapping(
            "key.moon_dark.return_elite",
            InputConstants.KEY_R,
            "key.categories.moon_dark"
    );

    // J - открыть коллекцию
    public static final KeyMapping OPEN_COLLECTION = new KeyMapping(
            "key.moon_dark.open_collection",
            InputConstants.KEY_J,
            "key.categories.moon_dark"
    );

    // K - энергетическая сфера
    // Выключено вместе со способностью
//    public static final KeyMapping ENERGY_SPHERE = new KeyMapping(
//            "key.moon_dark.energy_sphere",
//            InputConstants.KEY_K,
//            "key.categories.moon_dark"
//    );

    // V (удерживать) - радиальное меню приказов армии (вопрос В34)
    public static final KeyMapping ARMY_MENU = new KeyMapping(
            "key.moon_dark.army_menu",
            InputConstants.KEY_V,
            "key.categories.moon_dark"
    );

    // U - дерево развития игрока
    public static final KeyMapping PLAYER_TREE = new KeyMapping(
            "key.moon_dark.player_tree",
            InputConstants.KEY_U,
            "key.categories.moon_dark"
    );

    // H - владения Монарха (войти / выйти)
    public static final KeyMapping DOMAIN = new KeyMapping(
            "key.moon_dark.domain",
            InputConstants.KEY_H,
            "key.categories.moon_dark"
    );

    // G - «Приказ Короля» (Монарх 50 уровня)
    public static final KeyMapping KINGS_ORDER = new KeyMapping(
            "key.moon_dark.kings_order",
            InputConstants.KEY_G,
            "key.categories.moon_dark"
    );

    // Без клавиши по умолчанию — показать или скрыть ауру на модели
    public static final KeyMapping AURA_LOOK = new KeyMapping(
            "key.moon_dark.aura_look",
            InputConstants.UNKNOWN.getValue(),
            "key.categories.moon_dark"
    );

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(AURA_LOOK);
        event.register(KINGS_ORDER);
        event.register(DOMAIN);
        event.register(PLAYER_TREE);
        event.register(ARMY_MENU);
        event.register(SUMMON_ALL);
        event.register(CAPTURE);
        event.register(SUMMON_ELITE_ALL);
        event.register(RETURN_ELITE);
        event.register(OPEN_COLLECTION);
//        event.register(ENERGY_SPHERE);
    }
}