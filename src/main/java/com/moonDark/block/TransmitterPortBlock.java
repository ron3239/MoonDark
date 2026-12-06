package com.moonDark.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Порт Передатчика: ставится вплотную к Передатчику (с любой стороны) или к другому порту — цепочкой
 * до {@link #MAX_CHAIN} портов, чтобы воронки стояли за основанием ступени III. Воронка сверху или
 * сбоку кладёт во вход Передатчика, воронка снизу забирает выданное со склада. Сам ничего не хранит.
 */
public class TransmitterPortBlock extends Block {

    public TransmitterPortBlock(Properties properties) {
        super(properties);
    }

    public static final int MAX_CHAIN = 8;

    /** Передатчик, к которому ведёт порт (вплотную или через цепочку портов), или null. */
    @Nullable
    public static TransmitterBlockEntity core(Level level, BlockPos pos) {
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        queue.add(pos);
        seen.add(pos);
        while (!queue.isEmpty() && seen.size() <= MAX_CHAIN) {
            BlockPos at = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos next = at.relative(d);
                if (!level.isLoaded(next)) continue;
                if (level.getBlockEntity(next) instanceof TransmitterBlockEntity be) return be;
                if (level.getBlockState(next).getBlock() instanceof TransmitterPortBlock && seen.add(next)) queue.add(next);
            }
        }
        return null;
    }
}
