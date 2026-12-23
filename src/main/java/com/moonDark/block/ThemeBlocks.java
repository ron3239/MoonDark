package com.moonDark.block;

import com.moonDark.item.Items;
import com.moonDark.item.ModCreativeTabs;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Строительные блоки пяти тем MoonDark (правки 4) по образцу Камня алтаря. Набор форм у всех тем один,
 * поэтому блоки заводятся циклом; облик, рецепты и названия пишет {@code tools/theme_blocks/gen.py}
 * — новую форму добавлять и там, и здесь. Список в пустом классе не нужен: {@link #init()} зовёт мод.
 */
public final class ThemeBlocks {

    /** Тема: палитра класса и материал (звук, цвет на карте). */
    public enum Theme {
        VOID(MapColor.TERRACOTTA_BLACK, SoundType.DEEPSLATE_BRICKS),
        CITADEL(MapColor.QUARTZ, SoundType.STONE),
        STAR(MapColor.TERRACOTTA_BLUE, SoundType.POLISHED_DEEPSLATE),
        GALLERY(MapColor.TERRACOTTA_BROWN, SoundType.NETHER_WOOD),
        PACT(MapColor.TERRACOTTA_GREEN, SoundType.TUFF_BRICKS);

        final MapColor color;
        final SoundType sound;

        Theme(MapColor color, SoundType sound) {
            this.color = color;
            this.sound = sound;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Form {
        BRICKS, BRICKS_STAIRS, BRICKS_SLAB, BRICKS_WALL, TILES, TILES_STAIRS, TILES_SLAB, PANEL, CHISELED, PILLAR, INLAY,
        PEDESTAL, CRYSTAL, LAMP, CORE, GRATE;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Map<Theme, Map<Form, DeferredBlock<? extends Block>>> ALL = new EnumMap<>(Theme.class);

    static {
        for (Theme theme : Theme.values()) {
            Map<Form, DeferredBlock<? extends Block>> set = new EnumMap<>(Form.class);
            ALL.put(theme, set);
            for (Form form : Form.values()) set.put(form, register(theme, form));
        }
        ModCreativeTabs.TABS.register("theme_blocks", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.moon_dark.theme_blocks"))
                .withTabsBefore(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.moonDark.MoonDark.MOD_ID, "moon_dark"))
                .icon(() -> new ItemStack(get(Theme.VOID, Form.CHISELED)))
                .displayItems((params, output) -> all().forEach(output::accept))
                .build());
    }

    private ThemeBlocks() {
    }

    public static void init() {
    }

    public static Block get(Theme theme, Form form) {
        return ALL.get(theme).get(form).get();
    }

    /** Все блоки по порядку тем. */
    public static List<Block> all() {
        List<Block> out = new ArrayList<>();
        ALL.values().forEach(set -> set.values().forEach(b -> out.add(b.get())));
        return out;
    }

    public static boolean isThemeItem(Item item) {
        if (!(item instanceof BlockItem block)) return false;
        return ALL.values().stream().anyMatch(set -> set.values().stream().anyMatch(b -> b.get() == block.getBlock()));
    }

    private static DeferredBlock<? extends Block> register(Theme theme, Form form) {
        Function<BlockBehaviour.Properties, ? extends Block> factory = switch (form) {
            case BRICKS_STAIRS -> p -> new StairBlock(get(theme, Form.BRICKS).defaultBlockState(), p);
            case TILES_STAIRS -> p -> new StairBlock(get(theme, Form.TILES).defaultBlockState(), p);
            case BRICKS_SLAB, TILES_SLAB -> SlabBlock::new;
            case BRICKS_WALL -> WallBlock::new;
            case PILLAR -> RotatedPillarBlock::new;
            case GRATE -> IronBarsBlock::new;
            case PEDESTAL -> PedestalBlock::new;
            default -> Block::new;
        };
        DeferredBlock<? extends Block> block = ModBlocks.BLOCKS.registerBlock(theme.id() + "_" + form.id(), factory, properties(theme, form));
        Items.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static BlockBehaviour.Properties properties(Theme theme, Form form) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(theme.color).strength(2.5F, 9F)
                .requiresCorrectToolForDrops().sound(theme.sound);
        return switch (form) {
            case CRYSTAL -> p.sound(SoundType.AMETHYST).lightLevel(s -> 9);
            case LAMP -> p.lightLevel(s -> 15);
            case CORE -> p.lightLevel(s -> 11);
            case CHISELED, INLAY, PILLAR -> p.lightLevel(s -> 4);
            case PEDESTAL -> p.lightLevel(s -> 6).noOcclusion();
            case GRATE -> p.sound(SoundType.METAL).noOcclusion();
            default -> p;
        };
    }

    /** Постамент: основание, ножка со светящимся поясом и плита — видно со всех сторон. */
    public static class PedestalBlock extends Block {

        private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(
                box(1, 0, 1, 15, 3, 15), box(3, 3, 3, 13, 4, 13), box(4.5, 4, 4.5, 11.5, 11, 11.5), box(3, 11, 3, 13, 13, 13), box(1, 13, 1, 15, 16, 15));

        public PedestalBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected net.minecraft.world.phys.shapes.VoxelShape getShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
                                                                      net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
            return SHAPE;
        }
    }
}
