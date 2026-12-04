package com.moonDark.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.MoonDark;
import com.moonDark.config.MoonDarkClientConfig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Аура Монарха на модели игрока (геймкарта: «клиентский рендер-слой меняет цвет ауры
 * с уровнем, на максимуме фиолетовый, выключатель в настройках»).
 * <p>
 * Видна у любого игрока, у которого есть модификатор ауры (атрибут синхронизируется)
 * и запас поглощения. Цвет — от голубого на старте к фиолетовому на максимуме.
 */
public class MonarchAuraLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation SWIRL = ResourceLocation.withDefaultNamespace("textures/entity/creeper/creeper_armor.png");
    private static final ResourceLocation AURA_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_aura");
    /** Лимит ауры на старте и на максимуме (по умолчанию 4,4 и 44): для цвета. */
    private static final float AURA_MIN = 4.4F;
    private static final float AURA_MAX = 44F;

    public MonarchAuraLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!MoonDarkClientConfig.get(MoonDarkClientConfig.SHOW_AURA_LAYER) || player.isInvisible()) return;
        AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (max == null) return;
        AttributeModifier aura = max.getModifier(AURA_ID);
        float absorption = player.getAbsorptionAmount();
        if (aura == null || absorption <= 0.01F) return;

        float t = Mth.clamp(((float) aura.amount() - AURA_MIN) / (AURA_MAX - AURA_MIN), 0, 1);
        float fill = Mth.clamp(absorption / (float) aura.amount(), 0.25F, 1F);
        int r = (int) (Mth.lerp(t, 90, 160) * fill);
        int g = (int) (Mth.lerp(t, 170, 40) * fill);
        int b = (int) (Mth.lerp(t, 255, 255) * fill);

        float scroll = ageInTicks * 0.01F;
        VertexConsumer consumer = buffers.getBuffer(RenderType.energySwirl(SWIRL, scroll % 1F, (scroll * 0.7F) % 1F));
        poseStack.pushPose();
        poseStack.scale(1.04F, 1.02F, 1.04F);
        getParentModel().renderToBuffer(poseStack, consumer, light, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.color(255, r, g, b));
        poseStack.popPose();
    }
}
