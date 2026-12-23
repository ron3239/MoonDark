package com.moonDark.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.block.TransmitterStructure;
import com.moonDark.client.domain.DomainWorldRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Призрак многоблочной постройки в мире — Алтаря Передатчика и Врат Склада: включается кнопкой в их окне. Недостающие блоки —
 * полупрозрачными (до следующей недостроенной ступени), чужие блоки на месте схемы — красной рамкой,
 * готовые — ничем. Гаснет сам, когда постройка собрана или игрок ушёл дальше 48 блоков.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class TransmitterGhost {

    private TransmitterGhost() {
    }

    @Nullable
    private static BlockPos core;

    public static boolean shownFor(BlockPos pos) {
        return pos.equals(core);
    }

    public static void toggle(BlockPos pos) {
        core = pos.equals(core) ? null : pos.immutable();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (core == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.blockPosition().distSqr(core) > 48 * 48
                || !(mc.level.getBlockEntity(core) instanceof com.moonDark.domain.DomainTransfer.FeeAccount)) {
            core = null;
            return;
        }
        List<TransmitterStructure.Check> checks;
        int tier, last;
        if (mc.level.getBlockEntity(core) instanceof com.moonDark.block.StorageGateBlockEntity gate) {
            checks = com.moonDark.block.StorageGateStructure.check(mc.level, core, gate.facing());
            tier = checks.stream().allMatch(c -> c.state() == TransmitterStructure.State.OK) ? 2 : 1;
            last = 2;
        } else {
            checks = TransmitterStructure.check(mc.level, core);
            tier = TransmitterStructure.tier(mc.level, core);
            last = 3;
        }
        if (tier >= last) {
            core = null;
            return;
        }
        int next = tier + 1;
        Map<BlockPos, BlockState> missing = new LinkedHashMap<>();
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        for (TransmitterStructure.Check c : checks) {
            if (c.part().tier() != next || c.state() != TransmitterStructure.State.MISSING) continue;
            BlockState state = Block.updateFromNeighbourShapes(c.part().block().defaultBlockState(), mc.level, c.pos());
            if (c.part().block() instanceof com.moonDark.block.PylonBlock) state = pylonPart(c, checks);
            missing.put(c.pos().subtract(core), state);
        }
        // Пульс прозрачности — призрак видно и на тёмном полу
        float a = 0.35F + 0.15F * (float) Math.sin(mc.level.getGameTime() * 0.15);
        DomainWorldRender.drawBlocks(pose, buffers, mc, core, missing, 0.75F, 0.5F, 1F, a, false);
        buffers.endBatch();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (TransmitterStructure.Check c : checks) {
            if (c.part().tier() != next) continue;
            if (c.state() == TransmitterStructure.State.WRONG) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(c.pos()).inflate(0.01), 1F, 0.25F, 0.25F, 1F);
            } else if (c.state() == TransmitterStructure.State.MISSING) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(c.pos()).deflate(0.02), 0.75F, 0.5F, 1F, 0.6F);
            }
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    /** Облик части пилона в призраке: нижний — с основанием, верхний — с кристаллом. */
    private static BlockState pylonPart(TransmitterStructure.Check c, List<TransmitterStructure.Check> checks) {
        BlockState s = c.part().block().defaultBlockState();
        boolean lower = c.part().offset().getY() == 0;
        return s.setValue(com.moonDark.block.PylonBlock.PART, lower ? com.moonDark.block.PylonBlock.Part.BOTTOM : com.moonDark.block.PylonBlock.Part.TOP);
    }
}
