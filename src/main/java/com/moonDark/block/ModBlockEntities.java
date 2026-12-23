package com.moonDark.block;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MoonDark.MOD_ID);

    /** Передатчик Владений — одна сущность на все три варианта облика. */
    public static final java.util.function.Supplier<BlockEntityType<TransmitterBlockEntity>> TRANSMITTER =
            BLOCK_ENTITIES.register("void_transmitter", () -> BlockEntityType.Builder.of(TransmitterBlockEntity::new,
                    ModBlocks.TRANSMITTER.get()).build(null));

    public static final Supplier<BlockEntityType<StorageGateBlockEntity>> STORAGE_GATE =
            BLOCK_ENTITIES.register("storage_gate", () -> BlockEntityType.Builder.of(StorageGateBlockEntity::new,
                    ModBlocks.STORAGE_GATE.get()).build(null));

    public static final Supplier<BlockEntityType<com.moonDark.structure.StructureConstructorBlockEntity>> STRUCTURE_CONSTRUCTOR =
            BLOCK_ENTITIES.register("structure_constructor", () -> BlockEntityType.Builder.of(com.moonDark.structure.StructureConstructorBlockEntity::new,
                    ModBlocks.STRUCTURE_CONSTRUCTOR.get()).build(null));
    public static final Supplier<BlockEntityType<com.moonDark.structure.LootCacheBlockEntity>> LOOT_CACHE =
            BLOCK_ENTITIES.register("loot_cache", () -> BlockEntityType.Builder.of(com.moonDark.structure.LootCacheBlockEntity::new,
                    ModBlocks.LOOT_CACHE.get()).build(null));
    public static final Supplier<BlockEntityType<com.moonDark.structure.SpawnPointBlockEntity>> SPAWN_POINT =
            BLOCK_ENTITIES.register("spawn_point", () -> BlockEntityType.Builder.of(com.moonDark.structure.SpawnPointBlockEntity::new,
                    ModBlocks.SPAWN_POINT.get()).build(null));

    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // Воронки — через порт: вход сверху и сбоку, выход снизу
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, (level, pos, state, be, side) -> {
            TransmitterBlockEntity core = TransmitterPortBlock.core(level, pos);
            return core == null ? null : core.portHandler(side);
        }, ModBlocks.TRANSMITTER_PORT.get());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, TRANSMITTER.get(), TransmitterBlockEntity::coreHandler);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, STORAGE_GATE.get(), (be, side) -> be.output());
    }
}