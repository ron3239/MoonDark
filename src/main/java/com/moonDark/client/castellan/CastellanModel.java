package com.moonDark.client.castellan;

import com.moonDark.MoonDark;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.rift.castellan.CastellanConstruct;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Модель конструкта Цитадели: файлы по имени модели, у взломанного — своя чёрно-фиолетовая
 * текстура ({@code <имя>_shadow.png}); маска свечения рядом ({@code _glowmask}). Голова следит
 * за взглядом поверх анимации.
 */
public class CastellanModel<T extends CastellanConstruct> extends GeoModel<T> {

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
        return rl("textures/entity/castellan/" + animatable.modelName() + suffix + ".png");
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
        GeoBone head = getAnimationProcessor().getBone("head");
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head == null || data == null) return;
        head.setRotX(head.getRotX() + data.headPitch() * Mth.DEG_TO_RAD);
        head.setRotY(head.getRotY() + Mth.clamp(data.netHeadYaw(), -45, 45) * Mth.DEG_TO_RAD);
    }
}
