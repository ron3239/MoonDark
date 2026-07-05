package com.moonDark.item;

import com.moonDark.MoonDark;
import com.moonDark.item.MoonDark.MoonDarkSword;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class Items {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MoonDark.MOD_ID);

    public static final RegistryObject<Item> MOONDARK_SWORD = ITEMS.register("moondark_sword",
            MoonDarkSword::new);

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}