package com.moonDark.entity;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.moonDark.MoonDark;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** Серверный датапак. Только явное назначение заменяет модель и атаки исходного моба. */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class ShadowAssignments extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation, WarriorType> templates = Map.of();

    private ShadowAssignments() {
        super(new Gson(), "moon_dark_shadow");
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new ShadowAssignments());
    }

    @Nullable
    public static WarriorType template(EntityType<?> type) {
        return templates.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        var id = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "warriors");
        if (!files.containsKey(id)) {
            templates = Map.of();
            return;
        }
        var root = files.get(id);
        if (!root.isJsonObject() || !root.getAsJsonObject().has("assignments")
                || !root.getAsJsonObject().get("assignments").isJsonObject()) {
            MoonDark.LOGGER.warn("{}: ожидается объект assignments, предыдущие назначения сохранены", id);
            return;
        }
        Map<ResourceLocation, WarriorType> next = new HashMap<>();
        root.getAsJsonObject().getAsJsonObject("assignments").entrySet().forEach(entry -> {
            ResourceLocation mob = ResourceLocation.tryParse(entry.getKey());
            JsonElement value = entry.getValue();
            if (value.isJsonObject()) value = value.getAsJsonObject().get("role");
            String name = value != null && value.isJsonPrimitive() ? value.getAsString() : "";
            WarriorType template = switch (name) {
                case "mage", "moon_dark:shadow_mage" -> WarriorType.MAGE;
                case "swordsman", "moon_dark:shadow_warrior" -> WarriorType.WARRIOR;
                default -> null;
            };
            if (mob == null || template == null) {
                MoonDark.LOGGER.warn("Пропущено назначение тени {} = {}", entry.getKey(), entry.getValue());
            } else if (BuiltInRegistries.ENTITY_TYPE.containsKey(mob)) {
                next.put(mob, template);
            }
        });
        templates = Map.copyOf(next);
    }
}
