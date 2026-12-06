package com.moonDark.world;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.OptionalLong;

public class ModDimensions {

    // ===== КЛЮЧ ИЗМЕРЕНИЯ =====
    public static final ResourceKey<Level> DUNGEON_LEVEL = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.parse(MoonDark.MOD_ID + ":dungeon")
    );

    public static final ResourceKey<DimensionType> DUNGEON_TYPE = ResourceKey.create(
            Registries.DIMENSION_TYPE,
            ResourceLocation.parse(MoonDark.MOD_ID + ":dungeon")
    );

    /** Измерение разломов (В36): одно на все разломы, экземпляры через {@code rifts.slotSpacing} блоков. */
    public static final ResourceKey<Level> RIFT_LEVEL = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.parse(MoonDark.MOD_ID + ":rift")
    );

    public static final ResourceKey<DimensionType> RIFT_TYPE = ResourceKey.create(
            Registries.DIMENSION_TYPE,
            ResourceLocation.parse(MoonDark.MOD_ID + ":rift")
    );

    /** Владения Монарха (этап 5): одно измерение, у каждого Монарха свой участок через {@code domain.plotSpacing}. */
    public static final ResourceKey<Level> DOMAIN_LEVEL = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.parse(MoonDark.MOD_ID + ":domain")
    );

    public static final ResourceKey<DimensionType> DOMAIN_TYPE = ResourceKey.create(
            Registries.DIMENSION_TYPE,
            ResourceLocation.parse(MoonDark.MOD_ID + ":domain")
    );

    // ===== РЕГИСТРАЦИЯ =====
    public static final DeferredRegister<LevelStem> LEVEL_STEMS =
            DeferredRegister.create(Registries.LEVEL_STEM, MoonDark.MOD_ID);

    public static void register(IEventBus eventBus) {
        LEVEL_STEMS.register(eventBus);
    }
}