package com.moonDark;

import com.mojang.logging.LogUtils;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.block.ModBlocks;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.effects.particle.ModParticles;
import com.moonDark.entity.ModEntities;
import com.moonDark.item.Items;
import com.moonDark.world.ModDimensions;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

@Mod(MoonDark.MOD_ID)
public class MoonDark {

    public static final String MOD_ID = "moon_dark";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MoonDark(IEventBus modEventBus, ModContainer modContainer) {
        // Регистрация
        modEventBus.addListener(this::commonSetup);

        ModAttachments.ATTACHMENTS.register(modEventBus);
        com.moonDark.hackvisual.ShadowMark.ATTACHMENTS.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        com.moonDark.item.ShadowGear.init(); // предметы Кузни — до регистрации ITEMS
        com.moonDark.block.ThemeBlocks.init(); // блоки тем — до регистрации блоков, предметов и вкладок
        Items.ITEMS.register(modEventBus);
        com.moonDark.item.ShadowGear.ARMOR_MATERIALS.register(modEventBus);
        com.moonDark.item.ModCreativeTabs.TABS.register(modEventBus);
        com.moonDark.item.MoonDark.SwordLook.COMPONENTS.register(modEventBus);
        com.moonDark.item.MoonDark.SwordLook.Recipe.init();
        com.moonDark.item.PromotionSealRecipe.SERIALIZERS.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        modEventBus.addListener(ModBlockEntities::capabilities);
        com.moonDark.menu.ModMenus.MENUS.register(modEventBus);

        // События
        NeoForge.EVENT_BUS.register(this);

        ModDimensions.register(modEventBus);

        // Конфиг сервера (балансные числа)
        modContainer.registerConfig(ModConfig.Type.SERVER, MoonDarkConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, com.moonDark.config.MoonDarkClientConfig.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("MoonDark Mod loaded!");
    }


    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("HELLO from server starting");
    }
}