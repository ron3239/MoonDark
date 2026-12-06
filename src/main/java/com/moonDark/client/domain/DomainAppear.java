package com.moonDark.client.domain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.moonDark.MoonDark;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * Появление владений (правки 7: «входя в измерение, все блоки летят снизу вверх»). Только на клиенте:
 * когда чанки острова пришли, плиты пола и блоки зданий на миг убираются из клиентского мира и
 * вылетают снизу на свои места волной от Замка к краю; долетевший блок возвращается в мир. Сервер
 * и сохранения не затрагиваются; если сервер за это время сменил блок, остаётся серверный.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class DomainAppear {

    /** Время полёта одного блока, с. */
    private static final float FLIGHT = 0.9F;
    /** За сколько волна доходит от центра до края, с. */
    private static final float WAVE = 1.8F;
    private static final float DROP = 14F;
    private static final int HIDE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private record Piece(BlockPos pos, BlockState state, float delay) {
    }

    private static boolean pending, running;
    private static int waited;
    private static long startNanos;
    private static List<Piece> pieces = new ArrayList<>();
    private static int next;

    private DomainAppear() {
    }

    static void start(Minecraft mc) {
        pending = true;
        running = false;
        waited = 0;
        pieces = new ArrayList<>();
    }

    static void stop(Minecraft mc) {
        if (running && mc.level != null) restoreAll(mc.level);
        pending = false;
        running = false;
        pieces = new ArrayList<>();
    }

    /** Затемнение поверх экрана: пока ждём чанки — полное, в начале полёта — гаснет. */
    public static float blackout() {
        if (pending) return 1F;
        if (!running) return 0F;
        float t = (System.nanoTime() - startNanos) / 1.0E9F;
        return Math.max(0, 1 - t / 0.5F);
    }

    public static boolean running() {
        return pending || running;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            pending = running = false;
            return;
        }
        if (pending) {
            waited++;
            DomainManager.Plot plot = DomainClientState.plot();
            if (plot != null && (chunksReady(mc.level, plot) || waited > 100)) begin(mc.level, plot);
            return;
        }
        if (!running) return;
        float t = (System.nanoTime() - startNanos) / 1.0E9F;
        // Долетевшие — обратно в мир (по порядку задержки)
        while (next < pieces.size() && pieces.get(next).delay() + FLIGHT <= t) {
            Piece p = pieces.get(next++);
            if (mc.level.getBlockState(p.pos()).isAir()) mc.level.setBlock(p.pos(), p.state(), HIDE_FLAGS);
        }
        if (next >= pieces.size()) {
            running = false;
            pieces = new ArrayList<>();
        }
    }

    private static boolean chunksReady(ClientLevel level, DomainManager.Plot plot) {
        BlockPos c = DomainClientState.center();
        int r = plot.radius(true);
        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++)
            for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) {
                // ClientLevel.hasChunk всегда true — спрашивать кэш чанков: null, пока чанк не пришёл
                if (level.getChunkSource().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) return false;
            }
        return true;
    }

    private static void begin(ClientLevel level, DomainManager.Plot plot) {
        pending = false;
        BlockPos c = DomainClientState.center();
        int r = plot.radius(true) + 1;
        List<Piece> list = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > r + 0.5) continue;
                for (int dy = -1; dy <= 45; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState state = level.getBlockState(m);
                    if (state.isAir() || state.is(Blocks.BARRIER)) continue;
                    // Волна от центра; по высоте — снизу вверх; небольшой разброс, чтобы не шло «стеной»
                    int hash = (dx * 73856093) ^ (dz * 19349663) ^ (dy * 83492791);
                    float jitter = ((hash >>> 8) & 255) / 255F * 0.25F;
                    float delay = (float) (dist / r) * WAVE + (dy + 1) * 0.035F + jitter;
                    list.add(new Piece(m.immutable(), state, delay));
                }
            }
        }
        list.sort((a, b) -> Float.compare(a.delay(), b.delay()));
        MoonDark.LOGGER.debug("Владения: появление {} блоков (центр {}, радиус {}, ждали {} тактов, мир {})",
                list.size(), c.toShortString(), r, waited, level.dimension().location());
        for (Piece p : list) level.setBlock(p.pos(), Blocks.AIR.defaultBlockState(), HIDE_FLAGS);
        pieces = list;
        next = 0;
        running = !list.isEmpty();
        startNanos = System.nanoTime();
    }

    private static void restoreAll(ClientLevel level) {
        for (int i = next; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            if (level.getBlockState(p.pos()).isAir()) level.setBlock(p.pos(), p.state(), HIDE_FLAGS);
        }
        next = pieces.size();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (!running || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = (System.nanoTime() - startNanos) / 1.0E9F;
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var dispatcher = mc.getBlockRenderer();
        for (int i = next; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            float local = t - p.delay();
            if (local < 0) break; // дальше только позже стартующие
            if (local >= FLIGHT) continue;
            if (p.state().getRenderShape() != RenderShape.MODEL) continue;
            float k = local / FLIGHT;
            float ease = 1 - (1 - k) * (1 - k) * (1 - k);
            float rise = -(1 - ease) * DROP;
            pose.pushPose();
            pose.translate(p.pos().getX() - cam.x, p.pos().getY() + rise - cam.y, p.pos().getZ() - cam.z);
            // Лёгкое вращение в полёте — блоки «встают» на место
            float spin = (1 - ease) * 25F;
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(spin));
            pose.translate(-0.5, -0.5, -0.5);
            int light = LevelRenderer.getLightColor(mc.level, p.pos().above());
            dispatcher.renderSingleBlock(p.state(), pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
