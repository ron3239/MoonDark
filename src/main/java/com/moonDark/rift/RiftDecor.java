package com.moonDark.rift;

import com.moonDark.block.ThemeBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Случайное убранство комнат разлома. В процедурных залах (чертежи {@code wild_…} — одна оболочка) здесь
 * рождается всё окружение: деревья, кости, обломки, пятна пола, подвесы. В готовых комнатах — только
 * мелочь у стен, чтобы одна и та же комната не повторялась.
 * <p>
 * Проходимость не страдает: предметы стоят на свободном полу, между ними остаётся проход, дорожки от
 * проходов к середине и точки мобов не застраиваются. Работает один раз, при постройке.
 */
final class RiftDecor {

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    @FunctionalInterface
    private interface Builder {
        void build(RiftDecor d, BlockPos at);
    }

    /** @param radius сколько ровного пола нужно вокруг; @param weight частота в своей группе */
    private record Feature(int radius, int weight, Builder builder) {
    }

    private final ServerLevel level;
    private final BoundingBox box;
    private final RandomSource random;
    private final Palette p;
    /** Клетки, где можно стоять и куда можно дойти от проходов. */
    private final Set<BlockPos> floor = new LinkedHashSet<>();
    /** Столбцы, занятые предметами или оставленные для прохода. */
    private final Set<Long> busy = new HashSet<>();
    private int floorY;

    private record Palette(BlockState trunk, BlockState stone, BlockState dark, BlockState accent, BlockState crystal, BlockState lamp,
                           BlockState core, BlockState bone, BlockState pillar, BlockState chiseled, BlockState candle, List<BlockState> patches) {
    }

    private RiftDecor(ServerLevel level, RiftTheme theme, BoundingBox box, RandomSource random) {
        this.level = level;
        this.box = box;
        this.random = random;
        this.p = palette(theme);
    }

    private static BlockState of(ThemeBlocks.Theme theme, ThemeBlocks.Form form) {
        return ThemeBlocks.get(theme, form).defaultBlockState();
    }

