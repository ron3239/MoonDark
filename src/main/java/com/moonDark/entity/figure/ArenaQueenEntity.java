package com.moonDark.entity.figure;

import com.moonDark.entity.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.List;

/**
 * Ферзь «Расчёта»: ходит по прямым и диагоналям. Движение по клеткам — от ладьи, облик свой:
 * парящая королева, которая разворачивается лицом по ходу.
 */
public class ArenaQueenEntity extends ArenaRookEntity {

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("arena_queen.idle"), WALK = RawAnimation.begin().thenLoop("arena_queen.walk");

    public ArenaQueenEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    public ArenaQueenEntity(Level level, BlockPos spawnPos, double damage) {
        super(ModEntities.ARENA_QUEEN.get(), level, spawnPos, damage);
        setYRot(90); // к площадке входа
    }

    @Override
    public void startMovePath(BlockPos start, List<BlockPos> path) {
        super.startMovePath(start, path);
        BlockPos end = path.getLast();
        setYRot((float) Math.toDegrees(Math.atan2(-(end.getX() - start.getX()), end.getZ() - start.getZ())));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 6, state -> state.setAndContinue(isGliding() ? WALK : IDLE)));
    }
}
