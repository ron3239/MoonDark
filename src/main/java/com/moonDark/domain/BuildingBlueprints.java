package com.moonDark.domain;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Облик зданий по уровням (правки 7: «каждый уровень визуально отличается; не десять одинаковых
 * моделей с другим цветом»). Уровень строится поверх предыдущего: каждый добавляет части —
 * стены, башни, крыши, механизмы, свет, кристаллы — в стиле референсов {@code buildings_part1/2}:
 * чёрный камень, фиолетовое стекло и свет, тёмное дерево, медь у машин.
 * <p>
 * Чертёж без поворота; вход — на юг (+Z). Кэшируется: чертежи нужны и серверу (стройка),
 * и клиенту (призрак при постановке).
 */
public final class BuildingBlueprints {

    private static final Map<String, Blueprint> CACHE = new ConcurrentHashMap<>();

    // Палитра
    private static final Block WALL = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block STONE = Blocks.POLISHED_BLACKSTONE;
    private static final Block TRIM = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private static final Block TILE = Blocks.DEEPSLATE_TILES;
    private static final Block ACCENT = Blocks.CRYING_OBSIDIAN;
    private static final Block GLASS = Blocks.PURPLE_STAINED_GLASS;
    private static final Block GLOW = Blocks.PEARLESCENT_FROGLIGHT;
    private static final Block LOG = Blocks.DARK_OAK_LOG;
    private static final Block FENCE = Blocks.DARK_OAK_FENCE;
    private static final Block ROOF = Blocks.DEEPSLATE_TILE_STAIRS;

    private BuildingBlueprints() {
    }

    /** Чертёж здания уровня {@code level} (1–10) с поворотом. */
    public static Blueprint get(BuildingType type, int level, int rotation) {
        int l = Math.max(1, Math.min(BuildingType.MAX_LEVEL, level));
        return CACHE.computeIfAbsent(type.id() + ":" + l + ":" + (rotation & 3), k -> build(type, l).rotated(rotation));
    }

    private static Blueprint build(BuildingType type, int l) {
        Blueprint b = new Blueprint();
        switch (type) {
            case CASTLE -> castle(b, l);
            case MINE -> mine(b, l);
            case BARRACKS -> barracks(b, l);
            case ALTAR -> altar(b, l);
            case FORGE -> forge(b, l);
            case SCRIPTORIUM -> scriptorium(b, l);
            case TRANSMUTER -> transmuter(b, l);
        }
        return b;
    }

