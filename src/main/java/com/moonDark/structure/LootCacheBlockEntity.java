package com.moonDark.structure;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moonDark.MoonDark;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.menu.LootCacheMenu;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Настройки тайника. Указана таблица — в данже встанет сундук, который разыграет её при первом открытии
 * (своё зерно у каждого). Таблица не указана — в сундук лягут ровно положенные сюда предметы. Из тех же
 * предметов одной кнопкой делается собственная таблица: она пишется в датапак мира
 * {@code datapacks/moon_dark_dungeons} и сразу подключается.
 */
public class LootCacheBlockEntity extends ToolBlockEntity implements StructureMarker, MenuProvider, Clearable {

    public static final int SLOTS = 27;
    public static final String PACK = "moon_dark_dungeons";
    /** Чем может стать тайник. */
    public static final List<Block> CONTAINERS = List.of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL);

    public String table = "";
    public int container;
    public int minRolls = 3, maxRolls = 6;
    private final SimpleContainer items = new SimpleContainer(SLOTS);

    public LootCacheBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LOOT_CACHE.get(), pos, state);
        items.addListener(c -> setChanged());
    }

    public SimpleContainer items() {
        return items;
    }

    @Override
    public void clearContent() {
        items.clearContent();
    }

    @Override
    public BlockState result(ServerLevel level) {
        BlockState state = CONTAINERS.get(container).defaultBlockState();
        var facing = getBlockState().getValue(ToolBlock.FACING);
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        return state.setValue(BlockStateProperties.FACING, facing);
    }

    @Override
    public CompoundTag resultNbt(ServerLevel level) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", CONTAINERS.get(container) == Blocks.BARREL ? "minecraft:barrel"
                : CONTAINERS.get(container) == Blocks.TRAPPED_CHEST ? "minecraft:trapped_chest" : "minecraft:chest");
        if (!table.isEmpty()) tag.putString("LootTable", table);
        else ContainerHelper.saveAllItems(tag, items.getItems(), level.registryAccess());
        return tag;
    }

    @Override
    public void edit(ServerPlayer player, CompoundTag tag) {
        ResourceLocation id = StructureConstructorBlockEntity.parseName(tag.getString("Table"));
        table = id == null ? "" : id.toString();
        container = Mth.clamp(tag.getInt("Container"), 0, CONTAINERS.size() - 1);
        minRolls = Mth.clamp(tag.getInt("Min"), 1, SLOTS);
        maxRolls = Mth.clamp(tag.getInt("Max"), minRolls, SLOTS);
        sync();
        switch (tag.getString("Action")) {
            case "export" -> export(player);
            case "convert" -> convert(player);
            default -> {
            }
        }
    }

    /** Превратить сразу, без сохранения структуры. */
    private void convert(ServerPlayer player) {
        ServerLevel server = (ServerLevel) level;
        BlockState state = result(server);
        CompoundTag nbt = resultNbt(server);
        if (nbt.contains("LootTable")) nbt.putLong("LootTableSeed", server.random.nextLong());
        player.closeContainer();
        items.clearContent(); // предметы переходят в сундук: из тайника они выпасть не должны
        server.setBlock(worldPosition, state, Block.UPDATE_ALL);
        var be = server.getBlockEntity(worldPosition);
        if (be != null) {
            be.loadWithComponents(nbt, server.registryAccess());
            be.setChanged();
        }
    }

    /** Записать предметы своей таблицей добычи: стопка — строка таблицы, число в стопке — наибольшее количество. */
    private void export(ServerPlayer player) {
        ResourceLocation id = ResourceLocation.tryParse(table);
        if (table.isEmpty() || id == null) {
            player.displayClientMessage(Component.translatable("gui.moon_dark.loot_cache.need_name"), true);
            return;
        }
        if (id.getNamespace().equals("minecraft")) {
            // Без своего пространства имён легко подменить ванильную таблицу во всём мире
            id = ResourceLocation.fromNamespaceAndPath("dungeon", id.getPath());
            table = id.toString();
            sync();
        }
        if (items.isEmpty()) {
            player.displayClientMessage(Component.translatable("gui.moon_dark.loot_cache.no_items"), true);
            return;
        }
        ServerLevel server = (ServerLevel) level;
        try {
            Path pack = server.getServer().getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
            Path file = pack.resolve("data").resolve(id.getNamespace()).resolve("loot_table").resolve(id.getPath() + ".json").normalize();
            if (!file.startsWith(pack)) return;
            Files.createDirectories(file.getParent());
            Path meta = pack.resolve("pack.mcmeta");
            if (!Files.exists(meta)) {
                Files.writeString(meta, "{\"pack\": {\"pack_format\": 48, \"description\": \"MoonDark: таблицы добычи данжей\"}}\n");
            }
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(tableJson(server)) + "\n");
        } catch (java.io.IOException e) {
            MoonDark.LOGGER.error("[Тайник] Таблица {} не записана", id, e);
            player.displayClientMessage(Component.translatable("gui.moon_dark.constructor.failed", String.valueOf(e.getMessage())), true);
            return;
        }
        server.getServer().getCommands().performPrefixedCommand(server.getServer().createCommandSourceStack().withSuppressedOutput(), "reload");
        player.displayClientMessage(Component.translatable("gui.moon_dark.loot_cache.exported", id.toString()), false);
    }

    public JsonObject tableJson(ServerLevel level) {
        JsonArray entries = new JsonArray();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (ItemStack stack : items.getItems()) {
            if (stack.isEmpty()) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("type", "minecraft:item");
            entry.addProperty("name", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            JsonArray functions = new JsonArray();
            if (stack.getCount() > 1) {
                JsonObject count = new JsonObject();
                count.addProperty("function", "minecraft:set_count");
                count.add("count", range(1, stack.getCount()));
                functions.add(count);
            }
            if (!stack.getComponentsPatch().isEmpty()) {
                JsonObject components = new JsonObject();
                components.addProperty("function", "minecraft:set_components");
                JsonElement patch = DataComponentPatch.CODEC.encodeStart(ops, stack.getComponentsPatch()).result().orElse(null);
                if (patch != null) {
                    components.add("components", patch);
                    functions.add(components);
                }
            }
            if (!functions.isEmpty()) entry.add("functions", functions);
            entries.add(entry);
        }
        JsonObject pool = new JsonObject();
        pool.add("rolls", range(minRolls, maxRolls));
        pool.add("entries", entries);
        JsonArray pools = new JsonArray();
        pools.add(pool);
        JsonObject out = new JsonObject();
        out.addProperty("type", "minecraft:chest");
        out.add("pools", pools);
        return out;
    }

    private static JsonObject range(int min, int max) {
        JsonObject r = new JsonObject();
        r.addProperty("type", "minecraft:uniform");
        r.addProperty("min", min);
        r.addProperty("max", max);
        return r;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Table", table);
        tag.putInt("Container", container);
        tag.putInt("Min", minRolls);
        tag.putInt("Max", maxRolls);
        ContainerHelper.saveAllItems(tag, items.getItems(), registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        table = tag.getString("Table");
        container = Mth.clamp(tag.getInt("Container"), 0, CONTAINERS.size() - 1);
        minRolls = Math.max(1, tag.contains("Min") ? tag.getInt("Min") : 3);
        maxRolls = Math.max(minRolls, tag.contains("Max") ? tag.getInt("Max") : 6);
        items.getItems().clear();
        ContainerHelper.loadAllItems(tag, items.getItems(), registries);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new LootCacheMenu(id, inventory, worldPosition, items);
    }
}
