package com.moonDark.client.slash;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.ability.slash.SlashEntity;
import com.moonDark.ability.slash.Slashes;
import com.moonDark.network.ServerboundSwingPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTreeNode;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

/**
 * Разрез: чёрная щель-линза, по кромке — сиреневый накал, уходящий в фиолетовое свечение, на концах и
 * пересечениях — короткие вспышки. Прочерчивается за полтора тика, затем истончается. Рисуется
 * геометрией без текстур: кромка остаётся резкой на любом расстоянии.
 */
public class SlashRenderer extends EntityRenderer<SlashEntity> {

    /** Черта разреза в плоскости перед игроком: вправо и вверх, доли размаха; {@code delay} — тики до начала. */
    private record Stroke(float x0, float y0, float x1, float y1, float bend, float width, float delay) {
    }

    private static Stroke[] strokes(SlashEntity.Variant variant) {
        return switch (variant) {
            case HORIZONTAL -> new Stroke[]{new Stroke(-1.05F, 0.06F, 1.05F, -0.04F, 0.14F, 0.085F, 0)};
            case CROSS -> new Stroke[]{new Stroke(-0.8F, 0.72F, 0.8F, -0.72F, 0.05F, 0.07F, 0),
                    new Stroke(0.8F, 0.72F, -0.8F, -0.72F, -0.05F, 0.07F, 0.7F)};
            case DIAGONAL -> new Stroke[]{new Stroke(-0.92F, 0.74F, 0.92F, -0.74F, 0.12F, 0.09F, 0)};
            // Расщелина: пространство лопается сверху вниз, от трещины отходят осколки
            case CLEFT -> new Stroke[]{new Stroke(0.03F, 1.0F, -0.03F, -0.95F, 0.03F, 0.105F, 0),
                    new Stroke(0.03F, 0.42F, 0.46F, 0.72F, 0.02F, 0.035F, 0.6F), new Stroke(-0.02F, 0.08F, -0.52F, 0.3F, -0.02F, 0.04F, 0.8F),
                    new Stroke(0.0F, -0.3F, 0.4F, -0.58F, 0.03F, 0.035F, 1.0F)};
            // Когти: три параллельных рваных следа
            case CLAWS -> new Stroke[]{new Stroke(0.28F, 0.88F, -0.82F, -0.3F, -0.1F, 0.055F, 0),
                    new Stroke(0.62F, 0.66F, -0.52F, -0.62F, -0.1F, 0.07F, 0.35F), new Stroke(0.88F, 0.34F, -0.16F, -0.86F, -0.1F, 0.055F, 0.7F)};
        };
    }

    private static final int SEGMENTS = 18;
    /** Половина размаха в блоках: в начале пути и в конце. */
    private static final float SIZE_NEAR = 0.85F, SIZE_FAR = 1.3F;

