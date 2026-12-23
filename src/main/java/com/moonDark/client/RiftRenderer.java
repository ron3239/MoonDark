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

    /**
     * Табличка разлома (правки 8): тёмная панель с полосой цвета опасности (зелёный, жёлтый, красный). Сверху — тема, ниже — стадия
     * и глубина значками, рекомендуемый уровень (красным, если стадия не по силам) и состояние входа.
     * Издалека (дальше 14 блоков) — только название, чтобы не загромождать вид.
     */
    private void label(RiftEntity rift, PoseStack pose, MultiBufferSource buffers, float height) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        int accent = 0xFF000000 | rift.theme().edgeColor();
        Minecraft mc = Minecraft.getInstance();
        double distance = Math.sqrt(entityRenderDispatcher.distanceToSqr(rift));
        RiftStage mine = mc.player == null ? rift.stage() : RiftStage.forLevel(RiftEntity.playerLevel(mc.player));
        int above = rift.stage().ordinal() - mine.ordinal();
        // Полоса — опасность для этого игрока: видна и с расстояния, где остальных строк ещё нет
        int danger = rift.isExit() ? accent : above <= 0 ? 0xFF60D080 : above == 1 ? 0xFFFFC040 : 0xFFFF4858;
        boolean near = mc.player != null && mc.player.distanceToSqr(rift) < 14 * 14;
        if (rift.isExit()) {
            lines.add(Component.translatable("rift.moon_dark.label.exit").withStyle(s -> s.withColor(accent & 0xFFFFFF).withBold(true)));
        } else {
            lines.add(Component.translatable("rift.moon_dark.label.title", Component.translatable("rift.moon_dark.theme." + rift.theme().id()))
                    .withStyle(s -> s.withColor(accent & 0xFFFFFF).withBold(true)));
            if (near) {
                int depth = Mth.clamp(rift.depth(), 1, 5);
                String pips = "◆".repeat(depth) + "◇".repeat(5 - depth);
                lines.add(Component.translatable("rift.moon_dark.stage." + rift.stage().id()).withStyle(s -> s.withColor(STAGE_COLORS[rift.stage().ordinal()]))
                        .append(Component.literal("  " + pips).withStyle(s -> s.withColor(0xC9A6FF))));
                boolean fits = Math.abs(above) <= 1;
                lines.add(Component.translatable("rift.moon_dark.label.level", rift.stage().minLevel())
                        .withStyle(s -> s.withColor(fits ? 0x9A90AA : 0xFF7070)));
            }
            switch (rift.state()) {
                case COUNTDOWN -> lines.add(Component.translatable("rift.moon_dark.label.countdown",
                        (rift.countdownTicks() + 19) / 20, rift.partySize(), rift.partyMax()).withStyle(s -> s.withColor(0xFFE070)));
                case BUSY -> lines.add(Component.translatable("rift.moon_dark.label.busy").withStyle(s -> s.withColor(0xFF7070)));
                default -> {
                }
            }
        }
        pose.pushPose();
        pose.translate(0, height + 0.9 + (rift.isExit() ? 0 : 0.5) + lines.size() * 0.25, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        // Ближе 6 блоков табличка уменьшается вместе с расстоянием: на экране она не растёт
        float size = 0.025F * (float) Mth.clamp(distance / 6, 0.35, 1);
        pose.scale(size, -size, size);
        Matrix4f matrix = pose.last().pose();
        Font font = getFont();
        int w = 0;
        for (Component c : lines) w = Math.max(w, font.width(c));
        int h = lines.size() * 10 + 3;
        float x0 = -w / 2F - 5, x1 = w / 2F + 5;
        VertexConsumer bg = buffers.getBuffer(RenderType.textBackgroundSeeThrough());
        rect(bg, matrix, x0, -4, x1, h, 0xB0100818);
        rect(bg, matrix, x0, near ? -5 : -8, x1, -2, danger); // издалека полоса толще: цвет должен читаться
        rect(bg, matrix, x0, h - 1, x1, h, (danger & 0xFFFFFF) | 0x80000000);
        for (int i = 0; i < lines.size(); i++) text(font, lines.get(i), matrix, buffers, i * 10);
        pose.popPose();
    }

    private static final int[] STAGE_COLORS = {0xB8B0C8, 0x9AD0FF, 0x80E0A0, 0xFFB050, 0xFF5070};

    private static void rect(VertexConsumer c, Matrix4f m, float x0, float y0, float x1, float y1, int argb) {
        c.addVertex(m, x0, y0, 0.01F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        c.addVertex(m, x0, y1, 0.01F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        c.addVertex(m, x1, y1, 0.01F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        c.addVertex(m, x1, y0, 0.01F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void text(Font font, Component text, Matrix4f matrix, MultiBufferSource buffers, int y) {
        float x = -font.width(text) / 2F;
        font.drawInBatch(text, x, y, 0x40FFFFFF, false, matrix, buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(text, x, y, 0xFFFFFFFF, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    @Override
    public ResourceLocation getTextureLocation(RiftEntity entity) {
        return texture("core", entity.theme());
    }
}
