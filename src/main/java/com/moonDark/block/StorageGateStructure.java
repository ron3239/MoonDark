package com.moonDark.block;

import com.moonDark.block.ThemeBlocks.Form;
import com.moonDark.block.ThemeBlocks.Theme;
import com.moonDark.block.TransmitterStructure.Check;
import com.moonDark.block.TransmitterStructure.Part;
import com.moonDark.block.TransmitterStructure.State;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Схема «Врат Склада» (правки 4): арка 5 × 5 вокруг ядра, стоящего в середине нижнего ряда. Одна на
 * проверку, призрак, окно сборки и JEI. Схема описана лицом на север и поворачивается вместе с ядром.
 */
public final class StorageGateStructure {

    /** Проём внутри арки: в нём пелена, блоков быть не должно. */
    public static final int INNER = 1, HEIGHT = 5;

    private StorageGateStructure() {
    }

    private static List<Part> parts;

    public static List<Part> parts() {
        if (parts == null) {
            List<Part> out = new ArrayList<>();
            for (int s = -1; s <= 1; s += 2) {
                out.add(new Part(new BlockPos(s, 0, 0), ThemeBlocks.get(Theme.VOID, Form.PANEL), 2));
                out.add(new Part(new BlockPos(s * 2, 0, 0), ModBlocks.ALTAR_STONE.get(), 2));
                for (int y = 1; y <= 3; y++) out.add(new Part(new BlockPos(s * 2, y, 0), ThemeBlocks.get(Theme.VOID, Form.PILLAR), 2));
                out.add(new Part(new BlockPos(s * 2, 4, 0), ThemeBlocks.get(Theme.VOID, Form.LAMP), 2));
                out.add(new Part(new BlockPos(s, 4, 0), ThemeBlocks.get(Theme.VOID, Form.BRICKS), 2));
            }
            out.add(new Part(new BlockPos(0, 4, 0), ThemeBlocks.get(Theme.VOID, Form.CRYSTAL), 2));
            parts = List.copyOf(out);
        }
        return parts;
    }

    /** Место части в мире: вдоль арки — вправо от лица ядра. */
    public static BlockPos at(BlockPos core, Direction facing, BlockPos offset) {
        Direction right = facing.getClockWise();
        return core.offset(right.getStepX() * offset.getX(), offset.getY(), right.getStepZ() * offset.getX());
    }

    public static List<Check> check(Level level, BlockPos core, Direction facing) {
        List<Check> out = new ArrayList<>();
        for (Part p : parts()) {
            BlockPos pos = at(core, facing, p.offset());
            BlockState s = level.getBlockState(pos);
            out.add(new Check(p, pos, s.is(p.block()) ? State.OK : s.canBeReplaced() ? State.MISSING : State.WRONG));
        }
        return out;
    }

    /** Арка собрана, проём свободен. */
    public static boolean formed(Level level, BlockPos core, Direction facing) {
        for (Part p : parts()) {
            if (!level.getBlockState(at(core, facing, p.offset())).is(p.block())) return false;
        }
        for (int x = -INNER; x <= INNER; x++)
            for (int y = 1; y < HEIGHT - 1; y++) {
                BlockPos pos = at(core, facing, new BlockPos(x, y, 0));
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return false;
            }
        return true;
    }

    /** Построить целиком (проверки, витрины). */
    public static void build(Level level, BlockPos core, Direction facing) {
        for (Part p : parts()) level.setBlock(at(core, facing, p.offset()), p.block().defaultBlockState(), Block.UPDATE_ALL);
    }
}