    private static BlockState candles(int n) {
        return Blocks.PURPLE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true);
    }

    private static BlockState up(Block block) {
        return Blueprint.facing(block, Direction.UP);
    }

    // ===== Замок 17 × 17 =====

    private static void castle(Blueprint b, int l) {
        int h = 8;
        b.box(-h, -1, -h, h, -1, h, STONE);
        b.box(-6, -1, -6, 6, -1, 6, TILE);
        int wallTop = l >= 2 ? 4 : 2;
        b.walls(-h, 0, -h, h, wallTop, h, WALL.defaultBlockState());
        if (l >= 2) {
            // Пояс резного камня и зубцы
            b.walls(-h, 2, -h, h, 2, h, TRIM.defaultBlockState());
            b.crenels(-h, wallTop + 1, -h, h, h, WALL);
        }
        // Ворота на юг
        b.clear(-1, 0, h, 1, 2, h);
        // Сердце Замка
        b.set(0, 0, 0, ACCENT);
        b.set(0, 1, 0, GLOW);
        int towerTop = l >= 7 ? 10 : 7;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int cx = sx * 7, cz = sz * 7;
                if (l < 3) {
                    b.pillar(sx * h, 0, sz * h, wallTop + 1, TRIM);
                    continue;
                }
                // Угловые башни 3 × 3 с прорезями света
                b.box(cx - 1, 0, cz - 1, cx + 1, towerTop, cz + 1, WALL);
                b.set(cx, 0, cz, ACCENT);
                for (int y = 3; y < towerTop; y += 3) {
                    b.set(cx + sx, y, cz, l >= 10 ? GLOW : GLASS);
                    b.set(cx, y, cz + sz, l >= 10 ? GLOW : GLASS);
                }
                if (l >= 7) {
                    b.spire(cx, cz, 2, towerTop + 1, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, ACCENT);
                    b.set(cx, towerTop + 4, cz, Blocks.AMETHYST_BLOCK);
                    b.set(cx, towerTop + 5, cz, up(Blocks.AMETHYST_CLUSTER));
                } else {
                    b.crenels(cx - 1, towerTop + 1, cz - 1, cx + 1, cz + 1, WALL);
                }
                if (l >= 9) b.set(cx, towerTop + 1, cz, Blueprint.lit(Blocks.SOUL_CAMPFIRE));
            }
        }
        if (l >= 4) {
            // Надвратная башня: столбы, арка, фонари; окна в стенах
            for (int sx = -2; sx <= 2; sx += 4) {
                b.box(sx, 0, h - 1, sx, wallTop + 2, h, TRIM);
                b.set(sx, wallTop + 3, h, Blocks.SOUL_LANTERN);
            }
            b.box(-1, 3, h, 1, wallTop + 1, h, WALL);
            b.set(0, 3, h, ACCENT);
            for (int p = -4; p <= 4; p += 8) {
                b.set(p, 1, -h, GLASS);
                b.set(p, 1, h, GLASS);
                b.set(-h, 1, p, GLASS);
                b.set(h, 1, p, GLASS);
                if (l >= 2) {
                    b.set(p, 3, -h, GLASS);
                    b.set(-h, 3, p, GLASS);
                    b.set(h, 3, p, GLASS);
                }
            }
        }
        if (l >= 5) {
            // Донжон 7 × 7
            int keepTop = l >= 6 ? 13 : 9;
            b.walls(-3, 0, -3, 3, keepTop, 3, WALL.defaultBlockState());
            b.box(-2, keepTop, -2, 2, keepTop, 2, STONE);
            b.clear(0, 0, 3, 0, 1, 3);
            b.set(0, 2, 3, TRIM);
            for (int y = 4; y < keepTop; y += 4) {
                b.set(0, y, -3, GLASS);
                b.set(-3, y, 0, GLASS);
                b.set(3, y, 0, GLASS);
            }
            b.crenels(-3, keepTop + 1, -3, 3, 3, WALL);
            if (l >= 6) {
                // Знамёна на фасаде донжона
                for (int sx = -2; sx <= 2; sx += 4) {
                    b.set(sx, 9, 4, Blueprint.facing(Blocks.PURPLE_WALL_BANNER, Direction.SOUTH));
                }
            }
            if (l >= 8) {
                // Полумесяц на фасаде донжона
                int[][] moon = {{-1, 5}, {-1, 6}, {-1, 7}, {0, 4}, {0, 8}, {1, 4}, {1, 8}, {-1, 4}, {-1, 8}};
                for (int[] m : moon) b.set(m[0], m[1], 3, Blocks.GOLD_BLOCK);
                b.set(0, 6, 3, GLOW);
            }
            if (l >= 9) {
                // Шпиль со знаменем
                b.pillar(0, keepTop + 1, 0, keepTop + 6, FENCE);
                b.set(0, keepTop + 7, 0, Blocks.PURPLE_BANNER);
                b.set(1, keepTop + 1, 1, GLOW);
                b.set(-1, keepTop + 1, -1, GLOW);
            }
            if (l >= 10) {
                // Парящий кристалл над донжоном
                int cy = keepTop + 11;
                b.set(0, cy, 0, ACCENT);
                b.set(0, cy + 1, 0, Blocks.AMETHYST_BLOCK);
                b.set(0, cy - 1, 0, Blocks.AMETHYST_BLOCK);
                b.set(0, cy + 2, 0, up(Blocks.AMETHYST_CLUSTER));
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    b.set(d.getStepX(), cy, d.getStepZ(), Blocks.AMETHYST_BLOCK);
                    b.set(d.getStepX() * 2, cy, d.getStepZ() * 2, Blueprint.facing(Blocks.END_ROD, d));
                }
            }
        }
    }

    // ===== Шахта 11 × 11 =====

    private static void mine(Blueprint b, int l) {
        b.box(-5, -1, -5, 5, -1, 5, Blocks.TUFF);
        b.box(-2, -1, 0, 2, -1, 5, Blocks.POLISHED_DEEPSLATE);
        // Скала: купол в задней половине
        int top = l >= 9 ? 9 : l >= 5 ? 8 : l >= 2 ? 6 : 5;
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 1; z++) {
                double d = Math.sqrt(x * x * 0.8 + (z + 2.5) * (z + 2.5) * 1.3);
                int height = (int) Math.round(top - d * 0.9);
                for (int y = 0; y < height; y++) {
                    int hash = (x * 31 + y * 17 + z * 7) & 7;
                    b.set(x, y, z, hash < 3 ? Blocks.BLACKSTONE : hash < 5 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE);
                }
            }
        }
        if (l >= 5) {
            // Вторая скала сзади слева
            for (int x = -5; x <= -2; x++)
                for (int z = -5; z <= -3; z++)
                    for (int y = top; y < top + 2 - Math.abs(x + 3) / 2; y++) b.set(x, y, z, Blocks.BLACKSTONE);
        }
        // Штольня и деревянная рама
        b.clear(-1, 0, -3, 1, 2, 2);
        b.set(0, 0, -4, l >= 8 ? GLOW : Blocks.COAL_BLOCK);
        b.pillar(-2, 0, 1, 3, LOG);
        b.pillar(2, 0, 1, 3, LOG);
        for (int x = -2; x <= 2; x++) b.set(x, 3, 1, Blueprint.axis(LOG, Direction.Axis.X));
        if (l >= 2) {
            for (int z = -3; z <= 4; z++) b.set(0, 0, z, Blocks.RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE, RailShape.NORTH_SOUTH));
            b.set(3, 0, 3, Blocks.BARREL);
            b.set(4, 0, 3, Blocks.BARREL);
            b.set(3, 1, 3, Blocks.BARREL);
        }
        if (l >= 3) {
            // Копёр с лебёдкой
            b.pillar(-5, 0, 3, 5, LOG);
            b.pillar(-3, 0, 3, 5, LOG);
            for (int x = -5; x <= -1; x++) b.set(x, 6, 3, Blueprint.axis(LOG, Direction.Axis.X));
            b.set(-4, 3, 3, Blueprint.axis(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
            b.set(-1, 5, 3, Blocks.CHAIN);
            b.set(-1, 4, 3, Blocks.CHAIN);
            b.set(-1, 3, 3, Blocks.CAULDRON);
        }
        if (l >= 4) {
            int[][] spots = {{-3, -1}, {3, -2}, {-2, -4}, {2, 0}};
            for (int[] s : spots) b.set(s[0], surface(b, s[0], s[1]), s[1], up(Blocks.AMETHYST_CLUSTER));
            b.set(-2, 4, 1, Blocks.LANTERN);
            b.set(2, 4, 1, Blocks.LANTERN);
        }
        if (l >= 5) {
            // Крепь в штольне
            for (int z = -2; z <= 0; z += 2) {
                b.pillar(-1, 0, z, 1, FENCE);
                b.pillar(1, 0, z, 1, FENCE);
                b.set(-1, 2, z, Blueprint.axis(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
                b.set(0, 2, z, Blueprint.axis(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
                b.set(1, 2, z, Blueprint.axis(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
            }
        }
        if (l >= 6) {
            // Плавильня с дымом
            b.walls(3, 0, 1, 5, 2, 2, WALL.defaultBlockState());
            b.box(3, 3, 1, 5, 3, 2, Blocks.POLISHED_BLACKSTONE_SLAB);
            b.set(4, 0, 2, Blueprint.facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
            b.pillar(5, 3, 1, l >= 9 ? 7 : 5, WALL);
            b.set(5, l >= 9 ? 8 : 6, 1, Blueprint.lit(Blocks.CAMPFIRE));
        }
        if (l >= 7) {
            // Куча руды у плавильни
            b.set(2, 0, 4, Blocks.DEEPSLATE_IRON_ORE);
            b.set(3, 0, 4, Blocks.DEEPSLATE_GOLD_ORE);
            b.set(2, 1, 4, Blocks.RAW_IRON_BLOCK);
            b.set(4, 0, 4, Blocks.AMETHYST_BLOCK);
            for (int x = 1; x <= 4; x++) b.set(x, 0, 5, Blocks.RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE, RailShape.EAST_WEST));
        }
        if (l >= 8) {
            // Крупные кристаллы на скале
            int[][] spikes = {{-3, -2, 3}, {3, -1, 2}, {0, -4, 3}};
            for (int[] s : spikes) {
                int y0 = surface(b, s[0], s[1]);
                for (int i = 0; i < s[2]; i++) b.set(s[0], y0 + i, s[1], Blocks.AMETHYST_BLOCK);
                b.set(s[0], y0 + s[2], s[1], up(Blocks.AMETHYST_CLUSTER));
            }
        }
        if (l >= 9) {
            // Каменная арка поверх рамы, решётки по бокам
            for (int x = -3; x <= 3; x++) b.set(x, 4, 2, x == 0 ? TRIM : WALL);
            b.pillar(-3, 0, 2, 3, WALL);
            b.pillar(3, 0, 2, 3, WALL);
            b.set(-2, 0, 2, Blocks.IRON_BARS);
            b.set(2, 0, 2, Blocks.IRON_BARS);
        }
        if (l >= 10) {
            // Кристалл Тёмной материи на вершине скалы
            int y0 = surface(b, 0, -2);
            b.pillar(0, y0, -2, y0 + 3, ACCENT);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                b.set(d.getStepX(), y0 + 1, -2 + d.getStepZ(), Blocks.AMETHYST_BLOCK);
                b.set(d.getStepX(), y0 + 2, -2 + d.getStepZ(), Blueprint.facing(Blocks.END_ROD, d));
            }
            b.set(0, y0 + 4, -2, up(Blocks.AMETHYST_CLUSTER));
            b.set(-1, 0, 5, FENCE);
            b.set(-1, 1, 5, Blocks.SOUL_LANTERN);
            b.set(1, 1, 3, Blocks.SOUL_LANTERN);
            b.set(1, 0, 3, FENCE);
        }
    }

    /** Первая пустая высота над точкой (для деталей на скале). */
    private static int surface(Blueprint b, int x, int z) {
        int y = 0;
        while (!b.get(x, y, z).isAir() && y < 30) y++;
        return y;
    }

    // ===== Казарма 13 × 9 =====

    private static void barracks(Blueprint b, int l) {
        // Плац спереди, зал сзади
        b.box(-6, -1, 0, 6, -1, 4, l >= 8 ? Blocks.POLISHED_DEEPSLATE : Blocks.COARSE_DIRT);
        for (int x = -6; x <= 6; x++) {
            b.set(x, 0, 4, FENCE);
            b.set(x, 0, 0, FENCE);
        }
        for (int z = 0; z <= 4; z++) {
            b.set(-6, 0, z, FENCE);
            b.set(6, 0, z, FENCE);
        }
        b.clear(0, 0, 4);
        b.clear(-1, 0, 0, 1, 0, 0);
        for (int x = -3; x <= 3; x += 3) {
            b.set(x, 0, 2, FENCE);
            b.set(x, 1, 2, Blocks.HAY_BLOCK);
            b.set(x, 2, 2, Blueprint.facing(Blocks.CARVED_PUMPKIN, Direction.SOUTH));
        }
        if (l >= 2) {
            int x0 = l >= 5 ? -6 : -3, x1 = l >= 5 ? 6 : 3;
            b.box(x0, -1, -4, x1, -1, -1, STONE);
            b.walls(x0, 0, -4, x1, 2, -1, WALL.defaultBlockState());
            b.clear(0, 0, -1, 0, 1, -1);
            if (l < 3) b.box(x0, 3, -4, x1, 3, -1, Blocks.POLISHED_BLACKSTONE_SLAB);
            if (l >= 3) {
                b.gableRoofX(x0 - (l >= 5 ? 0 : 1), x1 + (l >= 5 ? 0 : 1), -5, 0, 3, ROOF, Blocks.DEEPSLATE_TILES);
                // Фронтоны
                for (int y = 3; y <= 4; y++) {
                    for (int z = -4 + (y - 3); z <= -1 - (y - 3); z++) {
                        b.set(x0, y, z, WALL);
                        b.set(x1, y, z, WALL);
                    }
                }
                for (int x = x0 + 2; x <= x1 - 2; x += 2) {
                    if (x != 0) b.set(x, 1, -1, GLASS);
                }
            }
            if (l >= 5) {
                // Фахверк: брёвна по углам и через три блока
                for (int x = x0; x <= x1; x += 3) {
                    b.pillar(x, 0, -1, 2, LOG);
                    b.pillar(x, 0, -4, 2, LOG);
                }
            }
        }
        if (l >= 4) {
            b.set(-5, 0, 3, Blueprint.facing(Blocks.ANVIL, Direction.EAST));
            b.set(5, 0, 3, Blocks.GRINDSTONE);
            Block lamp = l >= 8 ? Blocks.SOUL_LANTERN : Blocks.LANTERN;
            b.set(-6, 1, 0, lamp);
            b.set(6, 1, 0, lamp);
            b.set(-6, 1, 4, lamp);
            b.set(6, 1, 4, lamp);
        }
        if (l >= 6) {
            b.set(-4, 2, 0, Blueprint.facing(Blocks.PURPLE_WALL_BANNER, Direction.SOUTH));
            b.set(4, 2, 0, Blueprint.facing(Blocks.PURPLE_WALL_BANNER, Direction.SOUTH));
            b.set(-5, 0, 1, Blocks.TARGET);
            b.set(-5, 1, 1, Blocks.TARGET);
            b.set(5, 0, 1, Blocks.TARGET);
        }
        if (l >= 7) {
            // Труба с дымом
            b.pillar(4, 3, -3, 6, WALL);
            b.set(4, 7, -3, Blueprint.lit(Blocks.CAMPFIRE));
        }
        if (l >= 9) {
            // Сторожевая башня в западном конце зала
            b.box(-6, 0, -4, -4, 8, -2, WALL);
            b.set(-5, 4, -2, GLASS);
            b.set(-5, 7, -2, GLASS);
            b.crenels(-6, 9, -4, -4, -2, WALL);
        }
        if (l >= 10) {
            b.set(-5, 9, -3, Blocks.AMETHYST_BLOCK);
            b.set(-5, 10, -3, up(Blocks.AMETHYST_CLUSTER));
            b.set(-1, 1, 4, Blueprint.lit(Blocks.SOUL_CAMPFIRE));
            b.set(1, 1, 4, Blueprint.lit(Blocks.SOUL_CAMPFIRE));
            b.set(-1, 0, 4, WALL);
            b.set(1, 0, 4, WALL);
        }
    }

    // ===== Алтарь Возврата 9 × 9 =====

    /**
     * Алтарь Возвращения (референс: круглый помост со ступенью, светящийся рунный круг, столбы по
     * углам и фонари по сторонам света, парящая фигура/кристалл над центром).
     */
    private static void altar(Blueprint b, int l) {
        b.box(-4, -1, -4, 4, -1, 4, Blocks.POLISHED_DEEPSLATE);
        // Круглый помост: ступень-кольцо из плит и сам диск
        b.ring(0, 0, 0, 3.6, 4.1, Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState());
        b.disc(0, 0, 0, 3.2, Blocks.POLISHED_DEEPSLATE);
        b.set(0, 0, 0, ACCENT);
        if (l >= 2) {
            // Рунный круг, вровень с помостом
            b.ring(0, 0, 0, 2.4, 2.6, Blocks.AMETHYST_BLOCK.defaultBlockState());
        }
        if (l >= 3) {
            // Лучи от центра к кругу — «звезда»
            for (Direction d : Direction.Plane.HORIZONTAL) b.set(d.getStepX(), 0, d.getStepZ(), Blocks.CRYING_OBSIDIAN);
        }
        int pillar = l >= 9 ? 5 : l >= 6 ? 4 : l >= 4 ? 3 : 2;
        if (l >= 4) {
            // Столбы по углам за помостом
            for (int sx = -4; sx <= 4; sx += 8)
                for (int sz = -4; sz <= 4; sz += 8) {
                    b.pillar(sx, 0, sz, pillar - 1, WALL);
                    b.set(sx, pillar, sz, l >= 9 ? GLOW : TRIM);
                    if (l >= 7) b.set(sx, pillar + 1, sz, up(Blocks.AMETHYST_CLUSTER));
                }
        }
        if (l >= 5) {
            // Фонари по сторонам света на ступени
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = d.getStepX() * 4, z = d.getStepZ() * 4;
                b.set(x, 0, z, Blocks.POLISHED_BLACKSTONE_WALL);
                b.set(x, 1, z, Blocks.SOUL_LANTERN);
            }
        }
        if (l >= 6) {
            // Свечи внутри круга
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2) b.set(sx * 2, 1, sz * 2, candles(l >= 8 ? 4 : 2));
        }
        if (l >= 8) {
            // Обелиск в центре
            b.pillar(0, 1, 0, 2, ACCENT);
            b.set(0, 3, 0, up(Blocks.AMETHYST_CLUSTER));
        }
        if (l >= 10) {
            // Парящий кристалл и «нимб» над кругом
            b.set(0, 6, 0, ACCENT);
            b.set(0, 7, 0, Blocks.AMETHYST_BLOCK);
            b.set(0, 8, 0, up(Blocks.AMETHYST_CLUSTER));
            b.set(0, 5, 0, Blueprint.facing(Blocks.AMETHYST_CLUSTER, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) b.set(d.getStepX(), 6, d.getStepZ(), Blueprint.facing(Blocks.END_ROD, d));
            for (int i = 0; i < 16; i++) {
                double a = Math.PI * 2 * i / 16;
                if ((i & 1) == 0) b.set((int) Math.round(Math.cos(a) * 2.6), 4, (int) Math.round(Math.sin(a) * 2.6), Blocks.AMETHYST_BLOCK);
            }
        }
    }

    // ===== Кузня 11 × 9 =====

    private static void forge(Blueprint b, int l) {
        b.box(-5, -1, -4, 5, -1, 4, STONE);
        // Горн 3 × 3 сзади с синим огнём в устье
        b.box(-1, 0, -4, 1, 2, -2, WALL);
        b.set(0, 0, -2, Blocks.SOUL_SOIL);
        b.set(0, 1, -2, Blocks.SOUL_FIRE);
        b.set(-1, 0, -1, Blueprint.facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
        b.set(1, 0, -1, Blocks.SMITHING_TABLE);
        b.set(0, 0, 2, Blueprint.facing(Blocks.ANVIL, Direction.EAST));
        int chimney = l >= 5 ? 8 : l >= 2 ? 6 : 4;
        {
            b.walls(-1, 3, -4, 1, chimney, -2, WALL.defaultBlockState());
            if (l >= 5) b.crenels(-1, chimney + 1, -4, 1, -2, WALL);
            if (l >= 10) {
                b.walls(-1, 4, -4, 1, 4, -2, ACCENT.defaultBlockState());
                b.set(0, chimney, -3, Blueprint.lit(Blocks.SOUL_CAMPFIRE));
            }
        }
        if (l >= 3) {
            // Стены мастерской
            b.box(-5, 0, -4, -5, 2, 1, WALL);
            b.box(-5, 0, -4, -2, 2, -4, WALL);
            b.box(2, 0, -4, 4, 2, -4, WALL);
            b.set(-5, 1, -2, GLASS);
        }
        if (l >= 4) {
            // Медные трубы к закалочной бочке
            b.set(2, 3, -3, Blocks.CUT_COPPER);
            b.set(3, 3, -3, Blocks.CUT_COPPER);
            b.pillar(3, 1, -3, 2, Blocks.CUT_COPPER);
            b.set(3, 0, -2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
            b.set(4, 3, -3, Blueprint.facing(Blocks.LIGHTNING_ROD, Direction.EAST));
        }
        if (l >= 5) b.set(-2, 0, 2, Blocks.GRINDSTONE);
        if (l >= 6) {
            // Навес над наковальней
            for (int x = -4; x <= 4; x += 8) {
                b.pillar(x, 0, 3, 2, FENCE);
                b.pillar(x, 0, -1, 2, FENCE);
            }
            b.box(-4, 3, -1, 4, 3, 3, Blocks.POLISHED_BLACKSTONE_SLAB);
            b.clear(-1, 3, -1, 1, 3, -1);
        }
        if (l >= 7) {
            b.set(4, 0, 3, Blocks.BARREL);
            b.set(3, 0, 3, Blocks.BARREL);
            b.set(4, 1, 3, Blocks.AMETHYST_BLOCK);
            b.set(3, 1, 3, up(Blocks.AMETHYST_CLUSTER));
        }
        if (l >= 8) {
            b.pillar(-4, 0, -3, 6, WALL);
            b.set(-4, 7, -3, Blueprint.lit(Blocks.CAMPFIRE));
            b.set(0, 2, -1, GLOW);
        }
        if (l >= 9) {
            for (int y = 0; y <= 2; y++) {
                b.set(-2, y, -3, Blocks.WAXED_CUT_COPPER);
                b.set(2, y, -3, Blocks.WAXED_CUT_COPPER);
            }
            b.set(-1, chimney + 2, -4, up(Blocks.LIGHTNING_ROD));
            b.set(1, chimney + 2, -2, up(Blocks.LIGHTNING_ROD));
        }
        if (l >= 10) {
            b.set(-3, 2, 1, Blueprint.facing(Blocks.PURPLE_WALL_BANNER, Direction.SOUTH));
        }
    }

    // ===== Скрипторий 7 × 7 =====

    /**
     * Башня-библиотека (референс: узкая башня, стрельчатые окна со светом, расширенный венец с зубцами,
     * полумесяцы, парящий кристалл; столы с книгами у подножия). Уровни наращивают высоту ярусами,
     * каждый ярус — карниз; с 6 уровня венец шире ствола.
     */
    private static void scriptorium(Blueprint b, int l) {
        b.box(-3, -1, -3, 3, -1, 3, STONE);
        int top = l >= 9 ? 16 : l >= 7 ? 14 : l >= 5 ? 12 : l >= 3 ? 9 : l >= 2 ? 7 : 4;
        // Ствол 5 × 5, углы — резные пилястры
        b.walls(-2, 0, -2, 2, top, 2, WALL.defaultBlockState());
        for (int sx = -2; sx <= 2; sx += 4)
            for (int sz = -2; sz <= 2; sz += 4) b.pillar(sx, 0, sz, top, l >= 4 ? TRIM : STONE);
        b.box(-1, top, -1, 1, top, 1, STONE);
        // Цоколь вокруг ствола
        b.ring(0, 0, 0, 3, 3, Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState());
        for (int sx = -3; sx <= 3; sx += 6)
            for (int sz = -3; sz <= 3; sz += 6) b.clear(sx, 0, sz);
        // Стрельчатый вход
        b.clear(0, 0, 2, 0, 1, 2);
        b.clear(0, 0, 3);
        b.set(0, 2, 2, TRIM);
        b.set(-1, 2, 2, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, true));
        b.set(1, 2, 2, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, true));
        // Стол со свечой у входа — рабочее место
        b.set(-3, 0, 1, Blueprint.facing(Blocks.LECTERN, Direction.EAST));
        b.set(-3, 0, 2, candles(2));
        // Ярусы: стрельчатые окна со светом внутри и карниз
        for (int y = 3; y + 2 < top; y += 4) {
            if (l < 2) break;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (d == Direction.SOUTH && y < 4) continue;
                int wx = d.getStepX() * 2, wz = d.getStepZ() * 2;
                b.set(wx, y, wz, GLASS);
                b.set(wx, y + 1, wz, GLASS);
                b.set(wx - d.getStepX(), y, wz - d.getStepZ(), GLOW);
            }
            if (l >= 3 && y + 3 < top) {
                // Карниз: ступени наружу по кругу ствола
                for (int i = -2; i <= 2; i++) {
                    b.set(i, y + 3, -3, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.SOUTH, true));
                    b.set(i, y + 3, 3, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH, true));
                    b.set(-3, y + 3, i, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, true));
                    b.set(3, y + 3, i, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, true));
                }
            }
        }
        if (l >= 3) {
            b.box(-1, 0, -1, 1, Math.min(top - 1, 5), -1, Blocks.BOOKSHELF);
            // Золотой полумесяц на фасаде под венцом
            int my = top - 4;
            int[][] moon = {{-1, 0}, {-1, 1}, {0, -1}, {0, 2}};
            if (top > 8) for (int[] m : moon) b.set(m[0], my + m[1], 3, Blocks.GOLD_BLOCK);
        }
        if (l >= 4 && l < 6) b.crenels(-2, top + 1, -2, 2, 2, WALL);
        if (l >= 5) {
            // Второй стол справа
            b.set(3, 0, -1, Blueprint.facing(Blocks.LECTERN, Direction.WEST));
            b.set(3, 0, 1, Blocks.POLISHED_BLACKSTONE_WALL);
            b.set(3, 1, 1, up(Blocks.AMETHYST_CLUSTER));
        }
        if (l >= 6) {
            // Венец шире ствола: машикули (перевёрнутые ступени) и зубцы по краю 7 × 7
            for (int i = -3; i <= 3; i++) {
                b.set(i, top, -3, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.SOUTH, true));
                b.set(i, top, 3, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH, true));
                b.set(-3, top, i, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, true));
                b.set(3, top, i, Blueprint.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, true));
            }
            b.box(-3, top + 1, -3, 3, top + 1, 3, STONE);
            b.crenels(-3, top + 2, -3, 3, 3, WALL);
            // Угловые башенки с полумесяцем-светом
            for (int sx = -3; sx <= 3; sx += 6)
                for (int sz = -3; sz <= 3; sz += 6) {
                    b.set(sx, top + 2, sz, WALL);
                    b.set(sx, top + 3, sz, l >= 9 ? GLOW : WALL);
                }
        }
        int roof = l >= 6 ? top + 1 : top;
        if (l >= 7) {
            // Кристалл знаний на пьедестале
            b.set(0, roof + 1, 0, TRIM);
            b.set(0, roof + 2, 0, Blocks.AMETHYST_BLOCK);
            b.set(0, roof + 3, 0, up(Blocks.AMETHYST_CLUSTER));
        }
        if (l >= 8) {
            b.set(1, roof + 1, 1, Blocks.ENCHANTING_TABLE);
            b.set(-1, roof + 1, -1, Blueprint.facing(Blocks.LECTERN, Direction.NORTH));
            // Стол у подножия слева сзади
            b.set(-3, 0, -2, Blocks.CHISELED_BOOKSHELF);
            b.set(-3, 1, -2, candles(3));
        }
        if (l >= 9) {
            for (int y = 1; y < top - 1; y++) b.set(0, y, 0, GLOW);
        }
        if (l >= 10) {
            // Парящий кристалл над венцом: без опоры, с лучами
            int cy = roof + 6;
            b.set(0, cy, 0, ACCENT);
            b.set(0, cy + 1, 0, Blocks.AMETHYST_BLOCK);
            b.set(0, cy - 1, 0, Blocks.AMETHYST_BLOCK);
            b.set(0, cy + 2, 0, up(Blocks.AMETHYST_CLUSTER));
            b.set(0, cy - 2, 0, Blueprint.facing(Blocks.AMETHYST_CLUSTER, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) b.set(d.getStepX(), cy, d.getStepZ(), Blueprint.facing(Blocks.END_ROD, d));
        }
    }

    // ===== Трансмутатор 11 × 9 =====

    private static void transmuter(Blueprint b, int l) {
        b.box(-5, -1, -4, 5, -1, 4, Blocks.POLISHED_DEEPSLATE);
        // Машина справа
        b.box(2, 0, -3, 4, 2, -1, STONE);
        b.set(3, 1, -1, Blocks.CUT_COPPER);
        b.set(3, 0, 0, Blueprint.facing(Blocks.STONECUTTER, Direction.SOUTH));
        if (l >= 2) {
            // Колба Пустоты слева
            b.box(-4, 0, -3, -2, 0, -1, STONE);
            b.walls(-4, 1, -3, -2, 3, -1, Blocks.TINTED_GLASS.defaultBlockState());
            for (int y = 1; y <= 3; y += 2) {
                b.set(-3, y, -3, GLASS);
                b.set(-3, y, -1, GLASS);
            }
            b.pillar(-3, 1, -2, 3, ACCENT);
            b.box(-4, 4, -3, -2, 4, -1, STONE);
        }
        if (l >= 3) {
            for (int x = -1; x <= 1; x++) b.set(x, 2, -2, Blueprint.axis(Blocks.CUT_COPPER, Direction.Axis.X));
            b.set(-1, 1, -2, Blocks.CUT_COPPER);
            b.set(1, 1, -2, Blocks.CUT_COPPER);
        }
        if (l >= 4) {
            b.set(3, 3, -2, Blocks.HOPPER);
            b.set(4, 0, 1, Blocks.BARREL);
            b.set(2, 0, 1, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        }
        if (l >= 5) {
            b.walls(-4, 0, -3, -2, 0, -1, Blocks.COPPER_BLOCK.defaultBlockState());
            b.walls(-4, 4, -3, -2, 4, -1, Blocks.COPPER_BLOCK.defaultBlockState());
            b.set(-3, 4, -2, STONE);
        }
        if (l >= 6) {
            // Вторая колба поменьше
            b.set(-4, 0, 2, STONE);
            b.pillar(-4, 1, 2, 2, Blocks.TINTED_GLASS);
            b.set(-4, 3, 2, Blocks.COPPER_BLOCK);
            b.set(-3, 1, 2, Blocks.CUT_COPPER);
            b.set(-3, 1, 1, Blocks.CUT_COPPER);
            b.set(-3, 1, 0, Blocks.CUT_COPPER);
        }
        if (l >= 7) {
            // Ящики с готовыми рудами
            b.set(0, 0, 3, Blocks.RAW_IRON_BLOCK);
            b.set(1, 0, 3, Blocks.RAW_GOLD_BLOCK);
            b.set(-1, 0, 3, Blocks.RAW_COPPER_BLOCK);
            b.set(0, 1, 3, Blocks.DIAMOND_ORE);
        }
        if (l >= 8) {
            b.pillar(4, 3, -3, 6, Blocks.CUT_COPPER);
            b.set(4, 7, -3, up(Blocks.LIGHTNING_ROD));
        }
        if (l >= 9) {
            b.set(-4, 5, -3, up(Blocks.END_ROD));
            b.set(-2, 5, -1, up(Blocks.END_ROD));
            b.set(-4, 5, -1, up(Blocks.END_ROD));
            b.set(-2, 5, -3, up(Blocks.END_ROD));
            b.set(3, 2, -1, GLOW);
        }
        if (l >= 10) {
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                b.set(-3 + (int) Math.round(Math.cos(a) * 2.5), 7, -2 + (int) Math.round(Math.sin(a) * 2.5),
                        (i & 1) == 0 ? ACCENT : Blocks.AMETHYST_BLOCK);
            }
        }
    }
}
