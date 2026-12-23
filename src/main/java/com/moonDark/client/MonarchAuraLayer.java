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
 * и запас поглощения. Цвет — от голубого после пробуждения к фиолетовому со всеми узлами запаса.
 */
public class MonarchAuraLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation SWIRL = ResourceLocation.withDefaultNamespace("textures/entity/creeper/creeper_armor.png");
    private static final ResourceLocation AURA_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_aura");
    private static final ResourceLocation AURA_TREE_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "tree_deep_aura");
    /** Вместимость ауры после пробуждения и со всеми узлами запаса (10 и 17): для цвета. */
    private static final float AURA_MIN = 10F;
    private static final float AURA_MAX = 17F;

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

        AttributeModifier tree = max.getModifier(AURA_TREE_ID);
        float limit = (float) (aura.amount() + (tree == null ? 0 : tree.amount()));
        float t = Mth.clamp((limit - AURA_MIN) / (AURA_MAX - AURA_MIN), 0, 1);
        float fill = Mth.clamp(absorption / limit, 0.25F, 1F);
        int r = (int) (Mth.lerp(t, 90, 160) * fill);
        int g = (int) (Mth.lerp(t, 170, 40) * fill);
        int b = (int) (Mth.lerp(t, 255, 255) * fill);

        float scroll = ageInTicks * 0.01F;
        VertexConsumer consumer = buffers.getBuffer(RenderType.energySwirl(SWIRL, scroll % 1F, (scroll * 0.7F) % 1F));
        // Своя модель шире брони (правки 8: аура была под бронёй — модель игрока ×1,04 у́же наплечников)
        PlayerModel<AbstractClientPlayer> model = auraModel(player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM);
        getParentModel().copyPropertiesTo(model);
        model.hat.visible = model.jacket.visible = model.leftSleeve.visible = model.rightSleeve.visible = false;
        model.leftPants.visible = model.rightPants.visible = false;
        model.renderToBuffer(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.color(255, r, g, b));
    }

    /** Раздутие ауры: броня — 1,0 пикселя, аура — чуть дальше. */
    private static final float AURA_INFLATE = 1.35F;
    private static PlayerModel<AbstractClientPlayer> wide, slim;

    private static PlayerModel<AbstractClientPlayer> auraModel(boolean slimArms) {
        if (slimArms) {
            if (slim == null) slim = bake(true);
            return slim;
        }
        if (wide == null) wide = bake(false);
        return wide;
    }

    private static PlayerModel<AbstractClientPlayer> bake(boolean slimArms) {
        var mesh = PlayerModel.createMesh(new net.minecraft.client.model.geom.builders.CubeDeformation(AURA_INFLATE), slimArms);
        return new PlayerModel<>(net.minecraft.client.model.geom.builders.LayerDefinition.create(mesh, 64, 64).bakeRoot(), slimArms);
    }
}
