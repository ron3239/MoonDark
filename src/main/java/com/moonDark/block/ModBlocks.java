package com.moonDark.block;

import com.moonDark.MoonDark;
import com.moonDark.item.Items;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MoonDark.MOD_ID);

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> block) {
        DeferredBlock<T> toReturn = BLOCKS.register(name, block);
        registerBlockItem(name, toReturn);
        return toReturn;
    }

    private static <T extends Block> void registerBlockItem(String name, DeferredBlock<T> block) {
        Items.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }


    public static final DeferredBlock<DungeonTorchBlock> FLAME = BLOCKS.register("flame",
            () -> new DungeonTorchBlock(Block.Properties.of()
                    .strength(0.5F)
                    .lightLevel(state -> 8)  // ← ВСЕГДА 8
                    .noOcclusion()
            ));

    public static final DeferredItem<BlockItem> FLAME_ITEM = Items.ITEMS.register("flame",
            () -> new BlockItem(FLAME.get(), new Item.Properties()));
}