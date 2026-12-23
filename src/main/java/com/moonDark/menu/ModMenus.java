package com.moonDark.menu;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MoonDark.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<WarriorEquipmentMenu>> WARRIOR_EQUIPMENT =
            MENUS.register("warrior_equipment", () -> IMenuTypeExtension.create(WarriorEquipmentMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<TransmitterMenu>> TRANSMITTER =
            MENUS.register("void_transmitter", () -> IMenuTypeExtension.create(TransmitterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<LootCacheMenu>> LOOT_CACHE =
            MENUS.register("loot_cache", () -> IMenuTypeExtension.create(LootCacheMenu::new));

    private ModMenus() {
    }
}
