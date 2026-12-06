package com.moonDark.domain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.moonDark.MoonDark;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Уровни зданий как данные (геймкарта, раздел 8: «здания как данные: размер, стоимость, эффект»).
 * Файлы {@code data/<ns>/moon_dark_domain_building/<здание>.json} — их можно переопределить датапаком.
 * <pre>
 * { "levels": [ { "time": 60, "workers": 1, "monarch": 10,
 *                 "cost": { "wood": 64, "stone": 32 },
 *                 "stats": { "dark_matter_per_min": 4 } }, ... 10 уровней ] }
 * </pre>
 * {@code time} — секунды работы одного обычного воина, {@code workers} — рабочих мест,
 * {@code monarch} — уровень Монарха (нужен Замку). Клиент получает копию пакетом.
 */
public final class BuildingDefs extends SimpleJsonResourceReloadListener {

    public static final String FOLDER = "moon_dark_domain_building";

    /** Один уровень здания. */
    public record Level(int time, int workers, int monarch, Map<DomainResource, Integer> cost, Map<String, Double> stats) {
        public double stat(String key) {
            return stats.getOrDefault(key, 0.0);
        }
    }

    private static final Map<BuildingType, Level[]> SERVER = new EnumMap<>(BuildingType.class);
    private static final Map<BuildingType, Level[]> CLIENT = new EnumMap<>(BuildingType.class);
    /** Сырой JSON по зданиям — для отправки клиентам. */
    private static final Map<String, String> RAW = new LinkedHashMap<>();

    public BuildingDefs() {
        super(new com.google.gson.Gson(), FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        SERVER.clear();
        RAW.clear();
        files.forEach((id, json) -> {
            BuildingType type = BuildingType.byId(id.getPath());
            if (type == null) {
                MoonDark.LOGGER.warn("Неизвестное здание владений в данных: {}", id);
                return;
            }
            try {
                SERVER.put(type, parse(json.getAsJsonObject()));
                RAW.put(type.id(), json.toString());
            } catch (RuntimeException e) {
                MoonDark.LOGGER.error("Ошибка в данных здания {}: {}", id, e.getMessage());
            }
        });
        for (BuildingType type : BuildingType.values()) {
            if (!SERVER.containsKey(type)) MoonDark.LOGGER.error("Нет данных здания владений: {}", type.id());
        }
    }

    static Level[] parse(JsonObject root) {
        var array = root.getAsJsonArray("levels");
        if (array.size() != BuildingType.MAX_LEVEL) {
            throw new IllegalArgumentException("нужно " + BuildingType.MAX_LEVEL + " уровней, а не " + array.size());
        }
        Level[] levels = new Level[array.size()];
        for (int i = 0; i < levels.length; i++) {
            JsonObject o = array.get(i).getAsJsonObject();
            Map<DomainResource, Integer> cost = new EnumMap<>(DomainResource.class);
            if (o.has("cost")) {
                for (var e : o.getAsJsonObject("cost").entrySet()) {
                    int n = e.getValue().getAsInt();
                    if (n > 0) cost.put(DomainResource.byId(e.getKey()), n);
                }
            }
            Map<String, Double> stats = new LinkedHashMap<>();
            if (o.has("stats")) {
                for (var e : o.getAsJsonObject("stats").entrySet()) stats.put(e.getKey(), e.getValue().getAsDouble());
            }
            levels[i] = new Level(o.has("time") ? o.get("time").getAsInt() : 60, o.has("workers") ? o.get("workers").getAsInt() : 1,
                    o.has("monarch") ? o.get("monarch").getAsInt() : 0, Collections.unmodifiableMap(cost), Collections.unmodifiableMap(stats));
        }
        return levels;
    }

    /** Уровень здания (1–10) на сервере или клиенте; null — данных нет. */
    @Nullable
    public static Level level(BuildingType type, int level, boolean client) {
        Level[] levels = (client ? CLIENT : SERVER).get(type);
        if (levels == null || level < 1 || level > levels.length) return null;
        return levels[level - 1];
    }

    @Nullable
    public static Level server(BuildingType type, int level) {
        return level(type, level, false);
    }

    public static Map<String, String> raw() {
        return RAW;
    }

    /** Клиент: данные с сервера. */
    public static void acceptClient(Map<String, String> raw) {
        CLIENT.clear();
        raw.forEach((id, json) -> {
            BuildingType type = BuildingType.byId(id);
            if (type == null) return;
            try {
                CLIENT.put(type, parse(JsonParser.parseString(json).getAsJsonObject()));
            } catch (RuntimeException e) {
                MoonDark.LOGGER.error("Клиент: ошибка в данных здания {}: {}", id, e.getMessage());
            }
        });
    }
}
