package com.moonDark.dungeon.hall;

import com.moonDark.block.DungeonTorchBlock;
import com.moonDark.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Как выглядят изменяемые элементы зала: двери, плиты, руны, факелы.
 * <p>
 * Логика испытания говорит «дверь a открыта», а стиль решает, какими блоками
 * это показать. Когда автор заменит залы структурами, внешний вид можно
 * поменять здесь, не трогая механику.
 */
public class HallStyle {

    /** Стиль Чистилища по умолчанию (реквизит из раздела 12 геймкарты, пока ванильными блоками). */
    public static final HallStyle PURGATORY = new HallStyle();

    /** Высота рунной двери, блоки. */
    public static final int DOOR_HEIGHT = 3;

    public enum PlateState { IDLE, PRESSED, SACRIFICED }

    protected static final int FLAGS = Block.UPDATE_CLIENTS;

    // ===== Двери =====

    /** Закрыть или открыть дверь в колонне над полом (pos — уровень ног). */
    public void setDoor(ServerLevel level, BlockPos pos, boolean open) {
        BlockState state = open ? Blocks.AIR.defaultBlockState() : Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
        for (int dy = 0; dy < DOOR_HEIGHT; dy++) {
            level.setBlock(pos.above(dy), state, FLAGS);
        }
    }

    // ===== Плиты (блок пола под ногами) =====

    public void setPlate(ServerLevel level, BlockPos pos, PlateState state) {
        BlockState block = switch (state) {
            case IDLE -> Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
            case PRESSED -> Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
            case SACRIFICED -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
        };
        level.setBlock(pos.below(), block, FLAGS);
    }

    // ===== Руны «Тени» =====

    /**
     * Рунный маяк: под ногами маяк на железном основании, над ним фиолетовое стекло —
     * луч виден через весь зал. Активированная руна гасит луч.
     */
    public void buildRuneBase(ServerLevel level, BlockPos pos) {
        BlockPos beacon = pos.below();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(beacon.offset(dx, -1, dz), Blocks.IRON_BLOCK.defaultBlockState(), FLAGS);
            }
        }
        level.setBlock(beacon, Blocks.BEACON.defaultBlockState(), FLAGS);
    }

    public void setRune(ServerLevel level, BlockPos pos, boolean active) {
        level.setBlock(pos, active
                ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                : Blocks.MAGENTA_STAINED_GLASS.defaultBlockState(), FLAGS);
    }

    // ===== Факелы =====

    public void setTorch(ServerLevel level, BlockPos pos, boolean lit) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DungeonTorchBlock) {
            level.setBlock(pos, state.setValue(DungeonTorchBlock.LIT, lit), Block.UPDATE_ALL);
        } else {
            level.setBlock(pos, ModBlocks.FLAME.get().defaultBlockState().setValue(DungeonTorchBlock.LIT, lit),
                    Block.UPDATE_ALL);
        }
    }

    // ===== Пол особых клеток (для залов, построенных кодом) =====

    public BlockState wall() { return Blocks.DEEPSLATE_TILES.defaultBlockState(); }
    public BlockState floor() { return Blocks.POLISHED_DEEPSLATE.defaultBlockState(); }
    public BlockState foundation() { return Blocks.DEEPSLATE.defaultBlockState(); }
    public BlockState trainingFloor() { return Blocks.POLISHED_BLACKSTONE.defaultBlockState(); }
    public BlockState trapFloor() { return Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(); }
    public BlockState recordFloor() { return Blocks.LODESTONE.defaultBlockState(); }
    public BlockState exitFloor() { return Blocks.END_STONE_BRICKS.defaultBlockState(); }
    public BlockState torchGateFloor() { return Blocks.GILDED_BLACKSTONE.defaultBlockState(); }
    /** Невидимый свет под потолком: в измерении данжа нет неба. */
    public BlockState light() { return Blocks.LIGHT.defaultBlockState(); }
}
