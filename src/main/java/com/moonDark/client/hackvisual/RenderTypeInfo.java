package com.moonDark.client.hackvisual;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * Что можно узнать о {@link RenderType}, через который рендерер рисует модель:
 * имя и текстуру. Поля закрыты в ванилле и открыты access transformer'ом
 * ({@code META-INF/accesstransformer.cfg}).
 */
public final class RenderTypeInfo {

    private RenderTypeInfo() {
    }

    public static String name(RenderType type) {
        return type.name;
    }

    public static Optional<ResourceLocation> texture(RenderType type) {
        if (type instanceof RenderType.CompositeRenderType composite) {
            return composite.state().textureState.cutoutTexture();
        }
        return Optional.empty();
    }

    /** Текстура-атлас (блоки, предметы): её нельзя перекрашивать целиком. */
    public static boolean isAtlas(ResourceLocation texture) {
        return texture.getPath().startsWith("textures/atlas/");
    }

    /**
     * Рисует ли этот тип модель сущности (а не тень, табличку с именем, контур или линии).
     * Сюда попадают ванильные entity-типы, броня, глаза; GeckoLib использует те же типы.
     */
    public static boolean isModelLayer(RenderType type) {
        String name = name(type);
        if (name.equals("entity_shadow") || name.equals("energy_swirl") || name.contains("glint")) return false;
        return name.startsWith("entity_")
                || name.startsWith("armor_")
                || name.equals("eyes")
                || name.startsWith("item_entity_");
    }

    /** Полупрозрачный ли тип (тогда и замену делаем полупрозрачной). */
    public static boolean isTranslucent(RenderType type) {
        String name = name(type);
        return name.contains("translucent") || name.equals("eyes");
    }

    /** Сдвинут ли тип к камере (броня, {@code *_z_offset}) — слои поверх должны повторять сдвиг. */
    public static boolean isLayered(RenderType type) {
        String name = name(type);
        return name.startsWith("armor_") || name.endsWith("_z_offset");
    }

    /** Свечение (глаза паука, эндермена): рисуется поверх без освещения. */
    public static boolean isEmissive(RenderType type) {
        String name = name(type);
        return name.equals("eyes") || name.contains("emissive");
    }
}