    public SlashRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SlashEntity slash, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = slash.tickCount + partialTick;
        Vec3 f = slash.forward();
        double yawRad = Math.toRadians(slash.getYRot());
        Vec3 r = new Vec3(-Math.cos(yawRad), 0, -Math.sin(yawRad));
        Vec3 u = r.cross(f);
        float travel = slash.travel(age);
        float progress = Mth.clamp((travel - 0.7F) / 1.3F, 0, 1);
        float size = Mth.lerp(progress, SIZE_NEAR, SIZE_FAR);
        // Затухание: щель схлопывается в нить
        float fade = age < 3 ? 1 : Mth.clamp(1 - (age - 3) / (SlashEntity.LIFE - 3F), 0, 1);
        fade *= fade;
        if (fade <= 0.001F) return;
        Frame frame = new Frame(pose.last(), r, u, f, travel, size);
        int seed = slash.getId();
        for (Stroke s : strokes(slash.variant())) {
            float drawn = Mth.clamp((age - s.delay + 0.5F) / 1.5F, 0, 1);
            if (drawn > 0) stroke(frame, buffers, s, 1 - (1 - drawn) * (1 - drawn), fade, seed);
        }
        super.render(slash, yaw, partialTick, pose, buffers, light);
    }

    /** Плоскость разреза: точка (x вправо, y вверх, z вперёд от плоскости) → мир относительно сущности. */
    private record Frame(PoseStack.Pose pose, Vec3 r, Vec3 u, Vec3 f, float travel, float size) {

        void vertex(VertexConsumer out, float x, float y, float z, int rgb, float alpha) {
            // Края плоскости чуть ближе к игроку: разрез огибает его дугой
            double d = travel + z - 0.16 * (x * x + y * y);
            double px = x * size, py = y * size;
            out.addVertex(pose, (float) (r.x * px + u.x * py + f.x * d), (float) (u.y * py + f.y * d), (float) (r.z * px + u.z * py + f.z * d))
                    .setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, (int) (Mth.clamp(alpha, 0, 1) * 255));
        }
    }

    private static final int BLACK = 0x050008, HOT = 0xE9CCFF, VIOLET = 0x7A1EFF, DEEP = 0x4A08C8;

    private static void stroke(Frame frame, MultiBufferSource buffers, Stroke s, float head, float fade, int seed) {
        float dx = s.x1 - s.x0, dy = s.y1 - s.y0;
        float len = Mth.sqrt(dx * dx + dy * dy);
        float nx = -dy / len, ny = dx / len;
        float[] cx = new float[SEGMENTS + 1], cy = new float[SEGMENTS + 1], w = new float[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            float t = head * i / SEGMENTS;
            float bend = s.bend * 4 * t * (1 - t);
            cx[i] = s.x0 + dx * t + nx * bend;
            cy[i] = s.y0 + dy * t + ny * bend;
            // Линза: широкая посередине, игольчатые концы; кромка слегка рваная
            float lens = (float) Math.pow(Math.max(0, Mth.sin(Mth.PI * Math.min(1, t / Math.max(head, 0.001F)))), 0.7);
            float jag = 0.86F + 0.14F * Mth.sin(t * 41 + seed * 1.7F) * Mth.sin(t * 17 + seed);
            w[i] = s.width * lens * jag * fade;
        }
        VertexConsumer solid = buffers.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < SEGMENTS; i++) {
            // Чёрная щель
            band(frame, solid, cx, cy, w, w, i, nx, ny, -1, 1, 0, BLACK, 1, BLACK, 1);
            // Накал по кромке и фиолетовый край
            for (int side = -1; side <= 1; side += 2) {
                band(frame, solid, cx, cy, w, w, i, nx, ny, side, side * 1.45F, 0, HOT, 0.95F, VIOLET, 0.85F);
                band(frame, solid, cx, cy, w, w, i, nx, ny, side * 1.45F, side * 2.0F, 0, VIOLET, 0.85F, DEEP, 0);
            }
        }
        // Свечение вокруг — складывается с фоном, поэтому рисуется отдельно и с обеих сторон
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < SEGMENTS; i++) {
            for (int side = -1; side <= 1; side += 2) {
                band(frame, glow, cx, cy, w, w, i, nx, ny, side * 1.5F, side * 5.5F, 0.02F, VIOLET, 0.5F * fade, DEEP, 0);
                band(frame, glow, cx, cy, w, w, i, nx, ny, side * 5.5F, side * 1.5F, 0.02F, DEEP, 0, VIOLET, 0.5F * fade);
            }
        }
        // Вспышка бежит на острие и гаснет вместе с разрезом
        float flash = head < 1 ? 1 : fade * fade;
        star(frame, glow, cx[SEGMENTS], cy[SEGMENTS], (head < 1 ? 0.3F : 0.16F) * flash, flash);
        if (head >= 1) star(frame, glow, cx[SEGMENTS / 2], cy[SEGMENTS / 2], 0.24F * flash, flash * 0.8F);
    }

    /** Полоса вдоль черты между отступами {@code a} и {@code b} (в ширинах линзы). */
    private static void band(Frame frame, VertexConsumer out, float[] cx, float[] cy, float[] wa, float[] wb, int i, float nx, float ny,
                             float a, float b, float z, int colorA, float alphaA, int colorB, float alphaB) {
        frame.vertex(out, cx[i] + nx * wa[i] * a, cy[i] + ny * wa[i] * a, z, colorA, alphaA);
        frame.vertex(out, cx[i] + nx * wb[i] * b, cy[i] + ny * wb[i] * b, z, colorB, alphaB);
        frame.vertex(out, cx[i + 1] + nx * wb[i + 1] * b, cy[i + 1] + ny * wb[i + 1] * b, z, colorB, alphaB);
        frame.vertex(out, cx[i + 1] + nx * wa[i + 1] * a, cy[i + 1] + ny * wa[i + 1] * a, z, colorA, alphaA);
    }

    /** Четырёхлучевая сиреневая вспышка. */
    private static void star(Frame frame, VertexConsumer out, float x, float y, float size, float alpha) {
        if (size <= 0.01F) return;
        float k = size * 0.14F;
        float z = -0.02F;
        for (int side = -1; side <= 1; side += 2) { // обе стороны: свечение отсекает задние грани
            quad(frame, out, x - size, y, x, y + k * side, x + size, y, x, y - k * side, z, alpha);
            quad(frame, out, x, y - size, x - k * side, y, x, y + size, x + k * side, y, z, alpha);
        }
    }

    private static void quad(Frame f, VertexConsumer out, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                             float z, float alpha) {
        f.vertex(out, ax, ay, z, HOT, alpha);
        f.vertex(out, bx, by, z, HOT, alpha);
        f.vertex(out, cx, cy, z, HOT, alpha);
        f.vertex(out, dx, dy, z, HOT, alpha);
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull SlashEntity slash) {
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    }

    /** Взмах мимо сервер не видит: сообщить о нём, если «Разрезы» изучены. */
    @EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
    public static final class Input {

        private Input() {
        }

        @SubscribeEvent
        public static void onSwing(PlayerInteractEvent.LeftClickEmpty event) {
            if (Slashes.isSword(event.getEntity().getMainHandItem())
                    && MonarchManager.getClientStats(event.getEntity()).hasNode(PlayerTreeNode.SLASHES)) {
                PacketDistributor.sendToServer(new ServerboundSwingPacket());
            }
        }
    }
}
