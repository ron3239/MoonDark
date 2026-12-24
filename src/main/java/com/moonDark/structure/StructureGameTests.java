package com.moonDark.structure;

import com.moonDark.MoonDark;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.StorageGateBlock;
import com.moonDark.block.StorageGateStructure;
import com.moonDark.block.ThemeBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Инструменты строителя: файл структуры, сохранение и загрузка с поворотом и отменой, блоки данжа, Врата, блоки тем. */
@GameTestHolder(MoonDark.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StructureGameTests {

    private static final String PLATFORM = "gametest/platform_5x5";

    private StructureGameTests() {
    }

    @GameTest(template = PLATFORM)
    public static void structureFileRoundTrip(GameTestHelper helper) throws Exception {
        StructureVolume v = new StructureVolume(100, 3, 70); // шире ванильных 48
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putString("LootTable", "minecraft:chests/simple_dungeon");
        v.set(v.index(99, 2, 69), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST), tag);
        v.set(v.index(0, 0, 0), Blocks.STONE.defaultBlockState(), null);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        v.write(bytes);
        StructureVolume r = StructureVolume.read(new ByteArrayInputStream(bytes.toByteArray()));
        helper.assertTrue(r.size().equals(new Vec3i(100, 3, 70)) && r.count() == 2, "Размер и число блоков");
        helper.assertTrue(r.palette.get(r.cells[r.index(99, 2, 69)]).getValue(ChestBlock.FACING) == Direction.WEST, "Состояние блока");
        helper.assertTrue(r.nbt.get(r.index(99, 2, 69)).equals(tag), "NBT блока");
        // Тот же файл читает ваниль
        var vanilla = helper.getLevel().getStructureManager().readStructure(net.minecraft.nbt.NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()),
                net.minecraft.nbt.NbtAccounter.unlimitedHeap()));
        helper.assertTrue(vanilla.getSize().equals(new Vec3i(100, 3, 70)), "Ванильный шаблон: " + vanilla.getSize());
        helper.succeed();
    }

    /** Область 3 × 3 × 3 с Тайником и Точкой моба → файл → загрузка с поворотом → отмена. */
    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void constructorSavesLoadsAndUndoes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2)).above(40);
        BlockPos src = at.offset(1, 0, 1), dst = at.offset(-8, 0, -8);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-10, -2, -10), at.offset(6, 6, 6))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(src, Blocks.STONE_BRICKS.defaultBlockState(), 2);
        level.setBlock(src.offset(2, 0, 0), ModBlocks.LOOT_CACHE.get().defaultBlockState().setValue(ToolBlock.FACING, Direction.NORTH), 2);
        level.setBlock(src.offset(0, 0, 2), ModBlocks.SPAWN_POINT.get().defaultBlockState(), 2);
        level.setBlock(src.offset(0, 2, 0), Blocks.SAND.defaultBlockState(), 2 | 16);
        ((LootCacheBlockEntity) level.getBlockEntity(src.offset(2, 0, 0))).table = "minecraft:chests/simple_dungeon";
        SpawnPointBlockEntity spawn = (SpawnPointBlockEntity) level.getBlockEntity(src.offset(0, 0, 2));
        spawn.mob = "minecraft:cow";
        spawn.replacement = "minecraft:gold_block";
        // На месте загрузки уже стоит сундук с алмазом: после отмены он должен вернуться целым
        level.setBlock(dst, Blocks.CHEST.defaultBlockState(), 2);
        ((ChestBlockEntity) level.getBlockEntity(dst)).setItem(0, new ItemStack(Items.DIAMOND, 5));

        level.setBlock(at, ModBlocks.STRUCTURE_CONSTRUCTOR.get().defaultBlockState(), 2);
        StructureConstructorBlockEntity be = (StructureConstructorBlockEntity) level.getBlockEntity(at);
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "gametest_tmp/round");
        be.size = new Vec3i(3, 3, 3);
        be.offset = src.subtract(at);
        AABB area = new AABB(dst).inflate(6);
        helper.startSequence()
                .thenExecute(() -> StructureJobs.save(null, be, id))
                .thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Сохранение идёт"))
                .thenExecute(() -> {
                    be.offset = dst.subtract(at);
                    be.rotation = Rotation.CLOCKWISE_90;
                    StructureJobs.load(null, be, id);
                })
                .thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Загрузка идёт"))
                .thenExecute(() -> {
                    // Поворот на 90°: (x, z) → (2 − z, x)
                    helper.assertTrue(level.getBlockState(dst.offset(2, 0, 0)).is(Blocks.STONE_BRICKS), "Кирпич: " + level.getBlockState(dst.offset(2, 0, 0)));
                    var chest = level.getBlockState(dst.offset(2, 0, 2));
                    helper.assertTrue(chest.is(Blocks.CHEST) && chest.getValue(ChestBlock.FACING) == Direction.EAST, "Тайник стал повёрнутым сундуком: " + chest);
                    CompoundTag nbt = level.getBlockEntity(dst.offset(2, 0, 2)).saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(nbt.getString("LootTable").equals("minecraft:chests/simple_dungeon") && nbt.getLong("LootTableSeed") != 0, "Таблица и своё зерно: " + nbt);
                    helper.assertTrue(level.getBlockState(dst).is(Blocks.GOLD_BLOCK), "Точка моба стала блоком: " + level.getBlockState(dst));
                    helper.assertTrue(level.getBlockState(dst.offset(2, 2, 0)).is(Blocks.SAND), "Песок на месте");
                    var cows = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, area);
                    helper.assertTrue(cows.size() == 1 && cows.getFirst().getY() >= dst.getY() + 0.9, "Одна корова на блоке: " + cows.size());
                    helper.assertTrue(level.getEntities(EntityType.ITEM, area, e -> true).isEmpty(), "Ничего не выпало");
                    StructureJobs.undo(null, be);
                })
                .thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Отмена идёт"))
                .thenExecute(() -> {
                    helper.assertTrue(level.getBlockEntity(dst) instanceof ChestBlockEntity c && c.getItem(0).getCount() == 5, "Прежний сундук вернулся с алмазами");
                    helper.assertTrue(level.getBlockState(dst.offset(2, 0, 0)).isAir(), "Остальное убрано");
                    helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, area).isEmpty(), "Моб убран");
                    try {
                        java.nio.file.Files.deleteIfExists(level.getStructureManager().createAndValidatePathToGeneratedStructure(id, ".nbt"));
                    } catch (java.io.IOException ignored) {
                        // временный файл проверки
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void lootTableFromItems(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(at, ModBlocks.LOOT_CACHE.get().defaultBlockState(), 2);
        LootCacheBlockEntity be = (LootCacheBlockEntity) level.getBlockEntity(at);
        be.items().setItem(0, new ItemStack(Items.EMERALD, 12));
        ItemStack named = new ItemStack(Items.IRON_SWORD);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Клинок склепа"));
        be.items().setItem(5, named);
        var ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var table = net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.parse(ops, be.tableJson(level));
        helper.assertTrue(table.result().isPresent(), "Таблица разбирается игрой: " + table.error());
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, at.getCenter())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        boolean sword = false;
        for (int i = 0; i < 40; i++) {
            for (ItemStack s : table.getOrThrow().getRandomItems(params, i + 1L)) {
                helper.assertTrue(s.is(Items.EMERALD) && s.getCount() <= 12 || s.is(Items.IRON_SWORD), "Только свои предметы: " + s);
                sword |= s.is(Items.IRON_SWORD) && s.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
            }
        }
        helper.assertTrue(sword, "Имя предмета сохранилось");
        be.items().clearContent();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void storageGateForms(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockPos core = helper.absolutePos(new BlockPos(2, 2, 2)).above(12 + facing.get2DDataValue() * 8);
            level.setBlock(core, ModBlocks.STORAGE_GATE.get().defaultBlockState().setValue(StorageGateBlock.FACING, facing), 2);
            helper.assertTrue(!StorageGateStructure.formed(level, core, facing), "Без арки не собраны");
            StorageGateStructure.build(level, core, facing);
            helper.assertTrue(StorageGateStructure.formed(level, core, facing), "Арка собрана: " + facing);
            level.setBlock(core.above(2), Blocks.STONE.defaultBlockState(), 2);
            helper.assertTrue(!StorageGateStructure.formed(level, core, facing), "Проём занят");
        }
        helper.succeed();
    }

    /** Воронка под ядром Врат берёт только выбранный ресурс, склад и плата сходятся; закрытый выход ничего не отдаёт. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void hopperTakesFromStorageGate(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(2, 2, 2)).above(60);
        level.setBlock(core, ModBlocks.STORAGE_GATE.get().defaultBlockState().setValue(StorageGateBlock.FACING, Direction.NORTH), 3);
        StorageGateStructure.build(level, core, Direction.NORTH);
        level.setBlock(core.below(), Blocks.HOPPER.defaultBlockState(), 3);
        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var gate = (com.moonDark.block.StorageGateBlockEntity) level.getBlockEntity(core);
        gate.setOwner(owner);
        var storage = com.moonDark.domain.DomainManager.get(level.getServer()).plotFor(owner.getUUID()).storage;
        storage.addGoods(Items.EMERALD, 20);
        storage.addGoods(Items.DIAMOND, 7);
        storage.add(com.moonDark.domain.DomainResource.DARK_MATTER, 50, 100000);
        long fuel = storage.get(com.moonDark.domain.DomainResource.DARK_MATTER);
        var hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(core.below());
        helper.startSequence().thenIdle(30).thenExecute(() -> {
            helper.assertTrue(gate.formed(), "Врата собраны с воронкой под ядром");
            helper.assertTrue(hopper.isEmpty(), "Выход закрыт — воронка пуста");
            CompoundTag tag = new CompoundTag();
            tag.putString("Export", "minecraft:emerald");
            gate.edit(null, tag);
        }).thenIdle(50).thenExecute(() -> {
            int got = hopper.countItem(Items.EMERALD);
            helper.assertTrue(got >= 4 && hopper.countItem(Items.DIAMOND) == 0, "В воронке изумруды: " + got);
            helper.assertTrue(storage.goods(Items.EMERALD) + got == 20 && storage.goods(Items.DIAMOND) == 7, "Склад сходится: " + storage.goods(Items.EMERALD));
            long fees = fuel - storage.get(com.moonDark.domain.DomainResource.DARK_MATTER);
            helper.assertTrue(fees * com.moonDark.domain.DomainTransfer.ITEMS_PER_FEE == got + gate.prepaid(), "Плата: " + fees + ", наперёд " + gate.prepaid());
            CompoundTag tag = new CompoundTag();
            tag.putString("Export", "");
            gate.edit(null, tag);
            hopper.clearContent();
            // Алмаз — ресурс владений: его Врата берут из запаса ресурса, а не из товаров
            storage.add(com.moonDark.domain.DomainResource.DIAMOND, 10, 100000);
        }).thenIdle(30).thenExecute(() -> {
            helper.assertTrue(hopper.isEmpty(), "Закрыли — больше не идёт");
            for (String id : new String[]{"minecraft:emerald", "minecraft:gold_ingot", "minecraft:diamond", "minecraft:gold_ingot"}) {
                CompoundTag tag = new CompoundTag();
                tag.putString("Export", id);
                gate.edit(null, tag);
            }
            helper.assertTrue(gate.exports().equals(java.util.List.of(Items.EMERALD, Items.DIAMOND)), "Повторный щелчок снимает выбор: " + gate.exports());
        }).thenIdle(50).thenExecute(() -> {
            int emeralds = hopper.countItem(Items.EMERALD), diamonds = hopper.countItem(Items.DIAMOND);
            helper.assertTrue(emeralds >= 2 && diamonds >= 2 && Math.abs(emeralds - diamonds) <= 1, "Два предмета идут по очереди: " + emeralds + " и " + diamonds);
        }).thenSucceed();
    }

    /** Воронка под Передатчиком третьей ступени вместо среднего камня: ступень на месте, берёт только из выхода. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void hopperTakesFromTransmitter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(2, 2, 2)).above(70);
        level.setBlock(core, ModBlocks.TRANSMITTER.get().defaultBlockState(), 3);
        com.moonDark.block.TransmitterStructure.build(level, core, 3);
        level.setBlock(core.below(), Blocks.HOPPER.defaultBlockState(), 3);
        helper.assertTrue(com.moonDark.block.TransmitterStructure.tier(level, core) == 3, "Ступень с воронкой: " + com.moonDark.block.TransmitterStructure.tier(level, core));
        var be = (com.moonDark.block.TransmitterBlockEntity) level.getBlockEntity(core);
        be.input().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 9));
        CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
        var out = new net.neoforged.neoforge.items.ItemStackHandler(com.moonDark.block.TransmitterBlockEntity.SLOTS);
        out.setStackInSlot(0, new ItemStack(Items.EMERALD, 3));
        tag.put("Output", out.serializeNBT(level.registryAccess()));
        be.loadWithComponents(tag, level.registryAccess());
        var hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(core.below());
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertTrue(hopper.countItem(Items.EMERALD) == 3 && hopper.countItem(Items.IRON_INGOT) == 0, "В воронке только выданное: " + hopper.countItem(Items.EMERALD));
            helper.assertTrue(be.input().getStackInSlot(0).getCount() == 9, "Отправляемое на месте");
        }).thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void themeBlocksAreComplete(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var recipes = level.getRecipeManager().getRecipes();
        for (Block block : ThemeBlocks.all()) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            helper.assertTrue(block.asItem() != Items.AIR, "Предмет: " + id);
            helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "Кирка: " + id);
            var table = level.getServer().reloadableRegistries().getLootTable(block.getLootTable());
            helper.assertTrue(table != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "Добыча: " + id);
            helper.assertTrue(recipes.stream().anyMatch(r -> r.value().getResultItem(level.registryAccess()).is(block.asItem())), "Рецепт: " + id);
        }
        helper.assertTrue(ThemeBlocks.all().size() == 80, "Блоков: " + ThemeBlocks.all().size());
        helper.succeed();
    }
}
