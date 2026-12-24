package com.moonDark.item;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** Вкладка творческого режима MoonDark: все предметы, блоки и яйца мода (правки 8). */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MoonDark.MOD_ID);

    public static final Supplier<CreativeModeTab> MOON_DARK = TABS.register("moon_dark", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.moon_dark"))
            .icon(() -> new ItemStack(Items.MOONDARK_SWORD.get()))
            .displayItems((params, output) -> Items.ITEMS.getEntries().forEach(item -> {
                // Строительные блоки тем — на своей вкладке, их восемьдесят
                if (!com.moonDark.block.ThemeBlocks.isThemeItem(item.get())) output.accept(item.get());
                // «Чёрная Луна» — во всех обликах
                if (item.get() == Items.MOONDARK_SWORD.get()) {
                    for (var look : com.moonDark.item.MoonDark.SwordLook.values()) {
                        if (look.ordinal() > 0) output.accept(look.on(new ItemStack(item.get())));
                    }
                }
            }))
            .build());

    private ModCreativeTabs() {
    }
}
