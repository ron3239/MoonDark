package com.moonDark.mixin.client;

import com.moonDark.client.sword.SwordMotion;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Взмах мечом Монарха от третьего лица вместо обычного покачивания руки; остальные предметы не затронуты. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {

    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void moonDark$swordSwing(LivingEntity entity, float ageInTicks, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player && SwordMotion.poseBody((HumanoidModel<?>) (Object) this, player)) ci.cancel();
    }
}
