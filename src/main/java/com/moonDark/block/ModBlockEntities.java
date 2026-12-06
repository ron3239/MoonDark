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
                    ModBlocks.TRANSMITTER.get(), ModBlocks.TRANSMITTER_RIFT.get(), ModBlocks.TRANSMITTER_CRYSTAL.get()).build(null));

    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // Воронки — через порт: вход сверху и сбоку, выход снизу
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, (level, pos, state, be, side) -> {
            TransmitterBlockEntity core = TransmitterPortBlock.core(level, pos);
            return core == null ? null : core.portHandler(side);
        }, ModBlocks.TRANSMITTER_PORT.get());
    }
}