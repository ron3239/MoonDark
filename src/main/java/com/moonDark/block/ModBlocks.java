package com.moonDark.block;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.MineControllerBlock;
import com.moonDark.item.Items;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MoonDark.MOD_ID);

    public static final DeferredBlock<Block> MINE_CONTROLLER = registerBlock("mine_controller",
            () -> new MineControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(MineControllerBlock.ACTIVE) ? 8 : 0)
                    .noOcclusion()
            ));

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