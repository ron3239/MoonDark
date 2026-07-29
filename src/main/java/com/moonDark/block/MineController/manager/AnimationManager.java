package com.moonDark.block.MineController.manager;

import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import software.bernie.geckolib.animation.*;

/**
 * Управляет анимациями блока
 */
public class AnimationManager {

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    private static final RawAnimation RISING_ANIM = RawAnimation.begin().then("rising", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation FLOATING_ANIM = RawAnimation.begin().then("floating", Animation.LoopType.LOOP);

    private final MineControllerBlockEntity blockEntity;
    private boolean hasPlayedRising = false;
    private boolean isActive = false;

    public AnimationManager(MineControllerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<MineControllerBlockEntity> controller = new AnimationController<>(
                blockEntity, "controller", 0, this::animationPredicate
        );
        controllers.add(controller);
    }

    private PlayState animationPredicate(AnimationState<MineControllerBlockEntity> event) {
        AnimationController<?> controller = event.getController();

        if (isActive) {
            if (!hasPlayedRising) {
                controller.setAnimation(RISING_ANIM);
                if (controller.getAnimationState() == AnimationController.State.STOPPED) {
                    hasPlayedRising = true;
                    controller.setAnimation(FLOATING_ANIM);
                }
            } else {
                controller.setAnimation(FLOATING_ANIM);
            }
        } else {
            controller.setAnimation(IDLE_ANIM);
        }
        return PlayState.CONTINUE;
    }

    public void startAnimation() {
        this.isActive = true;
        this.hasPlayedRising = false;
        blockEntity.setChanged();
        blockEntity.syncToClient();
    }

    public void resetAnimation() {
        this.isActive = false;
        this.hasPlayedRising = false;
        blockEntity.setChanged();
        blockEntity.syncToClient();
    }

    public boolean isActive() { return isActive; }
    public boolean hasPlayedRising() { return hasPlayedRising; }
}