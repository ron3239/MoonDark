package com.moonDark.utils;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Безопасное место для возвращения игрока из Разлома и Владений (правки 8: после выхода игрок
 * появлялся в воздухе — у трещины на склоне, над обрывом — и разбивался).
 */
public final class SafeSpot {

    /** Насколько выше и ниже точки искать опору. */
    private static final int UP = 3, DOWN = 6, RADIUS = 3;

    private SafeSpot() {
    }

    /** Стоять можно: под ногами твёрдо, ноги и голова свободны, не в жидкости. */
    public static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return false;
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) return false;
        if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return false;
        return !level.getFluidState(feet).is(FluidTags.LAVA) && !level.getFluidState(below).is(FluidTags.LAVA);
    }

    /**
     * Ближайшая к {@code wanted} точка, где можно стоять: сначала по вертикали в том же столбце,
     * затем по кругу до {@link #RADIUS} блоков; не нашлось — поверхность столбца.
     */
    public static Vec3 find(ServerLevel level, Vec3 wanted) {
        BlockPos base = BlockPos.containing(wanted);
        level.getChunk(base.getX() >> 4, base.getZ() >> 4);
        for (int r = 0; r <= RADIUS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    BlockPos column = base.offset(dx, 0, dz);
                    for (int dy = 0; dy <= DOWN + UP; dy++) {
                        // 0, −1, +1, −2, +2 … но вниз дальше, чем вверх
                        int off = dy % 2 == 0 ? -dy / 2 : (dy + 1) / 2;
                        if (off > UP || off < -DOWN) continue;
                        BlockPos feet = column.above(off);
                        if (standable(level, feet)) {
                            return r == 0 && off == 0 ? new Vec3(wanted.x, feet.getY(), wanted.z) : Vec3.atBottomCenterOf(feet);
                        }
                    }
                }
            }
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
        return new Vec3(wanted.x, top, wanted.z);
    }

    /** Перенести игрока в безопасное место рядом с точкой, без накопленного падения. */
    public static void teleport(ServerPlayer player, ServerLevel level, Vec3 wanted, float yaw, float pitch) {
        Vec3 at = find(level, wanted);
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        // getOnPos() иначе читает опору из прошлого мира по старым координатам
        // и синхронно загружает удалённый чанк на первом такте движения.
        player.setOnGround(false);
        player.teleportTo(level, at.x, at.y, at.z, yaw, pitch);
        player.fallDistance = 0;
    }
}
