package com.moonDark.entity;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.moonDark.MoonDark;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Классы теневых воинов по типу моба — только явные назначения, без угадывания по оружию или здоровью.
 * <p>
 * Источники, от общего к частному (последний важнее):
 * <ol>
 *     <li>{@code data/moon_dark/moon_dark_shadow/warriors.json} мода;</li>
 *     <li>файлы в {@code moon_dark_shadow/} любых датапаков — так сборка или другой мод добавляет своих мобов;</li>
 *     <li>{@code config/moon_dark/shadow_classes.json} — личные правки без датапака, применяются по {@code /reload}.</li>
 * </ol>
 * Моб, которого нет в реестре (мод не установлен), пропускается без ошибки. Моб без назначения взламывается
 * как раньше: сохраняет облик и бой, класса у него нет ({@link ShadowRole#UNASSIGNED}).
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class ShadowAssignments extends SimpleJsonResourceReloadListener {

    /** Класс и облик: {@code template} — готовый воин мода, null — моб сохраняет свой облик. */
    public record Assignment(ShadowRole role, @Nullable WarriorType template) {
    }

    private static final String CONFIG_FILE = "shadow_classes.json";
    private static volatile Map<ResourceLocation, Assignment> assignments = Map.of();

    private ShadowAssignments() {
        super(new Gson(), "moon_dark_shadow");
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new ShadowAssignments());
    }

    @Nullable
    public static Assignment get(EntityType<?> type) {
        return assignments.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    /** Готовый воин мода для этого моба или null — моб сохраняет облик. */
    @Nullable
    public static WarriorType template(EntityType<?> type) {
        Assignment a = get(type);
        return a == null ? null : a.template();
    }

    public static ShadowRole role(EntityType<?> type) {
        Assignment a = get(type);
        return a == null ? ShadowRole.UNASSIGNED : a.role();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Assignment> next = new HashMap<>();
        new TreeMap<>(files).entrySet().stream()
                .sorted(Comparator.comparing(e -> !e.getKey().getNamespace().equals(MoonDark.MOD_ID)))
                .forEach(e -> read(e.getKey().toString(), e.getValue(), next));
        readConfig(next);
        assignments = Map.copyOf(next);
        MoonDark.LOGGER.info("Классы теневых воинов: назначено мобов — {}", next.size());
    }

    private static void readConfig(Map<ResourceLocation, Assignment> out) {
        Path file = FMLPaths.CONFIGDIR.get().resolve(MoonDark.MOD_ID).resolve(CONFIG_FILE);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, """
                        {
                          "_comment": "Свои назначения классов поверх датапаков. Пример: \\"iceandfire:troll\\": \\"tank\\". Классы: swordsman, mage, tank, healer, craftsman; none — без класса. Применить: /reload",
                          "assignments": {}
                        }
                        """);
                return;
            }
            read(file.toString(), JsonParser.parseString(Files.readString(file)), out);
        } catch (IOException | RuntimeException e) {
            MoonDark.LOGGER.error("Классы воинов: файл {} не прочитан: {}", file, e.getMessage());
        }
    }

    /** Разобрать один файл. Ошибка в строке пропускает строку, а не весь файл. */
    static void read(String source, JsonElement root, Map<ResourceLocation, Assignment> out) {
        if (!root.isJsonObject() || !(root.getAsJsonObject().get("assignments") instanceof JsonObject map)) {
            MoonDark.LOGGER.warn("Классы воинов: в {} нет объекта assignments", source);
            return;
        }
        for (var entry : map.entrySet()) {
            ResourceLocation mob = ResourceLocation.tryParse(entry.getKey());
            if (mob == null) {
                MoonDark.LOGGER.warn("Классы воинов: {} — неверный id моба «{}»", source, entry.getKey());
                continue;
            }
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(mob)) continue; // мод не установлен
            if (isNone(entry.getValue())) {
                out.remove(mob);
                continue;
            }
            Assignment a = parse(entry.getValue());
            if (a == null) MoonDark.LOGGER.warn("Классы воинов: {} — неизвестный класс у {}: {}", source, mob, entry.getValue());
            else out.put(mob, a);
        }
    }

    private static boolean isNone(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsString().equals("none");
    }

    @Nullable
    private static Assignment parse(JsonElement value) {
        String name = "", model = "";
        if (value instanceof JsonObject o) {
            // «role» — имя поля до правок 4
            name = o.has("class") ? o.get("class").getAsString() : o.has("role") ? o.get("role").getAsString() : "";
            if (o.has("model")) model = o.get("model").getAsString();
        } else if (value.isJsonPrimitive()) {
            name = value.getAsString();
        }
        if (name.equals("moon_dark:shadow_mage")) name = "mage";
        if (name.equals("moon_dark:shadow_warrior")) name = "swordsman";
        for (ShadowRole role : ShadowRole.values()) {
            if (role == ShadowRole.UNASSIGNED || !role.id().equals(name)) continue;
            WarriorType body = role == ShadowRole.MAGE ? WarriorType.MAGE : WarriorType.WARRIOR;
            boolean ownBody = role == ShadowRole.SWORDSMAN || role == ShadowRole.MAGE;
            return new Assignment(role, model.equals("shadow") || (ownBody && !model.equals("original")) ? body : null);
        }
        return null;
    }
}
