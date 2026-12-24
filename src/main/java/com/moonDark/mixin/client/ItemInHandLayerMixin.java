package com.moonDark.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.moonDark.client.sword.SwordMotion;
import com.moonDark.item.MoonDark.MoonDarkSword;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кисть при взмахе мечом Монарха: клинок идёт за рукой, а не торчит под прямым углом. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void moonDark$wrist(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose,
                                MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(entity instanceof Player player) || arm != player.getMainArm() || !(stack.getItem() instanceof MoonDarkSword)) return;
        float[] wrist = SwordMotion.wrist(player);
        if (wrist == null) return;
        pose.mulPose(Axis.ZP.rotationDegrees(wrist[1]));
        pose.mulPose(Axis.XP.rotationDegrees(wrist[0]));
    }
}
