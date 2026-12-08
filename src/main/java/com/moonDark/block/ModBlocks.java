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

    // ===== Передатчик Владений: «Алтарь» (правки 8) — ядро, порт для воронок, пилон и камень алтаря =====

    private static Block.Properties transmitterProps() {
        return Block.Properties.of().strength(5F, 1200F).requiresCorrectToolForDrops().lightLevel(s -> 7)
                .sound(net.minecraft.world.level.block.SoundType.AMETHYST).noOcclusion();
    }

    public static final DeferredBlock<TransmitterBlock> TRANSMITTER = registerBlock("void_transmitter",
            () -> new TransmitterBlock(transmitterProps().lightLevel(s -> 10)));
    public static final DeferredBlock<TransmitterPortBlock> TRANSMITTER_PORT = registerBlock("void_transmitter_port",
            () -> new TransmitterPortBlock(Block.Properties.of().strength(4F, 1200F).requiresCorrectToolForDrops()
                    .sound(net.minecraft.world.level.block.SoundType.METAL)));
    public static final DeferredBlock<PylonBlock> TRANSMITTER_PYLON = registerBlock("void_pylon",
            () -> new PylonBlock(Block.Properties.of().strength(5F, 1200F).requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(PylonBlock.PART) == PylonBlock.Part.BOTTOM || s.getValue(PylonBlock.PART) == PylonBlock.Part.MIDDLE ? 4 : 9)
                    .sound(net.minecraft.world.level.block.SoundType.DEEPSLATE_BRICKS).noOcclusion()));
    public static final DeferredBlock<Block> ALTAR_STONE = registerBlock("void_altar_stone",
            () -> new Block(Block.Properties.of().strength(5F, 1200F).requiresCorrectToolForDrops().lightLevel(s -> 2)
                    .sound(net.minecraft.world.level.block.SoundType.DEEPSLATE_TILES)));
}
