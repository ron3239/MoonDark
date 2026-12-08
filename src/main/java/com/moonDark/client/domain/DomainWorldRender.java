package com.moonDark.client.domain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.domain.Blueprint;
import com.moonDark.domain.Building;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Мир в режиме камеры: призрак здания у курсора (зелёный — можно, красный — нельзя), рамки зданий,
 * недостроенная часть выбранной стройки, граница острова при постановке.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class DomainWorldRender {

    /** Что рисовать: заполняет окно владений каждый кадр. */
    static final class Ghost {
        @Nullable
        Blueprint blueprint;
        BlockPos origin = BlockPos.ZERO;
        boolean valid;
        int halfW, halfD;
    }

    static final Ghost GHOST = new Ghost();
    @Nullable
    static Building hovered, selected;
    static boolean showBoundary;

    private DomainWorldRender() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (!DomainRts.active() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null || mc.level == null) return;
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BlockPos c = DomainClientState.center();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        // Недостроенное у выбранной стройки — бледным призраком
        if (selected != null && selected.constructing()) {
            drawBlocks(pose, buffers, mc, selected.origin(c), pendingGhost(mc, selected, c), 0.55F, 0.45F, 1F, 0.22F, false);
        }
        if (GHOST.blueprint != null) {
            float r = GHOST.valid ? 0.45F : 1F, g = GHOST.valid ? 1F : 0.35F, b = GHOST.valid ? 0.55F : 0.35F;
            drawBlocks(pose, buffers, mc, GHOST.origin, GHOST.blueprint.blocks(), r, g, b, 0.5F, false);
        }
        buffers.endBatch();

        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (GHOST.blueprint != null) {
            box(pose, lines, GHOST.origin, GHOST.halfW, GHOST.halfD, GHOST.valid ? 0xFF60FF80 : 0xFFFF5050);
        }
        if (hovered != null && hovered != selected) box(pose, lines, hovered.origin(c), hovered.halfWidth(), hovered.halfDepth(), 0xFFC9A6FF);
        if (selected != null) box(pose, lines, selected.origin(c), selected.halfWidth(), selected.halfDepth(), 0xFFFFE070);
        if (showBoundary) circle(pose, lines, c, plot.radius(true) - 1.5, 0xFF9A70D0);
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    /**
     * Призрак стройки: только ближайшие {@link #GHOST_LIMIT} недостроенных блоков по порядку стройки,
     * список пересчитывается раз в полсекунды (правки 8: призрак всего здания каждый кадр
     * — тысячи блоков — ронял FPS, пока выбрана стройка).
     */
    private static final int GHOST_LIMIT = 384;
    private static Map<BlockPos, BlockState> ghostPending = Map.of();
    private static String ghostKey = "";
    private static long ghostAt;

    private static Map<BlockPos, BlockState> pendingGhost(Minecraft mc, Building b, BlockPos center) {
        String key = b.id + ":" + b.targetLevel + ":" + b.rotation;
        long now = mc.level.getGameTime();
        if (key.equals(ghostKey) && now - ghostAt < 10 && now >= ghostAt) return ghostPending;
        ghostKey = key;
        ghostAt = now;
        Blueprint to = com.moonDark.domain.BuildingBlueprints.get(b.type, b.targetLevel, b.rotation);
        BlockPos origin = b.origin(center);
        Map<BlockPos, BlockState> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<BlockPos, BlockState> e : Blueprint.buildOrder(to.blocks())) {
            if (mc.level.getBlockState(origin.offset(e.getKey())).equals(e.getValue())) continue;
            out.put(e.getKey(), e.getValue());
            if (out.size() >= GHOST_LIMIT) break;
        }
        ghostPending = out;
        return out;
    }

    /** Блоки чертежа полупрозрачными с оттенком; {@code skipPlaced} — не рисовать уже стоящие. */
    public static void drawBlocks(PoseStack pose, MultiBufferSource.BufferSource buffers, Minecraft mc, BlockPos origin,
                                   Map<BlockPos, BlockState> blocks, float r, float g, float b, float a, boolean skipPlaced) {
        BlockRenderDispatcher dispatcher = mc.getBlockRenderer();
        VertexConsumer base = buffers.getBuffer(Sheets.translucentItemSheet());
        VertexConsumer tinted = new Tinted(base, r, g, b, a);
        MultiBufferSource source = type -> tinted;
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            BlockPos pos = origin.offset(e.getKey());
            BlockState state = e.getValue();
            if (skipPlaced && mc.level.getBlockState(pos).equals(state)) continue;
            if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) continue;
            pose.pushPose();
            pose.translate(pos.getX() + 0.002, pos.getY() + 0.002, pos.getZ() + 0.002);
            pose.scale(0.996F, 0.996F, 0.996F);
            dispatcher.renderSingleBlock(state, pose, source, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
    }

    private static void box(PoseStack pose, VertexConsumer lines, BlockPos origin, int halfW, int halfD, int color) {
        AABB aabb = new AABB(origin.getX() - halfW, origin.getY() + 0.02, origin.getZ() - halfD,
                origin.getX() + halfW + 1, origin.getY() + 0.06, origin.getZ() + halfD + 1);
        LevelRenderer.renderLineBox(pose, lines, aabb, ((color >> 16) & 255) / 255F, ((color >> 8) & 255) / 255F, (color & 255) / 255F, 1F);
    }

    private static void circle(PoseStack pose, VertexConsumer lines, BlockPos c, double radius, int color) {
        float r = ((color >> 16) & 255) / 255F, g = ((color >> 8) & 255) / 255F, b = (color & 255) / 255F;
        int n = 96;
        var last = pose.last();
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float x0 = (float) (c.getX() + 0.5 + Math.cos(a0) * radius), z0 = (float) (c.getZ() + 0.5 + Math.sin(a0) * radius);
            float x1 = (float) (c.getX() + 0.5 + Math.cos(a1) * radius), z1 = (float) (c.getZ() + 0.5 + Math.sin(a1) * radius);
            float y = c.getY() + 0.05F;
            float nx = x1 - x0, nz = z1 - z0;
            float len = (float) Math.sqrt(nx * nx + nz * nz);
            lines.addVertex(last, x0, y, z0).setColor(r, g, b, 1F).setNormal(last, nx / len, 0, nz / len);
            lines.addVertex(last, x1, y, z1).setColor(r, g, b, 1F).setNormal(last, nx / len, 0, nz / len);
        }
    }

    /** Оттенок и прозрачность поверх модели блока. */
    private record Tinted(VertexConsumer delegate, float r, float g, float b, float a) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor((int) (red * r), (int) (green * g), (int) (blue * b), (int) (alpha * a));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
