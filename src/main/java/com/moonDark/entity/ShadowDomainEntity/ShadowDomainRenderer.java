//package com.moonDark.entity.ShadowDomainEntity;
//
//import com.mojang.blaze3d.vertex.PoseStack;
//import com.mojang.blaze3d.vertex.VertexConsumer;
//import com.moonDark.MoonDark;
//import com.moonDark.entity.ShadowDomainEntity.ShadowDomainEntity;
//import net.minecraft.client.renderer.MultiBufferSource;
//import net.minecraft.client.renderer.RenderType;
//import net.minecraft.client.renderer.culling.Frustum;
//import net.minecraft.client.renderer.entity.EntityRenderer;
//import net.minecraft.client.renderer.entity.EntityRendererProvider;
//import net.minecraft.client.renderer.texture.OverlayTexture;
//import net.minecraft.resources.ResourceLocation;
//import org.joml.Matrix4f;
//
//public class ShadowDomainRenderer extends EntityRenderer<ShadowDomainEntity> {
//    // Текстура шума/кода Пустоты, которая будет наложена на сферу
//    private static final ResourceLocation TEXTURE = ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/ewq.png");
//
//    public ShadowDomainRenderer(EntityRendererProvider.Context context) {
//        super(context);
//    }
//
//    @Override
//    public void render(ShadowDomainEntity entity, float entityYaw, float partialTicks,
//                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
//
//        poseStack.pushPose();
//
//        VertexConsumer consumer = bufferSource.getBuffer(RenderType.energySwirl(TEXTURE, 0.0F, 0.0F));
//        Matrix4f matrix = poseStack.last().pose();
//
//        float radius = 25.0F;
//        int lats = 30;
//        int longs = 30;
//
//        // ===== ОТРИСОВЫВАЕМ ПОЛУСФЕРУ С ОБЕИХ СТОРОН =====
//        for (int side = 0; side < 2; side++) {
//            boolean flip = (side == 1); // Вторая сторона — перевёрнутая
//
//            for (int i = 0; i <= lats; i++) {
//                double lat0 = Math.PI * (-0.5 + (double) (i - 1) / lats);
//                double lat1 = Math.PI * (-0.5 + (double) i / lats);
//
//                float z0 = (float) Math.sin(lat0);
//                float zr0 = (float) Math.cos(lat0);
//                float z1 = (float) Math.sin(lat1);
//                float zr1 = (float) Math.cos(lat1);
//
//                for (int j = 0; j <= longs; j++) {
//                    double lng = 2 * Math.PI * (double) (j - 1) / longs;
//                    float x = (float) Math.cos(lng);
//                    float y = (float) Math.sin(lng);
//
//                    float u = (float) j / longs;
//                    float v = (float) i / lats;
//
//                    float nx = x * zr0;
//                    float ny = z0;
//                    float nz = y * zr0;
//                    float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
//                    if (length > 0) { nx /= length; ny /= length; nz /= length; }
//
//                    // Для второй стороны — инвертируем нормали
//                    if (flip) {
//                        nx = -nx;
//                        ny = -ny;
//                        nz = -nz;
//                    }
//
//                    // Порядок вершин для обеих сторон
//                    if (!flip) {
//                        // Наружная сторона
//                        consumer.addVertex(matrix, x * zr0 * radius, z0 * radius, y * zr0 * radius)
//                                .setColor(106, 37, 155, 180)
//                                .setUv(u, v)
//                                .setOverlay(OverlayTexture.NO_OVERLAY)
//                                .setLight(packedLight)
//                                .setNormal(nx, ny, nz);
//
//                        consumer.addVertex(matrix, x * zr1 * radius, z1 * radius, y * zr1 * radius)
//                                .setColor(106, 37, 155, 180)
//                                .setUv(u, v)
//                                .setOverlay(OverlayTexture.NO_OVERLAY)
//                                .setLight(packedLight)
//                                .setNormal(nx, ny, nz);
//                    } else {
//                        // Внутренняя сторона (перевёрнутый порядок)
//                        consumer.addVertex(matrix, x * zr1 * radius, z1 * radius, y * zr1 * radius)
//                                .setColor(106, 37, 155, 180)
//                                .setUv(u, v)
//                                .setOverlay(OverlayTexture.NO_OVERLAY)
//                                .setLight(packedLight)
//                                .setNormal(nx, ny, nz);
//
//                        consumer.addVertex(matrix, x * zr0 * radius, z0 * radius, y * zr0 * radius)
//                                .setColor(106, 37, 155, 180)
//                                .setUv(u, v)
//                                .setOverlay(OverlayTexture.NO_OVERLAY)
//                                .setLight(packedLight)
//                                .setNormal(nx, ny, nz);
//                    }
//                }
//            }
//        }
//
//        poseStack.popPose();
//        super.render(entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
//    }
//
//    @Override
//    public ResourceLocation getTextureLocation(ShadowDomainEntity entity) {
//        return TEXTURE;
//    }
//    @Override
//    public boolean shouldRender(ShadowDomainEntity entity, Frustum frustum, double x, double y, double z) {
//        return true;
//    }
//
//    //todo расширение территории отложить. Проблема с созданием сферы. Нужен пример
//}