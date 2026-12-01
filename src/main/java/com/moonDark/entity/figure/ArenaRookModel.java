package com.moonDark.entity.figure;

import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** Модель ладьи; ферзь пока использует её же с другой текстурой (заглушка до своей модели). */
public class ArenaRookModel<T extends ArenaRookEntity> extends GeoModel<T> {

    private static final ResourceLocation QUEEN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/entity/arena_queen.png");

    @Override
    public ResourceLocation getModelResource(T object) {
        return ResourceLocation.parse(MoonDark.MOD_ID + ":geo/arena_rook.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T object) {
        if (object instanceof ArenaQueenEntity) return QUEEN_TEXTURE;
        return ResourceLocation.parse(MoonDark.MOD_ID + ":textures/entity/arena_rook.png");
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        // Нет анимаций - возвращаем пустой
        return null;
    }
}