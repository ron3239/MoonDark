package com.moonDark.dungeon.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.moonDark.dungeon.hall.PurgatoryKit.*;

/**
 * Зал Алтаря — конец данжа: колоннада ведёт в круглый зал без крыши, посреди на ступенях алтарь,
 * над ним в луче висит меч «Чёрная Луна». Вокруг — обломки фигур, которые не дошли.
 */
public final class AltarHall implements TrialHall {

    private static final int CX = 32, CZ = 16, RADIUS = 13, LANE = 4, TOP = 9;

    @Override
    public String id() {
        return "generated/altar";
    }

    private static double dist(int x, int z) {
        return Math.sqrt((x - CX) * (x - CX) + (z - CZ) * (z - CZ));
    }

    private static boolean inside(int x, int z) {
        return dist(x, z) <= RADIUS + 0.3 || x >= 2 && x < CX && Math.abs(z - CZ) <= LANE;
    }

    @Override
    public HallLayout place(ServerLevel level, BlockPos origin) {
        PurgatoryKit k = new PurgatoryKit(level, origin, 41);
        for (int x = 0; x <= CX + RADIUS + 2; x++) {
            for (int z = 0; z <= CZ * 2; z++) {
                if (inside(x, z)) {
                    k.set(x, -1, z, BRICKS);
                    floor(k, x, z);
                } else if (inside(x + 1, z) || inside(x - 1, z) || inside(x, z + 1) || inside(x, z - 1)
                        || inside(x + 1, z + 1) || inside(x - 1, z - 1) || inside(x + 1, z - 1) || inside(x - 1, z + 1)) wall(k, x, z);
            }
        }
        for (int x = 5; x <= 17; x += 4) {
            for (int s : new int[]{-3, 3}) {
                k.column(x, CZ + s, 1, 6, PILLAR);
                k.set(x, 1, CZ + s, CHISELED);
                k.set(x, 7, CZ + s, LAMP);
                k.set(x, 7, CZ + s / 3 * 2, BRICKS);
                k.set(x, 8, CZ + s / 3, BRICKS);
            }
            k.set(x, 8, CZ, INLAY);
        }
        rotunda(k);

        Map<String, List<BlockPos>> markers = new LinkedHashMap<>();
        BlockPos spawn = origin.offset(3, 1, CZ);
        markers.put(HallMarkers.SPAWN, List.of(spawn));
        markers.put(HallMarkers.ALTAR, List.of(origin.offset(CX, 3, CZ)));
        java.util.ArrayList<BlockPos> torches = new java.util.ArrayList<>();
        for (int dz : new int[]{-7, 0, 7}) {
            int x = CX + (dz == 0 ? 11 : 8);
            k.column(x, CZ + dz, 1, 5, PILLAR);
            k.set(x, 6, CZ + dz, CRYSTAL);
            k.torch(x - 1, 4, CZ + dz, Direction.WEST);
            torches.add(origin.offset(x - 1, 4, CZ + dz));
        }
        markers.put(HallMarkers.TORCH, torches);
        k.finish();
        return new HallLayout(spawn, -90, markers, HallStyle.PURGATORY);
    }

    private static void floor(PurgatoryKit k, int x, int z) {
        double d = dist(x, z);
        k.column(x, z, 1, TOP + 5, AIR);
        BlockState base = d <= RADIUS + 0.3 ? Math.round(d) % 4 == 0 ? INLAY : (x + z) % 2 == 0 ? TILES : STONE
                : z == CZ ? INLAY : (x + z) % 2 == 0 ? TILES : STONE;
        k.set(x, 0, z, base);
        // Ступени по полблока: наверх можно просто идти
        if (d <= 7.3) k.set(x, 1, z, d > 6.3 ? SLAB : d > 5.6 ? CHISELED : TILES);
        if (d <= 5.3) k.set(x, 2, z, d > 4.3 ? SLAB : d > 3.6 ? INLAY : STONE);
        if (d > 8 && (x * 3 + z * 5) % 11 == 0) k.set(x, 7, z, light(11));
        if (d > RADIUS && z == CZ && x % 4 == 3) k.set(x, 5, z, light(11));
    }

    private static void wall(PurgatoryKit k, int x, int z) {
        boolean round = x > CX - RADIUS - 1;
        int top = round ? TOP : 6;
        double angle = Math.toDegrees(Math.atan2(z - CZ, x - CX)) + 360;
        boolean pillar = round ? angle % 30 < 5 : x % 4 == 1;
        for (int y = -1; y <= top; y++) k.set(x, y, z, pillar ? y == 1 || y == 5 ? CHISELED : PILLAR : y == top ? INLAY : k.masonry());
        if (pillar) k.set(x, top + 1, z, round ? CRYSTAL : CHISELED);
    }

    private static void rotunda(PurgatoryKit k) {
        // Рёбра купола сходятся к кольцу; середина открыта для луча
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i + Math.PI / 8;
            for (double t = 0; t <= 1; t += 0.04) {
                double r = RADIUS + 1 - t * (RADIUS - 4);
                k.set((int) Math.round(CX + Math.cos(a) * r), TOP + 1 + (int) Math.round(Math.sin(t * Math.PI / 2) * 6), (int) Math.round(CZ + Math.sin(a) * r), BRICKS);
            }
        }
        for (int i = 0; i < 64; i++) {
            double a = Math.PI / 32 * i;
            k.set((int) Math.round(CX + Math.cos(a) * 5), TOP + 7, (int) Math.round(CZ + Math.sin(a) * 5), i % 8 == 4 ? LAMP : TILES);
        }
        // Алтарь: постамент, за ним маяк под фиолетовым стеклом
        // (луч бьёт позади меча — меч виден на его свету)
        for (int dx = 1; dx <= 3; dx++) for (int dz = -1; dz <= 1; dz++) k.set(CX + dx, 0, CZ + dz, Blocks.IRON_BLOCK.defaultBlockState());
        k.set(CX + 2, 1, CZ, Blocks.BEACON.defaultBlockState());
        k.set(CX + 2, 2, CZ, Blocks.PURPLE_STAINED_GLASS.defaultBlockState());
        k.set(CX, 3, CZ, PEDESTAL);
        for (int s : new int[]{-3, 3}) {
            k.set(CX, 3, CZ + s, CRYSTAL);
            k.set(CX + 3, 3, CZ + s / 3 * 2, CHISELED);
        }
        // Обломки фигур у стен, проход к алтарю свободен
        k.figure(CX - 5, 1, CZ - 9, PAWN, 0.34, 4, false);
        k.figure(CX + 1, 1, CZ - 10, ROOK, 0.36, 3, false);
        k.figure(CX - 4, 1, CZ + 9, BISHOP, 0.36, 5, false);
        k.figure(CX + 2, 1, CZ + 10, QUEEN, 0.34, 9, false);
        k.figure(-9, -4, CZ - 14, BISHOP, 1.0, 40, true);
        k.figure(8, -6, CZ + 20, QUEEN, 1.0, 13, true);
        k.figure(8, -6, CZ - 20, ROOK, 1.0, 40, true);
        k.figure(CX + 26, -6, CZ, PAWN, 1.4, 40, true);
    }
}
