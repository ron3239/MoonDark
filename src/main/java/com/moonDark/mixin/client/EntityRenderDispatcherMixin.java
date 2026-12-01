package com.moonDark.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.moonDark.client.hackvisual.HackVisuals;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ЭКСПЕРИМЕНТ (этап 3а): единая точка для любых рендереров сущностей.
 * <p>
 * Подменяет источник буферов только для вызова {@code EntityRenderer.render} —
 * тень под мобом, огонь и хитбокс рисуются как обычно. Подходит для ванильных
 * рендереров, GeckoLib и рендереров других модов, потому что все они
 * отдают вершины через переданный {@link MultiBufferSource}.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @ModifyArg(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render"
                    + "(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            index = 4)
    private MultiBufferSource moonDark$shadowBuffers(Entity entity, float yaw, float partialTicks,
                                                     PoseStack poseStack, MultiBufferSource buffers, int light) {
        return HackVisuals.apply(entity, buffers);
    }

    @Inject(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render"
                    + "(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    shift = At.Shift.AFTER))
    private void moonDark$finishShadowPass(Entity entity, double x, double y, double z, float rotationYaw,
                                           float partialTicks, PoseStack poseStack, MultiBufferSource buffers,
                                           int packedLight, CallbackInfo ci) {
        HackVisuals.afterRender();
    }
}
