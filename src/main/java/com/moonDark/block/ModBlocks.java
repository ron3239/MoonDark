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
            () -> new TransmitterBlock(transmitterProps().lightLevel(s -> s.getValue(TransmitterBlock.LIT) ? 10 : 0)));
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

    // ===== Инструменты строителя данжей (правки 4): не зависят от владений, классов и теней =====

    private static Block.Properties toolProps() {
        return Block.Properties.of().strength(-1F, 3600000F).noLootTable().lightLevel(s -> 6)
                .sound(net.minecraft.world.level.block.SoundType.NETHERITE_BLOCK);
    }

    private static <T extends Block> DeferredBlock<T> registerTool(String name, Supplier<T> block) {
        DeferredBlock<T> out = BLOCKS.register(name, block);
        Items.ITEMS.register(name, () -> new net.minecraft.world.item.GameMasterBlockItem(out.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
        return out;
    }

    public static final DeferredBlock<com.moonDark.structure.StructureConstructorBlock> STRUCTURE_CONSTRUCTOR = registerTool("structure_constructor",
            () -> new com.moonDark.structure.StructureConstructorBlock(toolProps()));
    public static final DeferredBlock<com.moonDark.structure.LootCacheBlock> LOOT_CACHE = registerTool("loot_cache",
            () -> new com.moonDark.structure.LootCacheBlock(toolProps()));
    public static final DeferredBlock<com.moonDark.structure.SpawnPointBlock> SPAWN_POINT = registerTool("spawn_point",
            () -> new com.moonDark.structure.SpawnPointBlock(toolProps().noOcclusion()));

    /** Ядро «Врат Склада» — забрать ресурсы владений в обычном мире (правки 4). */
    public static final DeferredBlock<StorageGateBlock> STORAGE_GATE = registerBlock("storage_gate",
            () -> new StorageGateBlock(Block.Properties.of().strength(5F, 1200F).requiresCorrectToolForDrops().lightLevel(s -> 9)
                    .sound(net.minecraft.world.level.block.SoundType.DEEPSLATE_TILES)));
}
