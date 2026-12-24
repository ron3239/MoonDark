package com.moonDark.client.tool;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.block.StorageGateBlockEntity;
import com.moonDark.structure.SpawnPointBlockEntity;
import com.moonDark.structure.StructureConstructorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.SpawnerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;

/** Отрисовка блоков-инструментов: рамка Конструктора, моб внутри точки, пелена Врат Склада. */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class ToolRenderers {

    private ToolRenderers() {
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.STRUCTURE_CONSTRUCTOR.get(), c -> new Frame());
        event.registerBlockEntityRenderer(ModBlockEntities.SPAWN_POINT.get(), Mob::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_GATE.get(), c -> new Veil());
    }

    /** Рамка области: сиреневая — сохранение, голубая — загрузка; начало области отмечено кубиком. */
    private static final class Frame implements BlockEntityRenderer<StructureConstructorBlockEntity> {

        @Override
        public void render(StructureConstructorBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            var player = Minecraft.getInstance().player;
            if (!be.showBox || player == null || !player.canUseGameMasterBlocks() && !player.isSpectator()) return;
            Vec3i s = be.boxSize();
            if (s.getX() < 1) return;
            BlockPos o = be.offset;
            float r = be.loadMode ? 0.4F : 0.8F, g = be.loadMode ? 0.85F : 0.5F, b = 1F;
            VertexConsumer lines = buffers.getBuffer(RenderType.lines());
            LevelRenderer.renderLineBox(pose, lines, o.getX() - 0.01, o.getY() - 0.01, o.getZ() - 0.01,
                    o.getX() + s.getX() + 0.01, o.getY() + s.getY() + 0.01, o.getZ() + s.getZ() + 0.01, r, g, b, 1F, r * 0.6F, g * 0.6F, b);
            LevelRenderer.renderLineBox(pose, lines, o.getX() + 0.3, o.getY() + 0.3, o.getZ() + 0.3, o.getX() + 0.7, o.getY() + 0.7, o.getZ() + 0.7, 1F, 0.9F, 0.4F, 1F);
        }

        @Override
        public boolean shouldRenderOffScreen(StructureConstructorBlockEntity be) {
            return true;
        }

        @Override
        public int getViewDistance() {
            return 512;
        }

        @Override
        public AABB getRenderBoundingBox(StructureConstructorBlockEntity be) {
            return AABB.INFINITE;
        }
    }

    private static final class Mob implements BlockEntityRenderer<SpawnPointBlockEntity> {

        private final BlockEntityRendererProvider.Context context;

        Mob(BlockEntityRendererProvider.Context context) {
            this.context = context;
        }

        @Override
        public void render(SpawnPointBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (be.getLevel() == null) return;
            if (!be.displayFor.equals(be.mob)) {
                be.displayFor = be.mob;
                EntityType<?> type = SpawnPointBlockEntity.type(be.mob);
                try {
                    be.display = type == null || type == EntityType.PLAYER ? null : type.create(be.getLevel());
                } catch (Exception e) {
                    be.display = null; // чужой моб не умеет создаваться на клиенте — блок останется пустым
                }
            }
            if (be.display == null) return;
            double spin = (be.getLevel().getGameTime() % 3600 + pt) * 0.2;
            SpawnerRenderer.renderEntityInSpawner(pt, pose, buffers, 0xF000F0, be.display, context.getEntityRenderer(), spin, spin);
        }
    }

    /**
     * Портал в проёме Врат: из ядра вверх пробегает светящаяся трещина и рваными краями расходится до столбов,
     * при разборке так же стягивается обратно. Рисуется пиксельными клетками своей анимированной текстуры
     * (tools/storage_gate/gen.py); раскрытый целиком — одним прямоугольником.
     */
    private static final class Veil implements BlockEntityRenderer<StorageGateBlockEntity> {

        private static final net.minecraft.resources.ResourceLocation TEXTURE =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "block/storage_gate_veil");
        /** Клеток по стороне проёма 3 × 3 блока: клетка — два пикселя текстуры. */
        private static final int N = 24;
        private static final float CELL = 3F / N;
        /** Когда открывается каждая клетка, 0…1. */
        private static final float[] OPENS = new float[N * N];

        static {
            java.util.Random random = new java.util.Random(20);
            float[] jag = new float[N];
            float walk = 0;
            for (int row = 0; row < N; row++) {
                walk = Mth.clamp(walk + (random.nextFloat() - 0.5F) * 2.6F, -2.5F, 2.5F);
                jag[row] = walk;
            }
            for (int row = 0; row < N; row++) {
                for (int col = 0; col < N; col++) {
                    float side = Math.abs(col - (N - 1) / 2F - jag[row]) / (N / 2F + 2.5F), up = row / (float) (N - 1);
                    float rag = (float) (Math.sin(row * 1.1 + (col < N / 2 ? 0 : 2)) * 0.05 + (random.nextFloat() - 0.5) * 0.1);
                    OPENS[row * N + col] = Mth.clamp(0.3F * up + 0.62F * (float) Math.pow(side, 0.75) + rag, 0.01F, 0.92F);
                }
            }
        }

        @Override
        public void render(StorageGateBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            float k = Mth.lerp(pt, be.veilOld, be.veil);
            if (k <= 0.01F) return;
            Direction right = be.facing().getClockWise(), front = be.facing();
            var atlas = net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
            var sprite = Minecraft.getInstance().getTextureAtlas(atlas).apply(TEXTURE);
            VertexConsumer out = buffers.getBuffer(RenderType.beaconBeam(atlas, false));
            Matrix4f m = pose.last().pose();
            if (k >= 0.999F) {
                for (int side = -1; side <= 1; side += 2) quad(out, m, right, front, side, 0.06F, -1.5F, -1.5F, 1.5F, 1.5F, sprite, 0xFFFFFFFF);
                return;
            }
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < N * N; i++) {
                    if (OPENS[i] > k) continue;
                    float u = i % N * CELL - 1.5F, v = i / N * CELL - 1.5F;
                    quad(out, m, right, front, side, 0.06F, u, v, u + CELL, v + CELL, sprite, 0xFFFFFFFF);
                }
            }
            // Светящаяся кромка: клетки, открывшиеся только что
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < N * N; i++) {
                    float age = (k - OPENS[i]) / 0.1F;
                    if (age < 0 || age > 1) continue;
                    float u = i % N * CELL - 1.5F, v = i / N * CELL - 1.5F;
                    int a = (int) (230 * (1 - age));
                    quad(glow, m, right, front, side, 0.07F, u, v, u + CELL, v + CELL, null, a << 24 | 0xD9A8FF);
                }
            }
        }

        /** С обеих сторон рисунок одинаковый, не зеркальный. */
        private static void quad(VertexConsumer out, Matrix4f m, Direction right, Direction front, int side, float off, float u0, float v0, float u1, float v1,
                                 @org.jetbrains.annotations.Nullable net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, int color) {
            float dx = front.getStepX() * off * side, dz = front.getStepZ() * off * side;
            for (int i = 0; i < 4; i++) {
                float t = (i == 0 || i == 3 ? u0 : u1) * side, v = i < 2 ? v0 : v1;
                out.addVertex(m, 0.5F + right.getStepX() * t + dx, 2.5F + v, 0.5F + right.getStepZ() * t + dz).setColor(color);
                if (sprite == null) continue;
                out.setUv(sprite.getU(0.5F - side * t / 3), sprite.getV(0.5F - v / 3))
                        .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
                        .setNormal(front.getStepX() * side, 0, front.getStepZ() * side);
            }
        }

        @Override
        public boolean shouldRenderOffScreen(StorageGateBlockEntity be) {
            return true;
        }

        @Override
        public AABB getRenderBoundingBox(StorageGateBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(2, 4, 2);
        }
    }
}