    private static Palette palette(RiftTheme theme) {
        ThemeBlocks.Theme t = switch (theme) {
            case CASTELLAN -> ThemeBlocks.Theme.CITADEL;
            case ASKADAR -> ThemeBlocks.Theme.STAR;
            case MALKHOR -> ThemeBlocks.Theme.VOID;
        };
        BlockState crystal = of(t, ThemeBlocks.Form.CRYSTAL), lamp = of(t, ThemeBlocks.Form.LAMP), core = of(t, ThemeBlocks.Form.CORE),
                pillar = of(t, ThemeBlocks.Form.PILLAR), chiseled = of(t, ThemeBlocks.Form.CHISELED);
        return switch (theme) {
            case CASTELLAN -> new Palette(pillar, of(t, ThemeBlocks.Form.PANEL), Blocks.IRON_BLOCK.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(), crystal, lamp, core,
                    of(t, ThemeBlocks.Form.BRICKS), pillar, chiseled, lit(Blocks.WHITE_CANDLE),
                    List.of(of(t, ThemeBlocks.Form.INLAY), of(t, ThemeBlocks.Form.PANEL), Blocks.WAXED_CUT_COPPER.defaultBlockState()));
            case ASKADAR -> new Palette(Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState(), Blocks.CUT_SANDSTONE.defaultBlockState(), of(t, ThemeBlocks.Form.TILES),
                    Blocks.GOLD_BLOCK.defaultBlockState(), crystal, lamp, core, Blocks.BONE_BLOCK.defaultBlockState(), pillar, chiseled, lit(Blocks.YELLOW_CANDLE),
                    List.of(of(t, ThemeBlocks.Form.TILES), Blocks.RAW_GOLD_BLOCK.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState()));
            case MALKHOR -> new Palette(Blocks.OBSIDIAN.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), of(t, ThemeBlocks.Form.BRICKS), Blocks.CRYING_OBSIDIAN.defaultBlockState(),
                    crystal, lamp, core, Blocks.BONE_BLOCK.defaultBlockState(), pillar, chiseled, lit(Blocks.PURPLE_CANDLE),
                    List.of(Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.BLACK_CONCRETE.defaultBlockState()));
        };
    }

    private static BlockState lit(Block candle) {
        return candle.defaultBlockState().setValue(CandleBlock.LIT, true);
    }

    /** Процедурный ли это зал: у чертежа только оболочка. */
    static boolean wild(String template) {
        return template.startsWith("wild_");
    }

    /**
     * Убрать комнату. {@code doors} — открытые проходы, {@code chest} — выбрать место под сундук.
     * Точки мобов, ставшие недоступными, из комнаты убираются.
     */
    static void decorate(ServerLevel level, RiftTheme theme, RiftRoom room, Collection<RiftRoom.Gate> doors, boolean chest, RandomSource random) {
        if (doors.isEmpty()) return;
        RiftDecor d = new RiftDecor(level, theme, room.box, random);
        List<BlockPos> entries = new ArrayList<>();
        for (RiftRoom.Gate door : doors) entries.add(door.base().relative(door.facing().getOpposite()));
        d.walk(entries.getFirst());
        if (d.floor.isEmpty()) return;
        d.floorY = entries.getFirst().getY();
        boolean wild = wild(room.template);
        for (BlockPos e : entries) {
            d.reserve(e, 3);
            if (wild) d.path(e, room.center());
        }
        for (BlockPos spawn : room.spawns) d.reserve(spawn, 1);
        for (BlockPos old : room.chests) d.reserve(old, 1);
        if (chest) {
            BlockPos at = d.chestSpot(entries);
            if (at != null) {
                room.chests.add(at);
                d.reserve(at, 1);
            }
        }
        int cells = d.floor.size();
        if (wild) {
            d.patches(5 + cells / 120);
            d.scatter(big(theme), 2 + cells / 190, 2, false);
            d.scatter(medium(theme), 2 + cells / 130, 2, false);
            d.scatter(small(theme), 4 + cells / 60, 1, false);
            d.hangers(4 + cells / 90);
        } else {
            d.scatter(small(theme), 3 + cells / 90, 1, true);
            d.hangers(2 + cells / 200);
        }
        d.floor.clear();
        d.walk(entries.getFirst());
        List<BlockPos> reachable = room.spawns.stream().filter(d.floor::contains).toList();
        if (reachable.size() >= 4) {
            room.spawns.clear();
            room.spawns.addAll(reachable);
        }
    }

    // ===== Пол =====

    private boolean free(BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private boolean stands(BlockPos pos) {
        BlockPos below = pos.below();
        return free(pos) && free(pos.above()) && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() > box.minX() && pos.getX() < box.maxX() && pos.getZ() > box.minZ() && pos.getZ() < box.maxZ()
                && pos.getY() > box.minY() && pos.getY() < box.maxY();
    }

    private void walk(BlockPos start) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (stands(start) && floor.add(start)) queue.add(start);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -1; dy--) {
                    BlockPos next = at.relative(side).above(dy);
                    if (inside(next) && stands(next)) {
                        if (floor.add(next)) queue.add(next);
                        break;
                    }
                }
            }
        }
    }

    private static long column(int x, int z) {
        return BlockPos.asLong(x, 0, z);
    }

    private void reserve(BlockPos at, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) busy.add(column(at.getX() + dx, at.getZ() + dz));
    }

    /** Дорожка в три клетки от прохода к середине. */
    private void path(BlockPos from, BlockPos to) {
        int n = Math.max(Math.abs(to.getX() - from.getX()), Math.abs(to.getZ() - from.getZ()));
        for (int i = 0; i <= n; i++) reserve(BlockPos.containing(Mth.lerp(i / (double) n, from.getX(), to.getX()) + 0.5, from.getY(), Mth.lerp(i / (double) n, from.getZ(), to.getZ()) + 0.5), 1);
    }

    private boolean fits(BlockPos at, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > (r + 0.5) * (r + 0.5)) continue;
                BlockPos c = at.offset(dx, 0, dz);
                if (!floor.contains(c) || busy.contains(column(c.getX(), c.getZ()))) return false;
            }
        }
        return true;
    }

    private boolean byWall(BlockPos at) {
        for (Direction side : Direction.Plane.HORIZONTAL) if (!free(at.relative(side)) && !free(at.relative(side).above())) return true;
        return false;
    }

    @Nullable
    private BlockPos chestSpot(List<BlockPos> entries) {
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos c : floor) {
            if (byWall(c) && !busy.contains(column(c.getX(), c.getZ())) && entries.stream().allMatch(e -> e.distSqr(c) > 64)) spots.add(c);
        }
        return spots.isEmpty() ? null : spots.get(random.nextInt(spots.size()));
    }

    /** Лицом от стены, к которой прислонён. */
    static Direction awayFromWall(ServerLevel level, BlockPos at) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(at.relative(side)).isSolidRender(level, at.relative(side)) && level.getBlockState(at.relative(side.getOpposite())).isAir()) return side.getOpposite();
        }
        return Direction.SOUTH;
    }

    // ===== Расстановка =====

    private void scatter(List<Feature> features, int count, int gap, boolean walls) {
        List<BlockPos> cells = new ArrayList<>(floor);
        int total = features.stream().mapToInt(Feature::weight).sum();
        for (int i = 0, tries = 0; i < count && tries < count * 40; tries++) {
            BlockPos at = cells.get(random.nextInt(cells.size()));
            int roll = random.nextInt(total);
            Feature f = features.getFirst();
            for (Feature each : features) {
                if ((roll -= each.weight) < 0) {
                    f = each;
                    break;
                }
            }
            if (!fits(at, f.radius) || walls && !byWall(at)) continue;
            f.builder.build(this, at);
            reserve(at, f.radius + gap);
            i++;
        }
    }

    private void patches(int count) {
        List<BlockPos> cells = new ArrayList<>(floor);
        for (int i = 0; i < count; i++) {
            BlockPos at = cells.get(random.nextInt(cells.size()));
            BlockState state = p.patches.get(random.nextInt(p.patches.size()));
            float r = 1.6F + random.nextFloat() * 2.4F;
            for (BlockPos c : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(4, 0, 4))) {
                double d = Math.sqrt(c.distSqr(at));
                if (d < r + random.nextFloat() - 0.5F && floor.contains(c)) level.setBlock(c.below(), state, FLAGS);
            }
        }
    }

    /** Цепи со светом под высоким потолком: не ниже пяти блоков над полом. */
    private void hangers(int count) {
        List<BlockPos> cells = new ArrayList<>(floor);
        for (int i = 0; i < count; i++) {
            BlockPos at = cells.get(random.nextInt(cells.size()));
            int h = 0;
            while (h < 26 && level.getBlockState(at.above(h)).isAir()) h++;
            if (h < 7 || h >= 26) continue;
            int length = 1 + random.nextInt(Math.min(5, h - 6));
            for (int k = 1; k <= length; k++) put(at.above(h - k), Blocks.CHAIN.defaultBlockState());
            put(at.above(h - length - 1), random.nextInt(3) == 0 ? p.lamp : p.crystal);
        }
    }

    // ===== Кисть =====

    /** Поставить блок в воздух внутри комнаты; низко над дорожками и точками мобов — нельзя. */
    private void put(BlockPos pos, BlockState state) {
        if (!inside(pos) || !level.getBlockState(pos).isAir()) return;
        if (busy.contains(column(pos.getX(), pos.getZ())) && !level.getBlockState(pos.below()).isAir()) return;
        if (busy.contains(column(pos.getX(), pos.getZ())) && pos.getY() < floorY + 4) return;
        level.setBlock(pos, state, FLAGS);
    }

    private void put(BlockPos at, int x, int y, int z, BlockState state) {
        put(at.offset(x, y, z), state);
    }

    private boolean chance(double c) {
        return random.nextDouble() < c;
    }

    private static BlockState axis(BlockState state, Direction.Axis axis) {
        return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
    }

    private void blob(BlockPos at, double rx, double ry, double rz, double fill, java.util.function.Supplier<BlockState> state) {
        for (BlockPos c : BlockPos.betweenClosed(at.offset(-Mth.ceil(rx), -Mth.ceil(ry), -Mth.ceil(rz)), at.offset(Mth.ceil(rx), Mth.ceil(ry), Mth.ceil(rz)))) {
            double d = Mth.square((c.getX() - at.getX()) / rx) + Mth.square((c.getY() - at.getY()) / ry) + Mth.square((c.getZ() - at.getZ()) / rz);
            if (d <= 1 && chance(fill)) put(c.immutable(), state.get());
        }
    }

    /** Ствол с изгибом; возвращает верхушку. */
    private BlockPos trunk(BlockPos at, int height, double bend, BlockState state) {
        double a = random.nextDouble() * Mth.TWO_PI, x = 0, z = 0;
        BlockPos top = at;
        for (int y = 0; y < height; y++) {
            top = at.offset((int) Math.round(x), y, (int) Math.round(z));
            put(top, state);
            if (y > 1) {
                x += Math.cos(a) * bend;
                z += Math.sin(a) * bend;
                put(at.offset((int) Math.round(x), y, (int) Math.round(z)), state);
            }
        }
        for (Direction side : Direction.Plane.HORIZONTAL) if (chance(0.7)) put(at.relative(side), state);
        return top;
    }

    /** Куча: высота падает от середины. */
    private void heap(BlockPos at, int r, int height, java.util.function.Supplier<BlockState> state) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                long h = Math.round(height * (1 - Math.sqrt(dx * dx + dz * dz) / (r + 0.6)) + random.nextDouble() * 0.7 - 0.35);
                for (int y = 0; y < h; y++) put(at, dx, y, dz, state.get());
            }
        }
    }

    private void spike(BlockPos at, int h) {
        for (int y = 0; y < h; y++) put(at.above(y), y >= h - 2 ? p.crystal : p.patches.getFirst());
    }

    // ===== Крупное: деревья, останки, изваяния =====

    private static List<Feature> big(RiftTheme theme) {
        return switch (theme) {
            case ASKADAR -> List.of(new Feature(1, 5, RiftDecor::starTree), new Feature(4, 3, RiftDecor::dragonRibs), new Feature(3, 2, RiftDecor::dragonSkull), new Feature(3, 2, RiftDecor::nest));
            case CASTELLAN -> List.of(new Feature(1, 5, RiftDecor::clockworkTree), new Feature(2, 3, RiftDecor::statue), new Feature(2, 3, RiftDecor::press));
            case MALKHOR -> List.of(new Feature(1, 5, RiftDecor::voidTree), new Feature(3, 2, RiftDecor::stoneHand), new Feature(4, 2, RiftDecor::fallenKing), new Feature(4, 2, RiftDecor::dragonRibs));
        };
    }

    /** Дерево созвездий: тёмный ствол, крона из синего стекла со звёздами, звёзды на нитях. */
    private void starTree(BlockPos at) {
        BlockPos top = trunk(at, 5 + random.nextInt(3), 0.25, p.trunk);
        java.util.function.Supplier<BlockState> leaf = () -> chance(0.09) ? p.lamp : chance(0.1) ? p.crystal
                : (chance(0.75) ? Blocks.BLUE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS).defaultBlockState();
        blob(top.above(), 3.2, 2.2, 3.2, 0.85, leaf);
        Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        BlockPos branch = top.below(2);
        for (int k = 1; k <= 2; k++) put(branch.relative(side, k).above(k - 1), p.trunk);
        blob(branch.relative(side, 3).above(1), 1.8, 1.3, 1.8, 0.85, leaf);
        for (int i = 0; i < 3; i++) {
            BlockPos c = top.offset(random.nextInt(5) - 2, -2, random.nextInt(5) - 2);
            put(c, Blocks.CHAIN.defaultBlockState());
            put(c.below(), p.crystal);
        }
    }

    /** Рёбра дракона: хребет и дуги, под ними можно пройти. */
    private void dragonRibs(BlockPos at) {
        boolean x = random.nextBoolean();
        for (int i = -4; i <= 4; i++) {
            int h = 4 - (Math.abs(i) == 4 ? 1 : 0);
            put(at.offset(x ? i : 0, h, x ? 0 : i), axis(p.bone, x ? Direction.Axis.X : Direction.Axis.Z));
            if (i % 2 != 0 || chance(0.12)) continue;
            for (int s : new int[]{-1, 1}) {
                int broken = chance(0.25) ? 2 : 0;
                put(at.offset(x ? i : s, h, x ? s : i), axis(p.bone, x ? Direction.Axis.Z : Direction.Axis.X));
                put(at.offset(x ? i : 2 * s, h, x ? 2 * s : i), axis(p.bone, x ? Direction.Axis.Z : Direction.Axis.X));
                for (int y = broken; y < h; y++) put(at.offset(x ? i : 3 * s, y, x ? 3 * s : i), p.bone);
            }
        }
    }

    /** Череп дракона: глазницы светятся, рога золотые. */
    private void dragonSkull(BlockPos at) {
        Direction f = Direction.Plane.HORIZONTAL.getRandomDirection(random), r = f.getClockWise();
        for (int l = -1; l <= 1; l++) for (int w = -2; w <= 2; w++) for (int y = 0; y < 4; y++) {
            if (Math.abs(w) == 2 && (y == 0 || y == 3)) continue;
            put(at.relative(f, l).relative(r, w).above(y), y == 2 && l == 1 && Math.abs(w) == 1 ? p.crystal : p.bone);
        }
        for (int l = 2; l <= 3; l++) for (int w = -1; w <= 1; w++) for (int y = 0; y < 2; y++) {
            if (y == 0 && l == 3 && w == 0) continue;
            put(at.relative(f, l).relative(r, w).above(y), axis(p.bone, f.getAxis()));
        }
        for (int s : new int[]{-2, 2}) {
            put(at.relative(f, -2).relative(r, s).above(3), p.accent);
            put(at.relative(f, -3).relative(r, s).above(4), p.accent);
        }
    }

    /** Гнездо: вал из самородков, внутри звёздные яйца. */
    private void nest(BlockPos at) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 2.4 && d <= 3.5) {
                    put(at, dx, 0, dz, chance(0.4) ? Blocks.RAW_GOLD_BLOCK.defaultBlockState() : p.stone);
                    if (chance(0.25)) put(at, dx, 1, dz, p.bone);
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            BlockPos egg = at.offset(i - 1, 0, i == 1 ? -1 : 1);
            put(egg, p.crystal);
            put(egg.above(), Blocks.END_ROD.defaultBlockState());
        }
    }

    /** Заводное дерево: колонна в кадке, ветви по осям, кроны-кубы из стекла и фонарей. */
    private void clockworkTree(BlockPos at) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(at, dx, 0, dz, dx == 0 && dz == 0 ? p.trunk : Math.abs(dx) + Math.abs(dz) == 2 ? p.accent : p.chiseled);
        int h = 5 + random.nextInt(2);
        for (int y = 1; y <= h; y++) put(at.above(y), y == 3 ? p.core : p.trunk);
        java.util.function.Supplier<BlockState> leaf = () -> chance(0.12) ? p.lamp : chance(0.15) ? p.crystal
                : (chance(0.6) ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.WHITE_STAINED_GLASS).defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 3; y++) if (y < 3 || dx == 0 || dz == 0) put(at, dx, h + y - 1, dz, leaf.get());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (chance(0.2)) continue;
            int y = h - 1 - random.nextInt(2);
            put(at.relative(side).above(y), p.accent);
            put(at.relative(side, 2).above(y), p.accent);
            BlockPos c = at.relative(side, 3).above(y + 1);
            for (int dy = 0; dy <= 1; dy++) for (int w = -1; w <= 1; w++) for (int l = 0; l <= 1; l++) if (dy == 0 || w == 0) put(c.relative(side, l - 1).relative(side.getClockWise(), w).above(dy), leaf.get());
        }
    }

    /** Изваяние стража: ноги, корпус, шлем с синей щелью, меч остриём вниз; иногда без головы. */
    private void statue(BlockPos at) {
        Direction f = Direction.Plane.HORIZONTAL.getRandomDirection(random), r = f.getClockWise();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(at, dx, 0, dz, p.chiseled);
        for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 2; y++) put(at.relative(r, s).above(y), p.pillar);
            for (int y = 3; y <= 5; y++) put(at.relative(r, s).above(y), p.stone);
            put(at.relative(r, 2 * s).above(5), p.accent);
            put(at.relative(r, 2 * s).above(4), p.stone);
        }
        for (int y = 3; y <= 5; y++) put(at.above(y), y == 4 ? p.core : p.stone);
        if (chance(0.7)) {
            put(at.above(6), p.lamp);
            put(at.above(7), p.accent);
        } else put(at.relative(f, 2), p.chiseled);
        for (int y = 1; y <= 4; y++) put(at.relative(f, 1).above(y), y == 4 ? p.accent : p.dark);
    }

    /** Пресс: плита, четыре стойки, молот на цепи над светящимся ядром. */
    private void press(BlockPos at) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.abs(dx) + Math.abs(dz) < 4) put(at, dx, 0, dz, dx == 0 && dz == 0 ? p.core : Math.abs(dx) == 2 || Math.abs(dz) == 2 ? p.stone : p.dark);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) for (int y = 1; y <= 4; y++) put(at, sx, y, sz, p.pillar);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(at, dx, 5, dz, dx == 0 && dz == 0 ? p.dark : p.accent);
        int down = 2 + random.nextInt(2);
        for (int y = down; y < 5; y++) put(at, 0, y, 0, y == down ? p.dark : Blocks.CHAIN.defaultBlockState());
    }

    /** Мёртвое дерево Пустоты: кривой обсидиан, голые ветви с кристаллами, фонари на цепях. */
    private void voidTree(BlockPos at) {
        int h = 6 + random.nextInt(3);
        BlockPos top = trunk(at, h, 0.35, p.trunk);
        for (int i = 0; i < 5; i++) {
            double a = i * Mth.TWO_PI / 5 + random.nextDouble();
            int from = h - 1 - random.nextInt(3), length = 2 + random.nextInt(3);
            BlockPos root = BlockPos.containing(Mth.lerp(from / (double) h, at.getX(), top.getX()) + 0.5, at.getY() + from, Mth.lerp(from / (double) h, at.getZ(), top.getZ()) + 0.5);
            BlockPos end = root;
            for (int k = 1; k <= length; k++) {
                end = root.offset((int) Math.round(Math.cos(a) * k), k / 2, (int) Math.round(Math.sin(a) * k));
                put(end, chance(0.2) ? p.accent : p.trunk);
            }
            if (chance(0.5)) put(end.above(), p.crystal);
            else {
                put(end.below(), Blocks.CHAIN.defaultBlockState());
                put(end.below(2), chance(0.4) ? p.lamp : p.crystal);
            }
        }
    }

    /** Каменная рука из пола. */
    private void stoneHand(BlockPos at) {
        Direction f = Direction.Plane.HORIZONTAL.getRandomDirection(random), r = f.getClockWise();
        for (int w = -2; w <= 1; w++) {
            for (int y = 0; y < 3; y++) put(at.relative(r, w).above(y), chance(0.15) ? p.accent : p.stone);
            put(at.relative(f, -1).relative(r, w), p.stone);
            int length = w == -2 ? 2 : w == 0 ? 4 : 3;
            for (int k = 0; k < length; k++) put(at.relative(r, w).relative(f, k / 2).above(3 + k - (k > 2 ? 1 : 0)), k == length - 1 ? p.dark : p.stone);
        }
        put(at.relative(r, 2).above(1), p.stone);
        put(at.relative(r, 3).above(2), p.stone);
        put(at.relative(r, 3).above(3), p.dark);
        put(at.relative(f, 1).above(2), p.core);
    }

    /** Поваленный король: шахматная фигура на боку, расколота. */
    private void fallenKing(BlockPos at) {
        Direction f = Direction.Plane.HORIZONTAL.getRandomDirection(random), r = f.getClockWise();
        for (int l = -4; l <= 3; l++) {
            if (l == 1) continue; // раскол
            int w = l == -4 || l == -1 || l == 3 ? 1 : 0;
            for (int s = -w; s <= w; s++) for (int y = 0; y <= (w == 1 ? 2 : 1); y++) if (w == 0 || Math.abs(s) + Math.abs(y - 1) < 2 || l == -4) put(at.relative(f, l).relative(r, s).above(y), w == 1 ? p.chiseled : p.dark);
        }
        put(at.relative(f, 1), p.crystal);
        put(at.relative(f, 4).above(1), p.accent);
    }

    // ===== Среднее =====

    private static List<Feature> medium(RiftTheme theme) {
        return switch (theme) {
            case ASKADAR -> List.of(new Feature(2, 3, RiftDecor::hoard), new Feature(2, 3, RiftDecor::meteor), new Feature(2, 3, RiftDecor::column), new Feature(3, 3, RiftDecor::dune));
            case CASTELLAN -> List.of(new Feature(3, 3, RiftDecor::gear), new Feature(2, 3, RiftDecor::pipes), new Feature(2, 2, RiftDecor::wreck), new Feature(1, 3, RiftDecor::crates), new Feature(2, 2, RiftDecor::column));
            case MALKHOR -> List.of(new Feature(2, 4, RiftDecor::crystals), new Feature(1, 3, RiftDecor::obelisk), new Feature(2, 2, RiftDecor::rubble), new Feature(1, 2, RiftDecor::floating), new Feature(2, 2, RiftDecor::wound), new Feature(1, 3, RiftDecor::chessman));
        };
    }

    private void hoard(BlockPos at) {
        heap(at, 2, 3, () -> (chance(0.55) ? Blocks.GOLD_BLOCK : Blocks.RAW_GOLD_BLOCK).defaultBlockState());
        if (chance(0.5)) put(at.above(3), p.crystal);
    }

    /** Осколок упавшей звезды, наполовину в полу. */
    private void meteor(BlockPos at) {
        blob(at, 2.3, 2.6, 2.3, 0.96, () -> chance(0.2) ? p.crystal : chance(0.08) ? p.lamp : p.dark);
    }

    /** Сломанная колонна и её обломок рядом. */
    private void column(BlockPos at) {
        int h = 2 + random.nextInt(4);
        put(at, p.accent);
        for (int y = 1; y < h; y++) put(at.above(y), p.pillar);
        Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        for (int w = 0; w < 2 + random.nextInt(2); w++) put(at.relative(side, 1).relative(side.getClockWise(), w), axis(p.pillar, side.getClockWise().getAxis()));
        if (chance(0.5)) put(at.relative(side.getOpposite()), p.candle);
    }

    /** Наметённый песок: пологий, по нему можно ходить. */
    private void dune(BlockPos at) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double h = 1.5 * (1 - Math.sqrt(dx * dx * 0.7 + dz * dz) / 3.4);
                if (h > 0.9) put(at, dx, 0, dz, Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                if (h > 1.2) put(at, dx, 1, dz, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
                else if (h > 0.25 && h <= 0.9) put(at, dx, 0, dz, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
            }
        }
    }

    /** Шестерня, наполовину ушедшая в пол. */
    private void gear(BlockPos at) {
        boolean x = random.nextBoolean();
        for (int a = -3; a <= 3; a++) {
            for (int y = 0; y <= 3; y++) {
                double d = Math.sqrt(a * a + y * y);
                boolean tooth = d > 2.5 && d < 3.4 && (a + y) % 2 != 0;
                if (d > 2.6 && !tooth) continue;
                put(at.offset(x ? a : 0, y, x ? 0 : a), d < 0.6 ? p.core : d < 1.6 ? p.dark : p.accent);
            }
        }
    }

    /** Трубы: колено из меди с вентилем. */
    private void pipes(BlockPos at) {
        Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random), across = side.getClockWise();
        BlockState copper = Blocks.WAXED_COPPER_BLOCK.defaultBlockState();
        int h = 2 + random.nextInt(3);
        for (int k = -2; k <= 1; k++) put(at.relative(across, k), copper);
        for (int y = 1; y <= h; y++) put(at.relative(across, 1).above(y), y == h ? p.lamp : copper);
        put(at.relative(across, -2).above(), p.accent);
        put(at.relative(side).relative(across, -1), Blocks.WAXED_CUT_COPPER.defaultBlockState());
    }

    /** Разбитый автоматон. */
    private void wreck(BlockPos at) {
        heap(at, 2, 2, () -> chance(0.3) ? p.accent : chance(0.5) ? p.dark : p.stone);
        put(at.above(2), p.chiseled);
        put(at.relative(Direction.Plane.HORIZONTAL.getRandomDirection(random), 2), p.crystal);
    }

    private void crates(BlockPos at) {
        BlockState barrel = Blocks.BARREL.defaultBlockState();
        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = 0; y < 1 + random.nextInt(3); y++) put(at, dx, y, dz, chance(0.25) ? p.stone : barrel);
    }

    private void crystals(BlockPos at) {
        spike(at, 4 + random.nextInt(3));
        for (int i = 0; i < 5; i++) spike(at.offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2), 1 + random.nextInt(3));
    }

    /** Накренившийся обелиск. */
    private void obelisk(BlockPos at) {
        Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int h = 5 + random.nextInt(3);
        for (int y = 0; y < h; y++) {
            BlockPos c = at.relative(lean, y / 3).above(y);
            put(c, y == h - 1 ? p.crystal : y == 2 ? p.chiseled : p.pillar);
            if (y < 2) for (Direction side : Direction.Plane.HORIZONTAL) if (y == 0 || side == lean) put(c.relative(side), p.stone);
        }
    }

    private void rubble(BlockPos at) {
        heap(at, 2, 2, () -> chance(0.12) ? p.accent : chance(0.5) ? p.stone : p.dark);
        if (chance(0.5)) put(at.above(2), p.candle);
    }

    /** Глыба, повисшая в воздухе. */
    private void floating(BlockPos at) {
        BlockPos c = at.above(5 + random.nextInt(3));
        blob(c, 1.9, 1.4, 1.9, 0.95, () -> chance(0.1) ? p.accent : p.stone);
        put(c.below(2), p.crystal);
        put(at, p.crystal);
    }

    /** Рана в полу: светящееся ядро в кольце трещин. */
    private void wound(BlockPos at) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 2.5) continue;
                level.setBlock(at.offset(dx, -1, dz), d < 0.5 ? p.core : d < 1.5 ? p.crystal : chance(0.6) ? p.accent : p.trunk, FLAGS);
            }
        }
        for (int i = 0; i < 3; i++) put(at.offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2), p.stone);
    }

    /** Шахматная фигура: пешка или отбитая ладья. */
    private void chessman(BlockPos at) {
        BlockState mat = chance(0.5) ? p.dark : Blocks.AMETHYST_BLOCK.defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx == 0 || dz == 0) put(at, dx, 0, dz, mat);
        put(at.above(), p.pillar);
        put(at.above(2), mat);
        if (chance(0.5)) {
            put(at.above(3), p.pillar);
            for (Direction side : Direction.Plane.HORIZONTAL) if (chance(0.75)) put(at.relative(side).above(4), mat);
            put(at.above(4), mat);
        } else put(at.above(3), p.crystal);
    }

    // ===== Мелочь =====

    private static List<Feature> small(RiftTheme theme) {
        return switch (theme) {
            case ASKADAR -> List.of(new Feature(0, 3, (d, at) -> d.spike(at, 1 + d.random.nextInt(2))), new Feature(0, 3, (d, at) -> d.put(at, d.candles())),
                    new Feature(0, 2, (d, at) -> d.put(at, Blocks.DECORATED_POT.defaultBlockState())), new Feature(0, 2, (d, at) -> d.put(at, axis(d.p.bone, Direction.Plane.HORIZONTAL.getRandomDirection(d.random).getAxis()))),
                    new Feature(0, 2, (d, at) -> d.put(at, Blocks.RAW_GOLD_BLOCK.defaultBlockState())));
            case CASTELLAN -> List.of(new Feature(0, 3, (d, at) -> d.put(at, Blocks.BARREL.defaultBlockState())), new Feature(0, 3, (d, at) -> d.put(at, d.candles())),
                    new Feature(0, 3, (d, at) -> { d.put(at, d.p.chiseled); d.put(at.above(), d.p.lamp); }), new Feature(0, 1, (d, at) -> d.put(at, Blocks.ANVIL.defaultBlockState())),
                    new Feature(0, 2, (d, at) -> { d.put(at, d.p.dark); if (d.chance(0.5)) d.put(at.above(), d.p.crystal); }));
            case MALKHOR -> List.of(new Feature(0, 4, (d, at) -> d.spike(at, 1 + d.random.nextInt(3))), new Feature(0, 3, (d, at) -> d.put(at, d.candles())),
                    new Feature(0, 2, (d, at) -> d.put(at, Blocks.SKELETON_SKULL.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, d.random.nextInt(16)))),
                    new Feature(0, 2, (d, at) -> d.put(at, Blocks.SOUL_LANTERN.defaultBlockState())), new Feature(0, 2, (d, at) -> { d.put(at, d.p.stone); if (d.chance(0.4)) d.put(at.above(), d.p.candle); }));
        };
    }

    private BlockState candles() {
        return p.candle.setValue(CandleBlock.CANDLES, 1 + random.nextInt(4));
    }
}
