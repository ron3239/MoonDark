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

    /**
     * Эффект порта (правки 8): только когда Алтарь, к которому он ведёт, собран полностью — по
     * граням порта медленно проходят искры, изредка «вдох» портала к ядру. Облик порта не меняется.
     */
    @Override
    public void animateTick(net.minecraft.world.level.block.state.BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (random.nextInt(3) != 0) return;
        TransmitterBlockEntity core = core(level, pos);
        if (core == null || TransmitterStructure.tier(level, core.getBlockPos()) < 3) return;
        Direction face = Direction.getRandom(random);
        double x = pos.getX() + 0.5 + face.getStepX() * 0.52 + (face.getStepX() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
        double y = pos.getY() + 0.5 + face.getStepY() * 0.52 + (face.getStepY() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
        double z = pos.getZ() + 0.5 + face.getStepZ() * 0.52 + (face.getStepZ() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
        level.addParticle(net.minecraft.core.particles.ParticleTypes.WITCH, x, y, z, 0, 0, 0);
        if (random.nextInt(4) == 0) {
            BlockPos c = core.getBlockPos();
            level.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5,
                    pos.getX() - c.getX(), pos.getY() - c.getY() - 0.3, pos.getZ() - c.getZ());
        }
    }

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
