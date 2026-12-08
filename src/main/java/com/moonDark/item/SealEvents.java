package com.moonDark.item;

import com.moonDark.MoonDark;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Печать Повышения привязывается к тому, кто её собрал. */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class SealEvents {

    private SealEvents() {
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getCrafting().getItem() instanceof PromotionSealItem && PromotionSealItem.owner(event.getCrafting()) == null) {
            PromotionSealItem.bind(event.getCrafting(), event.getEntity());
        }
    }
}
