package com.moonDark.rift;

import com.moonDark.MoonDark;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Подземелье разлома из комнат-шаблонов (этап 4.2, правки 7): ванильная Jigsaw-сборка из пулов
 * {@code data/moon_dark/worldgen/template_pool/rift/<тема>/}. Комнаты чередуются с коридорами;
 * пересечения исключает сама сборка, конец — глубина сборки и пустой запасной пул (непристыкованный
 * проход остаётся стеной). Зал босса не входит в пул комнат: после сборки он пристыковывается к
 * свободному проходу коридора, самому дальнему от начала (по связям), без пересечений; тупиковые
 * коридоры после этого убираются. Каждая сборка
 * проверяется до постройки: зал босса встал и боевых комнат нужное число; иначе — следующее зерно.
 * Блоки ставятся только у принятой сборки.
 */
public final class RiftJigsaw {

    /** Сколько сборок пробовать, прежде чем взять лучшую из неподходящих. */
    static final int ATTEMPTS = 40;
    /** Предел времени на все попытки: дольше — берётся лучшая из готовых. */
    static final long BUDGET_NANOS = 2_500_000_000L;
    /** Дальше этого от начала сборка не растёт (в блоках). */
    static final int MAX_DISTANCE = 120;
    /** Предел глубины сборки (нечётный, см. {@link #build}). */
    static final int MAX_DEPTH = 13;
    private static final ResourceLocation DOOR = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "door");
    private static final ResourceLocation START = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "start");

    private RiftJigsaw() {
    }

    /** Есть ли у темы пулы комнат (у всех трёх; без них — запасная линейная раскладка). */
    static boolean supports(ServerLevel level, RiftTheme theme) {
        return level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).containsKey(startPool(theme));
    }

    private static ResourceKey<StructureTemplatePool> startPool(RiftTheme theme) {
        return ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "rift/" + theme.id() + "/start"));
    }

    /** Итог сборки: помещения по порядку (родитель раньше потомка) и взгляд в начале. */
    record Result(List<RiftRoom> rooms, float startYaw, int combat, int bosses, int attempt) {
    }

    private record Door(BlockPos pos, Direction facing, int piece) {
    }

    private record Plan(List<PoolElementStructurePiece> pieces, List<RiftRoom> rooms, List<Door> doors,
                        Map<Integer, List<int[]>> links, int combat, int bosses) {
    }

    /**
     * Собрать и построить подземелье с началом в {@code start} (ноги игрока).
     *
     * @return null — сборка не удалась (нет пулов или ни одной сборки с залом босса)
     */
    @Nullable
    static Result build(ServerLevel level, RiftInstance instance, BlockPos start, int targetCombat) {
        var registry = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        Optional<Holder.Reference<StructureTemplatePool>> pool = registry.getHolder(startPool(instance.theme));
        if (pool.isEmpty()) return null;
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        StructureTemplateManager templates = level.getStructureManager();
        // Глубина сборки подстраивается: мало боевых комнат — глубже, много — мельче (ветвление быстро
        // множит комнаты, большая глубина ещё и долго перебирает пересечения). Глубина всегда нечётная:
        // начало — 0, коридоры — нечётные, комнаты — чётные; сборка должна кончаться коридорами, иначе
        // залу босса не к чему пристыковаться
        int maxDepth = targetCombat <= 3 ? 5 : targetCombat <= 8 ? 7 : 9;
        long t0 = System.nanoTime();
        Plan best = null;
        int bestScore = Integer.MAX_VALUE, bestAttempt = -1, bestDepth = maxDepth;
        for (int attempt = 0; attempt < ATTEMPTS && System.nanoTime() - t0 < BUDGET_NANOS; attempt++) {
            long seed = level.getSeed() ^ (instance.id * 0x9E3779B97F4A7C15L) ^ (attempt * 0x632BE59BD9B4E019L) ^ level.getGameTime();
            Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                    generator.getBiomeSource(), level.getChunkSource().randomState(), templates, seed, new ChunkPos(start), level, b -> true);
            // Кусок встаёт на высоту «точка − 1» (ванильный getGroundLevelDelta = 1): пол начала — под ногами
            Optional<Structure.GenerationStub> stub = JigsawPlacement.addPieces(context, pool.get(), Optional.of(START), maxDepth, start.above(),
                    false, Optional.empty(), MAX_DISTANCE, PoolAliasLookup.EMPTY, JigsawStructure.DEFAULT_DIMENSION_PADDING,
                    JigsawStructure.DEFAULT_LIQUID_SETTINGS);
            if (stub.isEmpty()) continue;
            List<PoolElementStructurePiece> pieces = new ArrayList<>();
            for (StructurePiece piece : stub.get().getPiecesBuilder().build().pieces()) {
                if (piece instanceof PoolElementStructurePiece p) pieces.add(p);
            }
            if (!attachBoss(level, templates, instance.theme, pieces)) continue; // рано кончилась тупиком — другое зерно
            pruneDeadEnds(templates, pieces, level);
            Plan plan = analyze(templates, pieces, level);
            // Ровно один зал босса; число боевых комнат — от нужного до нужного + 2
            int score = (plan.bosses == 1 ? 0 : 1000) + Math.abs(plan.combat - targetCombat) * 10
                    + (plan.combat < targetCombat ? 50 : 0) + (plan.combat > targetCombat + 2 ? 20 : 0);
            if (score < bestScore) {
                best = plan;
                bestScore = score;
                bestAttempt = attempt;
                bestDepth = maxDepth;
            }
            if (plan.bosses == 1 && plan.combat >= targetCombat && plan.combat <= targetCombat + 2) break;
            if (plan.combat < targetCombat) maxDepth = Math.min(maxDepth + 2, MAX_DEPTH);
            else if (plan.combat > targetCombat + 2) maxDepth = Math.max(maxDepth - 2, 3);
        }
        if (best == null || best.bosses != 1) {
            MoonDark.LOGGER.warn("Разлом #{}: Jigsaw-сборка без зала босса за {} попыток — линейная раскладка", instance.id, ATTEMPTS);
            return null;
        }
        long t1 = System.nanoTime();
        place(level, generator, best);
        long t2 = System.nanoTime();
        furnish(level, instance.theme, instance.depth, best);
        float yaw = startYaw(best);
        MoonDark.LOGGER.info("Разлом #{}: сборка {} кусков (боевых {}, нужно {}) с попытки {}, глубина {}, за {} мс (подбор {}, постройка {}, убранство {})", instance.id,
                best.pieces.size(), best.combat, targetCombat, bestAttempt + 1, bestDepth, (System.nanoTime() - t0) / 1_000_000,
                (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (System.nanoTime() - t2) / 1_000_000);
        return new Result(best.rooms, yaw, best.combat, best.bosses, bestAttempt);
    }

    /** Разобрать сборку: вид помещения и метки — из шаблона, проходы — из jigsaw-блоков, связи — по соседству. */
    private static Plan analyze(StructureTemplateManager templates, List<PoolElementStructurePiece> pieces, ServerLevel level) {
        List<RiftRoom> rooms = new ArrayList<>();
        List<Door> doors = new ArrayList<>();
        Map<BlockPos, Door> byPos = new HashMap<>();
        int combat = 0, bosses = 0;
        for (int i = 0; i < pieces.size(); i++) {
            PoolElementStructurePiece piece = pieces.get(i);
            StructurePoolElement element = piece.getElement();
            BoundingBox box = piece.getBoundingBox();
            RiftRoom.Kind kind = RiftRoom.Kind.PASSAGE;
            List<StructureTemplate.StructureBlockInfo> markers = element instanceof SinglePoolElement single
                    ? single.getDataMarkers(templates, piece.getPosition(), piece.getRotation(), true) : List.of();
            for (StructureTemplate.StructureBlockInfo info : markers) {
                String meta = info.nbt() == null ? "" : info.nbt().getString("metadata");
                if (meta.startsWith("kind:")) kind = kindOf(meta.substring(5));
            }
            RiftRoom room = new RiftRoom(i, kind, box);
            // «Single[Left[moon_dark:rift/castellan/hall_great]]» → «hall_great»
            room.template = element.toString().replaceAll(".*/([a-z0-9_]+)\\]+$", "$1");
            for (StructureTemplate.StructureBlockInfo info : markers) {
                String meta = info.nbt() == null ? "" : info.nbt().getString("metadata");
                switch (meta) {
                    case "mob" -> room.spawns.add(info.pos());
                    case "chest" -> room.chests.add(info.pos());
                    case "boss" -> room.bossSpot = info.pos();
                    case "exit" -> room.exitSpot = info.pos();
                    default -> {
                    }
                }
            }
            if (kind == RiftRoom.Kind.COMBAT || kind == RiftRoom.Kind.VAULT) combat++;
            if (kind == RiftRoom.Kind.BOSS) bosses++;
            rooms.add(room);
            for (StructureTemplate.StructureBlockInfo info : element.getShuffledJigsawBlocks(templates, piece.getPosition(),
                    piece.getRotation(), level.random)) {
                if (info.nbt() == null || !DOOR.toString().equals(info.nbt().getString("name"))) continue;
                Door door = new Door(info.pos(), JigsawBlock.getFrontFacing(info.state()), i);
                doors.add(door);
                byPos.put(door.pos, door);
            }
        }
        // Пара проходов: лицом друг к другу вплотную, в разных кусках
        Map<Integer, List<int[]>> links = new HashMap<>();
        for (Door door : doors) {
            Door other = byPos.get(door.pos.relative(door.facing));
            if (other == null || other.piece == door.piece || other.facing != door.facing.getOpposite()) continue;
            links.computeIfAbsent(door.piece, k -> new ArrayList<>()).add(new int[]{doors.indexOf(door), other.piece});
            // Выход вглубь: к куску, построенному позже (сборка идёт от начала)
            if (other.piece > door.piece) rooms.get(door.piece).gates.add(new RiftRoom.Gate(door.pos, door.facing));
        }
        return new Plan(pieces, rooms, doors, links, combat, bosses);
    }

    /**
     * Пристыковать зал босса к свободному проходу коридора, самому дальнему от начала по связям.
     * Поворот подбирается так, чтобы проход зала смотрел навстречу; зал не должен задевать другие куски.
     */
    private static boolean attachBoss(ServerLevel level, StructureTemplateManager templates, RiftTheme theme,
                                      List<PoolElementStructurePiece> pieces) {
        var registry = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        var bossPool = registry.getOptional(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "rift/" + theme.id() + "/boss"));
        if (bossPool.isEmpty()) return false;
        List<StructurePoolElement> elements = bossPool.get().getShuffledTemplates(level.random);
        if (elements.isEmpty()) return false;
        StructurePoolElement boss = elements.get(0);
        Plan plan = analyze(templates, pieces, level);
        // Расстояние по связям от начала
        int[] dist = new int[pieces.size()];
        java.util.Arrays.fill(dist, -1);
        dist[0] = 0;
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>(List.of(0));
        while (!queue.isEmpty()) {
            int at = queue.poll();
            for (int[] link : plan.links.getOrDefault(at, List.of())) {
                if (dist[link[1]] < 0) {
                    dist[link[1]] = dist[at] + 1;
                    queue.add(link[1]);
                }
            }
        }
        java.util.Set<Integer> connected = new java.util.HashSet<>();
        for (List<int[]> links : plan.links.values()) for (int[] link : links) connected.add(link[0]);
        List<Integer> open = new ArrayList<>();
        for (int i = 0; i < plan.doors.size(); i++) {
            Door door = plan.doors.get(i);
            if (!connected.contains(i) && plan.rooms.get(door.piece).kind == RiftRoom.Kind.PASSAGE && dist[door.piece] >= 0) open.add(i);
        }
        open.sort((a, b) -> Integer.compare(dist[plan.doors.get(b).piece], dist[plan.doors.get(a).piece]));
        for (int i : open) {
            Door door = plan.doors.get(i);
            BlockPos target = door.pos.relative(door.facing);
            for (net.minecraft.world.level.block.Rotation rotation : net.minecraft.world.level.block.Rotation.values()) {
                for (StructureTemplate.StructureBlockInfo info : boss.getShuffledJigsawBlocks(templates, BlockPos.ZERO, rotation, level.random)) {
                    if (info.nbt() == null || !DOOR.toString().equals(info.nbt().getString("name"))) continue;
                    if (JigsawBlock.getFrontFacing(info.state()) != door.facing.getOpposite()) continue;
                    BlockPos origin = target.subtract(info.pos());
                    BoundingBox box = boss.getBoundingBox(templates, origin, rotation);
                    boolean clear = box.minY() >= level.getMinBuildHeight() && box.maxY() < level.getMaxBuildHeight();
                    for (PoolElementStructurePiece other : pieces) {
                        if (other.getBoundingBox().intersects(box)) {
                            clear = false;
                            break;
                        }
                    }
                    if (!clear) continue;
                    pieces.add(new PoolElementStructurePiece(templates, boss, origin, boss.getGroundLevelDelta(), rotation, box,
                            net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.IGNORE_WATERLOGGING));
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Убрать тупиковые коридоры: коридор, к которому дальше ничего не пристыковалось, ведёт в глухую
     * стену. Убирается и цепочка таких коридоров (по одному слою за проход). Проход соседа остаётся стеной.
     */
    private static void pruneDeadEnds(StructureTemplateManager templates, List<PoolElementStructurePiece> pieces, ServerLevel level) {
        boolean changed = true;
        while (changed) {
            changed = false;
            Plan plan = analyze(templates, pieces, level);
            for (int i = pieces.size() - 1; i > 0; i--) {
                if (plan.rooms.get(i).kind != RiftRoom.Kind.PASSAGE) continue;
                java.util.Set<Integer> neighbours = new java.util.HashSet<>();
                for (int[] link : plan.links.getOrDefault(i, List.of())) neighbours.add(link[1]);
                if (neighbours.size() <= 1) {
                    pieces.remove(i);
                    changed = true;
                }
            }
        }
    }

    private static RiftRoom.Kind kindOf(String id) {
        return switch (id) {
            case "start" -> RiftRoom.Kind.START;
            case "combat" -> RiftRoom.Kind.COMBAT;
            case "vault" -> RiftRoom.Kind.VAULT;
            case "boss" -> RiftRoom.Kind.BOSS;
            default -> RiftRoom.Kind.PASSAGE;
        };
    }

    /** Поставить куски и прорезать состыкованные проходы (в обеих стенах). */
    private static void place(ServerLevel level, ChunkGenerator generator, Plan plan) {
        BlockPos origin = plan.pieces.get(0).getPosition();
        for (PoolElementStructurePiece piece : plan.pieces) {
            piece.place(level, level.structureManager(), generator, level.random, BoundingBox.infinite(), origin, false);
        }
        for (Map.Entry<Integer, List<int[]>> e : plan.links.entrySet()) {
            for (int[] link : e.getValue()) {
                Door door = plan.doors.get(link[0]);
                for (BlockPos pos : new RiftRoom.Gate(door.pos, door.facing).opening()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Случайное убранство боевых комнат и места под сундуки: чем глубже, тем чаще; хотя бы один сундук есть всегда. */
    private static void furnish(ServerLevel level, RiftTheme theme, int depth, Plan plan) {
        Map<Integer, List<RiftRoom.Gate>> open = new HashMap<>();
        for (Map.Entry<Integer, List<int[]>> e : plan.links.entrySet()) {
            for (int[] link : e.getValue()) {
                Door door = plan.doors.get(link[0]);
                open.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(new RiftRoom.Gate(door.pos, door.facing));
            }
        }
        List<RiftRoom> combat = plan.rooms.stream().filter(r -> r.kind == RiftRoom.Kind.COMBAT).toList();
        int sure = combat.isEmpty() ? -1 : combat.get(level.random.nextInt(combat.size())).index;
        for (RiftRoom room : combat) {
            boolean chest = room.index == sure || level.random.nextFloat() < 0.25F + 0.07F * depth;
            RiftDecor.decorate(level, theme, room, open.getOrDefault(room.index, List.of()), chest, level.random);
        }
    }

    /** Взгляд в начале — на проход из стартового зала. */
    private static float startYaw(Plan plan) {
        for (Door door : plan.doors) {
            if (door.piece == 0) return door.facing.toYRot();
        }
        return 0;
    }
}
