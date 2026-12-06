package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.rift.RiftEntity;
import com.moonDark.rift.RiftStage;
import com.moonDark.rift.RiftTheme;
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
 * вокруг вертикальной оси. У каждой темы своя форма и заливка (Кастелан — угловатый с сеткой чертежа,
 * Аскадар — золотой со звёздами, Малхор — рваный чёрно-фиолетовый); размер и эффекты — по стадии.
 * Над трещиной — подпись: тема, стадия, глубина; во время отсчёта — таймер и группа; «Занят».
 */
public class RiftRenderer extends EntityRenderer<RiftEntity> {

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};
    /** Полос по высоте: из них складывается «колышущаяся» трещина. */
    private static final int STRIPS = 12;

    public RiftRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    private static ResourceLocation texture(String kind, RiftTheme theme) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/rift/" + kind + "_" + theme.id() + ".png");
    }

    /**
     * Облик по теме (своя форма и заливка текстур) и по стадии (размер, колыхание краёв,
     * осколки вокруг с «Расселины», столб света у «Бездны»).
     */
    @Override
    public void render(RiftEntity rift, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        RiftStage stage = rift.stage();
        RiftTheme theme = rift.theme();
        boolean exit = rift.isExit();
        int tier = exit ? 0 : stage.ordinal();
        float time = rift.tickCount + partialTick;
        float height = RiftEntity.crackHeight(stage, exit);
        float breathe = 1 + (tier >= 3 ? 0.05F * Mth.sin(time * 0.15F) : 0.02F * Mth.sin(time * 0.1F));
        float width = RiftEntity.crackWidth(stage, exit) * breathe;
        // Занятая трещина схлопнута до тонкой линии
        if (rift.state() == RiftEntity.State.BUSY) width *= 0.25F;
        // Колыхание: Кастелан почти не дрожит (геометрия), Малхор чуть живее остальных.
        // Ширина уже растёт со стадией, поэтому стадия добавляет немного (было ×(1 + стадия) —
        // у Бездны Малхора края гуляли на полтора блока, правки 7)
        float wobble = switch (theme) {
            case CASTELLAN -> 0.004F;
            case ASKADAR -> 0.02F;
            case MALKHOR -> 0.03F;
        } * (1 + 0.25F * tier) * width;

        pose.pushPose();
        pose.translate(0, 0.05, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 - entityRenderDispatcher.camera.getYRot()));
        int color = theme.edgeColor();
        float flicker = 0.85F + 0.15F * Mth.sin(time * 0.33F) * Mth.sin(time * 0.071F);
        ResourceLocation edge = texture("edge", theme);
        strips(pose, buffers.getBuffer(RenderType.entityTranslucent(texture("core", theme))), width, height, 0xFFFFFF, 1F, 0.0F, wobble, time);
        strips(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(edge)), width * 1.06F, height * 1.02F, color, flicker, 0.01F, wobble, time);
        if (rift.state() == RiftEntity.State.COUNTDOWN) {
            // Отсчёт: край пульсирует вторым цветом темы
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.5F);
            strips(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(edge)), width * 1.2F, height * 1.06F,
                    theme.accentColor(), pulse * 0.8F, 0.02F, wobble, time);
        }
        // Бездна: столб света над разрывом, виден издалека
        if (stage == RiftStage.ABYSS && !exit) {
            float beamAlpha = 0.35F + 0.1F * Mth.sin(time * 0.2F);
            pose.pushPose();
            pose.translate(0, height * 0.8F, 0);
            strips(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(edge)), 0.6F, 64F, color, beamAlpha, -0.01F, 0, time);
            pose.popPose();
        }
        pose.popPose();

        // Осколки вокруг трещины: с «Расселины», больше с каждой стадией
        if (!exit && tier >= 2 && rift.state() != RiftEntity.State.BUSY) {
            VertexConsumer shard = buffers.getBuffer(RenderType.entityTranslucentEmissive(texture("shard", theme)));
            int count = (tier - 1) * 4;
            float radius = width * 0.6F + 0.8F;
            for (int i = 0; i < count; i++) {
                float phase = i * 2.3999F; // золотой угол: равномерно без повторов
                float angle = phase + time * (theme == RiftTheme.MALKHOR ? -0.02F : 0.015F);
                float y = height * (0.15F + 0.7F * ((i * 0.618F) % 1F)) + 0.25F * Mth.sin(time * 0.07F + phase);
                float size = 0.22F + 0.1F * ((i * 0.37F) % 1F);
                pose.pushPose();
                pose.translate(Mth.cos(angle) * radius, y, Mth.sin(angle) * radius);
                pose.mulPose(entityRenderDispatcher.cameraOrientation());
                pose.mulPose(Axis.ZP.rotationDegrees(theme == RiftTheme.CASTELLAN ? 45 * (i % 2) : time * (i % 2 == 0 ? 2 : -3)));
                pose.translate(0, -size / 2, 0);
                quad(pose, shard, size, size, i % 3 == 0 ? theme.accentColor() : color, 0.9F, 0);
                pose.popPose();
            }
        }

        if (entityRenderDispatcher.distanceToSqr(rift) < 24 * 24) label(rift, pose, buffers, height);
        super.render(rift, yaw, partialTick, pose, buffers, light);
    }

    /** Трещина полосами: каждая сдвинута вбок по синусу — края «текут»; концы неподвижны. */
    private static void strips(PoseStack pose, VertexConsumer consumer, float width, float height, int rgb, float alpha, float z,
                               float wobble, float time) {
        PoseStack.Pose last = pose.last();
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF, a = (int) (Mth.clamp(alpha, 0, 1) * 255);
        float w = width / 2;
        for (int i = 0; i < STRIPS; i++) {
            float t0 = (float) i / STRIPS, t1 = (float) (i + 1) / STRIPS;
            float y0 = height * t0, y1 = height * t1;
            float d0 = shift(wobble, time, i, t0), d1 = shift(wobble, time, i + 1, t1);
            // Обе стороны: при резком повороте камеры не мелькает пустота
            vertex(consumer, last, -w + d0, y0, z, 0, 1 - t0, r, g, b, a);
            vertex(consumer, last, w + d0, y0, z, 1, 1 - t0, r, g, b, a);
            vertex(consumer, last, w + d1, y1, z, 1, 1 - t1, r, g, b, a);
            vertex(consumer, last, -w + d1, y1, z, 0, 1 - t1, r, g, b, a);
            vertex(consumer, last, -w + d1, y1, z, 0, 1 - t1, r, g, b, a);
            vertex(consumer, last, w + d1, y1, z, 1, 1 - t1, r, g, b, a);
            vertex(consumer, last, w + d0, y0, z, 1, 1 - t0, r, g, b, a);
            vertex(consumer, last, -w + d0, y0, z, 0, 1 - t0, r, g, b, a);
        }
    }

    private static float shift(float wobble, float time, int row, float t) {
        return wobble == 0 ? 0 : wobble * Mth.sin(time * 0.12F + row * 0.9F) * Mth.sin((float) Math.PI * t);
    }

    private static void quad(PoseStack pose, VertexConsumer consumer, float width, float height, int rgb, float alpha, float z) {
        strips(pose, consumer, width, height, rgb, alpha, z, 0, 0);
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
        return texture("core", entity.theme());
    }
}
