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
 * это показать. Стены и пол залов из текстовых планов — тоже здесь: чёрный камень
 * Чистилища со светящимся поясом, чёрно-фиолетовый пол и обломки фигур в пустоте вокруг.
 */
public class HallStyle {

    /** Стиль Чистилища (реквизит из раздела 12 геймкарты). */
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
            // Факел крепится к стене: смотрит от неё
            net.minecraft.core.Direction facing = net.minecraft.core.Direction.NORTH;
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos back = pos.relative(side.getOpposite());
                if (level.getBlockState(back).isFaceSturdy(level, back, side)) {
                    facing = side;
                    break;
                }
            }
            level.setBlock(pos, ModBlocks.FLAME.get().defaultBlockState().setValue(DungeonTorchBlock.LIT, lit)
                    .setValue(DungeonTorchBlock.FACING, facing), Block.UPDATE_ALL);
        }
    }

    // ===== Пол особых клеток (для залов, построенных кодом) =====

    /** Кладка стены: цоколь, пояс рун на уровне глаз, светящийся венец; изредка трещина. */
    public BlockState wall(int x, int y, int z, boolean pillar) {
        if (pillar) return y == AsciiHall.WALL_HEIGHT + 2 ? PurgatoryKit.CRYSTAL : y == 1 || y == 5 ? PurgatoryKit.CHISELED : PurgatoryKit.PILLAR;
        int h = (x * 73 ^ z * 151 ^ y * 37) & 31;
        if (y == AsciiHall.WALL_HEIGHT) return PurgatoryKit.INLAY;
        if (y == 1) return PurgatoryKit.STONE;
        if (y == 3 && (x + z) % 5 == 0) return PurgatoryKit.CHISELED;
        return h == 0 ? PurgatoryKit.CRACK : h < 6 ? PurgatoryKit.STONE : PurgatoryKit.BRICKS;
    }

    public BlockState floor(int x, int z) {
        return (x + z) % 2 == 0 ? PurgatoryKit.TILES : PurgatoryKit.STONE;
    }

    /** Обломки фигур и глыбы в пустоте вокруг зала: на проходимость не влияют. */
    public void scenery(ServerLevel level, BlockPos origin, int width, int depth) {
        PurgatoryKit k = new PurgatoryKit(level, origin, width * 31L + depth);
        k.figure(8, -4, -13, PurgatoryKit.ROOK, 1.0, 40, true);
        k.figure(width - 10, -5, -13, PurgatoryKit.BISHOP, 1.0, 13, true);
        k.figure(width / 2, -6, depth + 12, PurgatoryKit.QUEEN, 1.0, 40, true);
        k.figure(width + 16, -5, depth / 2, PurgatoryKit.PAWN, 1.2, 40, true);
        k.figure(-15, -5, depth / 2, PurgatoryKit.PAWN, 1.1, 11, true);
        for (int i = 0; i < 10; i++) {
            boolean north = i % 2 == 0;
            k.debris(k.random().nextInt(width), 2 + k.random().nextInt(12), north ? -9 - k.random().nextInt(6) : depth + 8 + k.random().nextInt(6));
        }
    }

    public BlockState foundation() { return PurgatoryKit.BRICKS; }
    public BlockState trainingFloor() { return PurgatoryKit.INLAY; }
    public BlockState trapFloor() { return Blocks.RED_NETHER_BRICKS.defaultBlockState(); }
    public BlockState recordFloor() { return PurgatoryKit.CORE; }
    public BlockState exitFloor() { return PurgatoryKit.LAMP; }
    public BlockState torchGateFloor() { return Blocks.GILDED_BLACKSTONE.defaultBlockState(); }
    /** Невидимый свет под потолком: в измерении данжа нет неба. */
    public BlockState light() { return Blocks.LIGHT.defaultBlockState(); }
}
