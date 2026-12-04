package com.moonDark.mixin;

import com.moonDark.army.Warriors;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Воины армии не исчезают: ни по дальности, ни на «Мирной» сложности (взломанные зомби,
 * скелеты и шаблоны MoonDark — враждебные мобы, и ванилла удалила бы их), и не горят на солнце.
 */
@Mixin(Mob.class)
public abstract class MobMixin {

    @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
    private void moonDark$keepWarriors(CallbackInfo ci) {
        if (Warriors.isWarrior((Mob) (Object) this)) ci.cancel();
    }

    /** Воины-нежить (зомби, скелеты) не горят на солнце: они тени, а не мертвецы. */
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void moonDark$noSunBurn(CallbackInfoReturnable<Boolean> cir) {
        if (Warriors.isWarrior((Mob) (Object) this)) cir.setReturnValue(false);
    }
}
