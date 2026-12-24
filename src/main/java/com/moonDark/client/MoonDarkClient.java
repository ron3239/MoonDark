package com.moonDark.client;

import com.moonDark.MoonDark;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Клиентская часть мода: настройки открываются из списка модов (аура на модели, HUD). */
@Mod(value = MoonDark.MOD_ID, dist = Dist.CLIENT)
public final class MoonDarkClient {

    public MoonDarkClient(ModContainer container, net.neoforged.bus.api.IEventBus bus) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Облик меча выбирает модель и иконку (overrides в models/item/moondark_sword.json)
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(com.moonDark.item.Items.MOONDARK_SWORD.get(),
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "look"),
                        (stack, level, entity, seed) -> com.moonDark.item.MoonDark.SwordLook.of(stack).ordinal() / 10F)));
    }
}
