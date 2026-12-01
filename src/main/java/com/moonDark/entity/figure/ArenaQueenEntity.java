package com.moonDark.entity.figure;

import com.moonDark.entity.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Ферзь «Расчёта»: ходит по прямым и диагоналям до края доски.
 * Движение то же, что у ладьи (путь по клеткам); модель — ладьи с другой текстурой,
 * пока нет своей (TODO(art): модель ферзя по референсу judgment_pieces).
 */
public class ArenaQueenEntity extends ArenaRookEntity {

    public ArenaQueenEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    public ArenaQueenEntity(Level level, BlockPos spawnPos, double damage) {
        super(ModEntities.ARENA_QUEEN.get(), level, spawnPos, damage);
    }
}
