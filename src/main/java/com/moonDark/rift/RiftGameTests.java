package com.moonDark.rift;

import com.moonDark.MoonDark;
import com.moonDark.army.ShadowConversion;
import com.moonDark.army.Warriors;
import com.moonDark.block.ModBlocks;
import com.moonDark.entity.ModEntities;
import com.moonDark.structure.StructureConstructorBlockEntity;
import com.moonDark.structure.StructureJobs;
import com.moonDark.structure.StructureVolume;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Разломы: комнаты трёх тем проходят через Конструктор и собираются в подземелья; конструкты и тени враждуют. */
@GameTestHolder(MoonDark.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RiftGameTests {

    private static final String PLATFORM = "gametest/platform_5x5";
    /** Сюда Конструктор сохраняет комнаты; забирает их tools/rift_rooms/import_constructor.py. */
    private static final String EXPORT = "rift_constructor/";

    private RiftGameTests() {
    }

    private static List<ResourceLocation> rooms(ServerLevel level) {
        return level.getServer().getResourceManager().listResources("structure/rift", id -> id.getPath().endsWith(".nbt")
                        && id.getNamespace().equals(MoonDark.MOD_ID)).keySet().stream()
                .map(id -> id.withPath(p -> p.substring("structure/".length(), p.length() - 4))).sorted().toList();
    }

    private static StructureVolume read(ServerLevel level, ResourceLocation id) {
        try (InputStream in = StructureJobs.open(level.getServer(), id)) {
            return StructureVolume.read(in);
        } catch (Exception e) {
            throw new IllegalStateException("Не читается " + id, e);
        }
    }

    /** Каждая комната: Конструктор ставит её в мир, сохраняет под другим именем, файл совпадает с исходным блок в блок. */
    @GameTest(template = PLATFORM, timeoutTicks = 12000, batch = "rift_rooms")
    public static void riftRoomsThroughConstructor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2)).above(60);
        level.setBlock(at, ModBlocks.STRUCTURE_CONSTRUCTOR.get().defaultBlockState(), 2);
        StructureConstructorBlockEntity be = (StructureConstructorBlockEntity) level.getBlockEntity(at);
        be.air = false;
        List<ResourceLocation> rooms = rooms(level);
        helper.assertTrue(rooms.size() >= 51, "Комнат трёх тем: " + rooms.size());
        GameTestSequence seq = helper.startSequence();
        for (ResourceLocation id : rooms) {
            ResourceLocation copy = id.withPath(p -> EXPORT + p.substring("rift/".length()));
            seq.thenExecute(() -> {
                StructureVolume source = read(level, id);
                helper.assertTrue(source.unknown == 0, "Неизвестные блоки в " + id + ": " + source.unknown);
                be.size = source.size();
                be.offset = new BlockPos(1, 0, 1);
                StructureJobs.load(null, be, id);
            }).thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Ставится " + id)).thenExecute(() -> StructureJobs.save(null, be, copy))
                    .thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Сохраняется " + id)).thenExecute(() -> {
                        same(helper, id, read(level, id), read(level, copy));
                        StructureJobs.undo(null, be);
                    }).thenWaitUntil(() -> helper.assertTrue(!StructureJobs.busy(), "Убирается " + id));
        }
        seq.thenSucceed();
    }

    private static void same(GameTestHelper helper, ResourceLocation id, StructureVolume a, StructureVolume b) {
        helper.assertTrue(a.size().equals(b.size()) && a.count() == b.count(), id + ": блоков " + a.count() + " → " + b.count());
        for (int i = 0; i < a.cells.length; i++) {
            BlockState was = a.cells[i] == StructureVolume.VOID ? null : a.palette.get(a.cells[i]);
            BlockState now = b.cells[i] == StructureVolume.VOID ? null : b.palette.get(b.cells[i]);
            helper.assertTrue(was == now, id + ", клетка " + i + ": " + was + " → " + now);
            CompoundTag tag = a.nbt.get(i);
            if (tag == null) continue;
            for (String key : List.of("id", "metadata", "name", "target", "pool", "final_state", "joint")) {
                helper.assertTrue(tag.getString(key).equals(b.nbt.get(i).getString(key)), id + ": " + key + " " + tag + " → " + b.nbt.get(i));
            }
        }
    }

    /** У каждой темы свои комнаты; сборка каждый раз с одним залом босса, нужным числом боевых комнат и разная. */
    @GameTest(template = PLATFORM, timeoutTicks = 2400, batch = "rift_build")
    public static void everyThemeBuildsItsOwnDungeon(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<RiftTheme, Set<BlockState>> blocks = new HashMap<>();
        for (RiftTheme theme : RiftTheme.values()) {
            helper.assertTrue(RiftJigsaw.supports(level, theme), "Нет комнат темы " + theme);
            Set<String> plans = new HashSet<>();
            for (int i = 0; i < 3; i++) {
                BlockPos start = helper.absolutePos(BlockPos.ZERO).offset(1500 + 600 * i, 0, 1500 + 700 * theme.ordinal()).atY(100);
                int depth = 1 + i * 2;
                List<RiftRoom> rooms = RiftDungeon.debugBuild(level, theme, depth, start, 700 + theme.ordinal() * 10 + i);
                long combat = rooms.stream().filter(r -> r.kind == RiftRoom.Kind.COMBAT || r.kind == RiftRoom.Kind.VAULT).count();
                helper.assertTrue(rooms.stream().filter(RiftRoom::boss).count() == 1, theme + ": залов босса не один");
                helper.assertTrue(rooms.getFirst().template() != null, theme + ": вместо комнат — линейная раскладка");
                helper.assertTrue(combat >= RiftDungeon.roomCount(depth) && combat <= RiftDungeon.roomCount(depth) + 2,
                        theme + ", глубина " + depth + ": боевых " + combat + ", нужно " + RiftDungeon.roomCount(depth));
                RiftRoom boss = rooms.stream().filter(RiftRoom::boss).findFirst().orElseThrow();
                helper.assertTrue(boss.bossSpot != null && boss.exitSpot != null && boss.chests.size() >= 4, theme + ": метки зала босса");
                StringBuilder plan = new StringBuilder();
                for (RiftRoom room : rooms) {
                    plan.append(room.template()).append(room.box.minX() - start.getX()).append(',').append(room.box.minZ() - start.getZ()).append(';');
                    if (room.kind.fights()) helper.assertTrue(room.spawns.size() >= 4, theme + "/" + room.template() + ": меток мобов " + room.spawns.size());
                }
                plans.add(plan.toString());
                var b = boss.box;
                Set<BlockState> used = blocks.computeIfAbsent(theme, t -> new HashSet<>());
                for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) used.add(level.getBlockState(p));
                RiftDungeon.debugClear(level, rooms, start);
            }
            helper.assertTrue(plans.size() == 3, theme + ": подземелья повторяются");
        }
        // Наборы блоков залов боссов почти не пересекаются (воздух, цепи и золото не в счёт)
        for (RiftTheme a : RiftTheme.values()) {
            for (RiftTheme b : RiftTheme.values()) {
                if (a.ordinal() >= b.ordinal()) continue;
                Set<BlockState> common = new HashSet<>(blocks.get(a));
                common.retainAll(blocks.get(b));
                helper.assertTrue(common.size() <= 4, a + " и " + b + " похожи: " + common);
            }
        }
        helper.succeed();
    }

    /** У каждого вида сундука на каждой стадии и в каждой теме есть своя таблица, и она не пустая. */
    @GameTest(template = PLATFORM)
    public static void riftChestsHaveLoot(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, helper.absolutePos(BlockPos.ZERO).getCenter())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        for (RiftTheme theme : RiftTheme.values()) {
            for (RiftStage stage : RiftStage.values()) {
                for (RiftDungeon.Loot loot : RiftDungeon.Loot.values()) {
                    var key = loot.table(theme, stage.ordinal());
                    var items = level.getServer().reloadableRegistries().getLootTable(key).getRandomItems(params);
                    helper.assertTrue(items.size() >= 3, key.location() + ": предметов " + items.size());
                }
            }
        }
        helper.assertTrue(RiftDungeon.lootTier(RiftStage.CLEFT, 1, level.random) == 2, "Глубина I не поднимает ступень");
        helper.succeed();
    }

    /** Дикий Клинковик сам выбирает целью теневого и ранит его; диких между собой не ссорит даже случайный удар. */
    @GameTest(template = PLATFORM)
    public static void klinkovikFightsItsShadow(GameTestHelper helper) {
        helper.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        Player owner = helper.makeMockPlayer(GameType.CREATIVE);
        Mob wild = helper.spawn(ModEntities.KLINKOVIK.get(), new BlockPos(3, 2, 3));
        Mob friend = helper.spawn(ModEntities.KLINKOVIK.get(), new BlockPos(3, 2, 1));
        friend.doHurtTarget(wild);
        seek(wild);
        helper.assertTrue(wild.getTarget() == null, "Свой — не цель: " + wild.getTarget());
        Mob shadow = (Mob) ShadowConversion.convert(helper.spawn(ModEntities.KLINKOVIK.get(), new BlockPos(1, 2, 1)), owner);
        helper.assertTrue(Warriors.isWarrior(shadow) && shadow.getType() == ModEntities.KLINKOVIK.get(), "Теневой Клинковик");
        seek(wild);
        helper.assertTrue(wild.getTarget() == shadow, "Цель дикого — теневой: " + wild.getTarget());
        float health = shadow.getHealth();
        helper.assertTrue(wild.doHurtTarget(shadow) && shadow.getHealth() < health, "Теневой ранен: " + shadow.getHealth() + " из " + health);
        shadow.discard();
        helper.succeed();
    }

    /** Прокрутить выбор цели: он срабатывает не каждый такт. */
    private static void seek(Mob mob) {
        for (int i = 0; i < 300 && mob.getTarget() == null; i++) {
            mob.getSensing().tick();
            mob.targetSelector.tick();
        }
    }
}
