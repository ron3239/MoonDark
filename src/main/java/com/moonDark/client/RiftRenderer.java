package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.rift.RiftEntity;
import com.moonDark.rift.RiftStage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Трещина разлома (геймкарта, «Сущность разлома»): вертикальный разрыв, всегда повёрнутый к камере
 * вокруг вертикальной оси. Тёмный провал и светящийся край цвета темы; размер по стадии.
 * Над трещиной — подпись: тема, стадия, глубина; во время отсчёта — таймер и группа; «Занят».
 */
public class RiftRenderer extends EntityRenderer<RiftEntity> {

    private static final ResourceLocation CORE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/rift/core.png");
    private static final ResourceLocation EDGE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/rift/edge.png");
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    public RiftRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public void render(RiftEntity rift, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        RiftStage stage = rift.stage();
        boolean exit = rift.isExit();
        float time = rift.tickCount + partialTick;
        float height = RiftEntity.crackHeight(stage, exit);
        // Пропасть и Бездна «дышат»: искажение краёв
        float breathe = 1 + (stage.ordinal() >= 3 ? 0.04F * Mth.sin(time * 0.15F) : 0.015F * Mth.sin(time * 0.1F));
        float width = RiftEntity.crackWidth(stage, exit) * breathe;
        // Занятая трещина схлопнута до тонкой линии
        if (rift.state() == RiftEntity.State.BUSY) width *= 0.25F;

        pose.pushPose();
        pose.translate(0, 0.05, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 - entityRenderDispatcher.camera.getYRot()));
        int color = rift.theme().edgeColor();
        float flicker = 0.85F + 0.15F * Mth.sin(time * 0.33F) * Mth.sin(time * 0.071F);
        quad(pose, buffers.getBuffer(RenderType.entityTranslucent(CORE)), width, height, 0xFFFFFF, 1F, 0.0F);
        quad(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(EDGE)), width * 1.06F, height * 1.02F, color, flicker, 0.01F);
        if (rift.state() == RiftEntity.State.COUNTDOWN) {
            // Отсчёт: край пульсирует цветом второго тона темы
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.5F);
            quad(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(EDGE)), width * 1.2F, height * 1.06F,
                    rift.theme().accentColor(), pulse * 0.8F, 0.02F);
        }
        pose.popPose();

        if (entityRenderDispatcher.distanceToSqr(rift) < 20 * 20) label(rift, pose, buffers, height);
        super.render(rift, yaw, partialTick, pose, buffers, light);
    }

    private static void quad(PoseStack pose, VertexConsumer consumer, float width, float height, int rgb, float alpha, float z) {
        PoseStack.Pose last = pose.last();
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF, a = (int) (Mth.clamp(alpha, 0, 1) * 255);
        float w = width / 2;
        // Обе стороны: камера всегда спереди, но при резком повороте не мелькает пустота
        vertex(consumer, last, -w, 0, z, 0, 1, r, g, b, a);
        vertex(consumer, last, w, 0, z, 1, 1, r, g, b, a);
        vertex(consumer, last, w, height, z, 1, 0, r, g, b, a);
        vertex(consumer, last, -w, height, z, 0, 0, r, g, b, a);
        vertex(consumer, last, -w, height, z, 0, 0, r, g, b, a);
        vertex(consumer, last, w, height, z, 1, 0, r, g, b, a);
        vertex(consumer, last, w, 0, z, 1, 1, r, g, b, a);
        vertex(consumer, last, -w, 0, z, 0, 1, r, g, b, a);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int r, int g, int b, int a) {
        consumer.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private void label(RiftEntity rift, PoseStack pose, MultiBufferSource buffers, float height) {
        Component top;
        Component bottom = null;
        if (rift.isExit()) {
            top = Component.translatable("rift.moon_dark.label.exit");
        } else {
            top = Component.translatable("rift.moon_dark.label",
                    Component.translatable("rift.moon_dark.theme." + rift.theme().id()),
                    Component.translatable("rift.moon_dark.stage." + rift.stage().id()),
                    ROMAN[Mth.clamp(rift.depth(), 1, 5) - 1]);
            switch (rift.state()) {
                case COUNTDOWN -> bottom = Component.translatable("rift.moon_dark.label.countdown",
                        (rift.countdownTicks() + 19) / 20, rift.partySize(), rift.partyMax());
                case BUSY -> bottom = Component.translatable("rift.moon_dark.label.busy");
                default -> {
                }
            }
        }
        pose.pushPose();
        pose.translate(0, height + 0.9 + (rift.isExit() ? 0 : 0.5), 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(0.025F, -0.025F, 0.025F);
        Matrix4f matrix = pose.last().pose();
        Font font = getFont();
        int background = (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25F) * 255) << 24;
        text(font, top, matrix, buffers, 0, background);
        if (bottom != null) text(font, bottom, matrix, buffers, 10, background);
        pose.popPose();
    }

    private static void text(Font font, Component text, Matrix4f matrix, MultiBufferSource buffers, int y, int background) {
        float x = -font.width(text) / 2F;
        font.drawInBatch(text, x, y, 0x20FFFFFF, false, matrix, buffers, Font.DisplayMode.SEE_THROUGH, background, LightTexture.FULL_BRIGHT);
        font.drawInBatch(text, x, y, 0xFFFFFFFF, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    @Override
    public ResourceLocation getTextureLocation(RiftEntity entity) {
        return CORE;
    }
}
