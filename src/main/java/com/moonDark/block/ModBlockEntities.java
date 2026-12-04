package com.moonDark.block;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MoonDark.MOD_ID);

    // Блочных сущностей пока нет: контроллер шахты удалён (вопрос В2 плана)
}