package com.moonDark.client.rift;

import com.moonDark.MoonDark;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.rift.RiftMob;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Модель моба разлома: файлы по имени модели, у взломанного — своя чёрно-фиолетовая
 * текстура ({@code <имя>_shadow.png}); маска свечения рядом ({@code _glowmask}). Голова следит
 * за взглядом поверх анимации.
 */
public class RiftMobModel<T extends RiftMob> extends GeoModel<T> {

    /** Кости, которые бой может убрать: знамя и щит Командора, кольца Эгиды Стража. */
    private static final String[] HIDEABLE = {"banner", "shield", "rings"};

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, path);
    }

    @Override
    public ResourceLocation getModelResource(T animatable) {
        return rl("geo/" + animatable.modelName() + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        String suffix = ShadowMark.isMarked(animatable) ? "_shadow" : "";
        return rl("textures/entity/" + animatable.theme().id() + "/" + animatable.modelName() + suffix + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return rl("animations/" + animatable.modelName() + ".animation.json");
    }

    @Override
    public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> state) {
        for (String name : HIDEABLE) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) bone.setHidden(animatable.boneHidden(name));
        }
        lookAt(getAnimationProcessor().getBone("head"), state, animatable.maxHeadTurn());
    }

    /**
     * Доворот головы к взгляду поверх анимации. Метку «кость изменена» сразу снимаем: иначе GeckoLib
     * считает, что голову повернула анимация, не возвращает её в покой, и доворот копится кадр за кадром —
     * причём у всех мобов вида разом, модель у них одна.
     */
    public static void lookAt(GeoBone head, AnimationState<?> state, float maxTurn) {
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head == null || data == null) return;
        head.setRotX(head.getRotX() + Mth.clamp(data.headPitch(), -40, 40) * Mth.DEG_TO_RAD);
        head.setRotY(head.getRotY() + Mth.clamp(data.netHeadYaw(), -maxTurn, maxTurn) * Mth.DEG_TO_RAD);
        head.resetStateChanges();
    }
}
