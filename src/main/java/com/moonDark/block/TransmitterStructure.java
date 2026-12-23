package com.moonDark.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Схема «Алтаря» Передатчика (правки 8) — одна на проверку ступени, окно сборки, призрак в мире и
 * витрины. Ступень II — четыре пилона высотой в два блока по диагоналям через клетку (±2, ±2);
 * ступень III — ещё и плита 3 × 3 из Камня алтаря под Передатчиком.
 */
public final class TransmitterStructure {

    private TransmitterStructure() {
    }

    /** Блок схемы: смещение от Передатчика, нужный блок, ступень, для которой нужен. */
    public record Part(BlockPos offset, Block block, int tier) {

        /** Подходит ли блок. Прямо под Передатчиком вместо камня алтаря можно поставить воронку или порт — выход ресурсов. */
        public boolean fits(BlockState s) {
            return s.is(block) || offset.equals(BlockPos.ZERO.below())
                    && (s.getBlock() instanceof net.minecraft.world.level.block.HopperBlock || s.getBlock() instanceof TransmitterPortBlock);
        }
    }

    public enum State { OK, MISSING, WRONG }

    public record Check(Part part, BlockPos pos, State state) {
    }

    private static List<Part> parts;

    public static List<Part> parts() {
        if (parts == null) {
            List<Part> out = new ArrayList<>();
            for (int sx = -2; sx <= 2; sx += 4)
                for (int sz = -2; sz <= 2; sz += 4) {
                    out.add(new Part(new BlockPos(sx, 0, sz), ModBlocks.TRANSMITTER_PYLON.get(), 2));
                    out.add(new Part(new BlockPos(sx, 1, sz), ModBlocks.TRANSMITTER_PYLON.get(), 2));
                }
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) out.add(new Part(new BlockPos(dx, -1, dz), ModBlocks.ALTAR_STONE.get(), 3));
            parts = List.copyOf(out);
        }
        return parts;
    }

    /** Состояние каждой части у Передатчика в {@code core}. */
    public static List<Check> check(Level level, BlockPos core) {
        List<Check> out = new ArrayList<>();
        for (Part p : parts()) {
            BlockPos pos = core.offset(p.offset());
            BlockState s = level.getBlockState(pos);
            State st = p.fits(s) ? State.OK : s.canBeReplaced() ? State.MISSING : State.WRONG;
            out.add(new Check(p, pos, st));
        }
        return out;
    }

    /** Ступень по постройке: следующая засчитывается, только если готова предыдущая. */
    public static int tier(Level level, BlockPos core) {
        int tier = 1;
        for (int t = 2; t <= 3; t++) {
            for (Part p : parts()) {
                if (p.tier() == t && !p.fits(level.getBlockState(core.offset(p.offset())))) return tier;
            }
            tier = t;
        }
        return tier;
    }

    /** Сколько частей ступени готово / всего. */
    public static int[] progress(List<Check> checks, int tier) {
        int ok = 0, all = 0;
        for (Check c : checks) {
            if (c.part().tier() != tier) continue;
            all++;
            if (c.state() == State.OK) ok++;
        }
        return new int[]{ok, all};
    }

    /** Достроить до ступени (витрины, проверки). Пилоны ставятся снизу вверх — облик частей сходится. */
    public static void build(Level level, BlockPos core, int tier) {
        for (Part p : parts()) {
            BlockPos pos = core.offset(p.offset());
            if (p.tier() > tier) {
                if (p.offset().getY() >= 0) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                continue; // пол под Передатчиком не трогаем
            }
            level.setBlock(pos, Block.updateFromNeighbourShapes(p.block().defaultBlockState(), level, pos), Block.UPDATE_ALL);
        }
    }
}
