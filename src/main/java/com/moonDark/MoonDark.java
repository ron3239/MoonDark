package com.moonDark;

import com.moonDark.block.ModBlockEntities;
import com.moonDark.block.ModBlocks;
import com.moonDark.effects.particle.ModParticles;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.shadowType.ModEntityAttributes;
import com.moonDark.item.Items;
//import com.moonDark.network.SelectedCollectionDataPacket;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(MoonDark.MOD_ID)
public class MoonDark {

    public static final String MOD_ID = "moon_dark";

    private static final Logger LOGGER = LogManager.getLogger();

    public MoonDark(FMLJavaModLoadingContext context) {
        var modEventBus = context.getModEventBus();

        ModEntities.ENTITIES.register(modEventBus);
        Items.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);

        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);

        LOGGER.info("MoonDark Mod loaded");
    }



}