package com.moonDark.event;//package com.moonDark.event;
//
//import com.moonDark.MoonDark;
//import com.moonDark.item.Items;
//import com.mojang.blaze3d.vertex.PoseStack;
//import com.mojang.math.Axis;
//import net.minecraft.client.Minecraft;
//import net.minecraft.client.player.AbstractClientPlayer;
//import net.minecraft.world.item.ItemDisplayContext;
//import net.minecraft.world.item.ItemStack;
//import net.minecraftforge.api.distmarker.Dist;
//import net.minecraftforge.client.event.RenderPlayerEvent;
//import net.minecraftforge.eventbus.api.SubscribeEvent;
//import net.minecraftforge.fml.common.Mod;
//
//@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
//public class ClientEventHandler {
//
//    @SubscribeEvent
//    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
//        AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
//
//        // Проверяем, есть ли меч в инвентаре и не в руках
//        if (hasMoonDarkSwordInInventory(player) && !isHoldingMoonDarkSword(player)) {
//            PoseStack poseStack = event.getPoseStack();
//
//            poseStack.pushPose();
//
//            // ===== 1. ПОВОРОТ В СТОРОНУ ТЕЛА =====
//            float bodyYaw = player.yBodyRot;
//            poseStack.mulPose(Axis.YP.rotationDegrees(0 - bodyYaw));
//
//            // ===== 2. ПОЗИЦИЯ НА ЛЕВОЙ НОГЕ =====
//            poseStack.translate(-0.23F, 0.6F, 0.0F);
//
//            // ===== 3. ПОВОРОТ МЕЧА =====
//            poseStack.mulPose(Axis.XP.rotationDegrees(-90F));м
//            poseStack.mulPose(Axis.ZP.rotationDegrees(45F));
//
//            // ===== 4. МАСШТАБ =====
//            poseStack.scale(0.6F, 0.6F, 0.6F);
//
//            // ===== 5. РЕНДЕР МЕЧА =====
//            ItemStack sword = new ItemStack(Items.MOONDARK_SWORD.get());
//            Minecraft.getInstance().getItemRenderer().renderStatic(
//                    sword,
//                    ItemDisplayContext.FIXED,
//                    0xF000F0,
//                    0,
//                    poseStack,
//                    Minecraft.getInstance().renderBuffers().bufferSource(),
//                    player.level(),
//                    0
//            );
//
//            poseStack.popPose();
//        }
//    }
//
//    private static boolean hasMoonDarkSwordInInventory(AbstractClientPlayer player) {
//        for (ItemStack stack : player.getInventory().items) {
//            if (stack.getItem() == Items.MOONDARK_SWORD.get()) {
//                return true;
//            }
//        }
//        return false;
//    }
//
//    private static boolean isHoldingMoonDarkSword(AbstractClientPlayer player) {
//        ItemStack mainHand = player.getMainHandItem();
//        ItemStack offHand = player.getOffhandItem();
//        return mainHand.getItem() == Items.MOONDARK_SWORD.get() ||
//                offHand.getItem() == Items.MOONDARK_SWORD.get();
//    }
//}