package com.moonDark.client.sword;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.moonDark.MoonDark;
import com.moonDark.item.MoonDark.MoonDarkSword;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;

/** Первое лицо с мечом Монарха: рука игрока держит меч и движется вместе с ним ({@link SwordMotion}). */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class SwordFirstPerson {

    /** Кулак относительно плеча модели, блоки. */
    private static final float FIST_X = -1 / 16F, FIST_Y = 10 / 16F;

    private SwordFirstPerson() {
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || event.getHand() != InteractionHand.MAIN_HAND || !(event.getItemStack().getItem() instanceof MoonDarkSword)) return;
        event.setCanceled(true);
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float m = left ? -1 : 1, rad = net.minecraft.util.Mth.DEG_TO_RAD;
        SwordMotion.View v = SwordMotion.first(player, event.getPartialTick(), event.getEquipProgress());
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        pose.pushPose();
        pose.translate(v.x() * m, v.y(), v.z());
        pose.mulPose(Axis.ZP.rotationDegrees(180)); // дальше — как у модели игрока: y вниз, −z вперёд
        pose.mulPose(new Quaternionf().rotationZYX(v.az() * rad * m, v.ay() * rad * m, v.ax() * rad));
        pose.translate(-FIST_X * m, -FIST_Y, 0);
        if (!player.isInvisible()) arm(player, left, pose, buffers, light);
        // Место предмета в руке — как в третьем лице (ItemInHandLayer)
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(m / 16F, 0.125F, -FIST_Y);
        pose.mulPose(Axis.ZP.rotationDegrees(v.roll() * m));
        pose.mulPose(Axis.XP.rotationDegrees(v.tilt()));
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, event.getItemStack(),
                left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, left, pose, buffers, light);
        pose.popPose();
    }

    private static void arm(AbstractClientPlayer player, boolean left, PoseStack pose, MultiBufferSource buffers, int light) {
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelPart arm = left ? model.leftArm : model.rightArm, sleeve = left ? model.leftSleeve : model.rightSleeve;
        var texture = player.getSkin().texture();
        boolean armShown = arm.visible, sleeveShown = sleeve.visible;
        arm.visible = true;
        sleeve.visible = player.isModelPartShown(left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE);
        for (ModelPart part : new ModelPart[]{arm, sleeve}) {
            part.setPos(0, 0, 0);
            part.setRotation(0, 0, 0);
            part.render(pose, buffers.getBuffer(part == arm ? RenderType.entitySolid(texture) : RenderType.entityTranslucent(texture)), light, OverlayTexture.NO_OVERLAY);
            part.resetPose();
        }
        arm.visible = armShown;
        sleeve.visible = sleeveShown;
    }
}
