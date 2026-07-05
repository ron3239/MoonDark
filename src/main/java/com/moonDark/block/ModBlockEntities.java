package com.moonDark.block;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.MineControllerBlockEntity;
import com.moonDark.block.ModBlocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MoonDark.MOD_ID);

    public static final RegistryObject<BlockEntityType<MineControllerBlockEntity>> MINE_CONTROLLER =
            BLOCK_ENTITIES.register("mine_controller",
                    () -> BlockEntityType.Builder.of(MineControllerBlockEntity::new,
                            ModBlocks.MINE_CONTROLLER.get()).build(null));





}