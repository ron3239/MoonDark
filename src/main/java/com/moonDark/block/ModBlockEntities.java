package com.moonDark.block;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MoonDark.MOD_ID);

    public static final Supplier<BlockEntityType<MineControllerBlockEntity>> MINE_CONTROLLER =
            BLOCK_ENTITIES.register("mine_controller",
                    () -> BlockEntityType.Builder.of(MineControllerBlockEntity::new,
                            ModBlocks.MINE_CONTROLLER.get()).build(null)
            );
}