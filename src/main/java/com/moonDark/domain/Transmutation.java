package com.moonDark.domain;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.moonDark.MoonDark;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Трансмутатор (геймкарта, раздел 8): Тёмная материя → обычные руды и слитки, в одну сторону.
 * <p>
 * Курс — сколько материи стоит предмет — данные: {@code data/<ns>/moon_dark_transmutation/*.json}.
 * Предмет другого мода, которого в данных нет, но который лежит в тегах {@code c:ingots}, {@code c:gems},
 * {@code c:raw_materials} или {@code c:dusts}, оценивается по тому, что из него делают: чем прочнее и
 * сильнее снаряжение, которое он чинит, тем он дороже ({@link #gearValue}). Поэтому драконья сталь
 * и её аналоги не продаются по цене железа, даже если мод никому не известен.
 * <p>
 * Материя списывается по мере работы и копится в здании ({@link Building#paid}), поэтому дорогой предмет
 * можно делать несколько суток: суточный лимит ограничивает расход, а не цену.
 */
public final class Transmutation {

    public static final String FOLDER = "moon_dark_transmutation";
    /** Потолок автоматической оценки. TODO(balance) */
    private static final int MAX_AUTO = 2048;

    private static Map<String, Integer> exact = Map.of();
    private static Set<String> blacklist = Set.of();
    /** Готовая таблица: считается по данным, когда теги уже загружены. */
    private static Map<String, Integer> server;
    private static Map<String, Integer> client = Map.of();

    private Transmutation() {
    }

    /** Данные курса из датапаков. */
    public static final class Loader extends SimpleJsonResourceReloadListener {
        public Loader() {
            super(new Gson(), FOLDER);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, Integer> rates = new LinkedHashMap<>();
            Set<String> black = new HashSet<>();
            // Свой файл — первым: файлы других датапаков уточняют его
            List<ResourceLocation> order = new ArrayList<>(new TreeMap<>(files).keySet());
            order.sort(java.util.Comparator.comparing(id -> !id.getNamespace().equals(MoonDark.MOD_ID)));
            for (ResourceLocation id : order) {
                try {
                    var root = files.get(id).getAsJsonObject();
                    if (root.has("rates")) root.getAsJsonObject("rates").entrySet().forEach(e -> rates.put(e.getKey(), e.getValue().getAsInt()));
                    if (root.has("blacklist")) root.getAsJsonArray("blacklist").forEach(e -> black.add(e.getAsString()));
                } catch (RuntimeException e) {
                    MoonDark.LOGGER.error("Ошибка в курсе Трансмутатора {}: {}", id, e.getMessage());
                }
            }
            exact = rates;
            blacklist = black;
            server = null;
        }
    }

    /** Таблица сервера: id предмета → цена в материи. */
    public static Map<String, Integer> table() {
        if (server == null) server = build();
        return server;
    }

    public static void acceptClient(Map<String, Integer> table) {
        client = new LinkedHashMap<>(table);
    }

    /** Стоимость предмета в Тёмной материи; 0 — нельзя. */
    public static int rate(String itemId, boolean onClient) {
        return (onClient ? client : table()).getOrDefault(itemId, 0);
    }

    /** Все предметы, которые можно получить (клиент — по таблице с сервера). */
    public static List<Item> targets(boolean onClient) {
        List<Item> out = new ArrayList<>();
        for (String id : (onClient ? client : table()).keySet()) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key != null && BuiltInRegistries.ITEM.containsKey(key)) out.add(BuiltInRegistries.ITEM.get(key));
        }
        return out;
    }

    // ===== Оценка =====

    private static TagKey<Item> tag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
    }

    private static Map<String, Integer> build() {
        Map<String, Integer> vanilla = new LinkedHashMap<>(), modded = new TreeMap<>();
        Map<TagKey<Item>, Integer> tags = new LinkedHashMap<>();
        exact.forEach((k, v) -> {
            if (k.startsWith("#") && ResourceLocation.tryParse(k.substring(1)) != null) tags.put(tag(k.substring(1)), v);
            else if (v > 0 && known(k)) (k.startsWith("minecraft:") ? vanilla : modded).put(k, v);
        });
        Map<Item, Double> gear = gearValue();
        Map<String, Integer> byMaterial = new HashMap<>();
        List<Item> derived = new ArrayList<>();
        TagKey<Item> ingots = tag("c:ingots"), gems = tag("c:gems"), raw = tag("c:raw_materials"), dusts = tag("c:dusts");
        for (Item item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (banned(item, id)) {
                modded.remove(id);
                vanilla.remove(id);
                continue;
            }
            ItemStack stack = new ItemStack(item);
            boolean metal = stack.is(ingots), gem = stack.is(gems);
            int price = exact.getOrDefault(id, 0);
            if (price <= 0) {
                for (var e : tags.entrySet()) if (stack.is(e.getKey())) price = Math.max(price, e.getValue());
                if (id.startsWith("minecraft:")) {
                    if (metal || gem) material(stack, byMaterial, 0);
                    continue; // ванильное — только из списка
                }
                if (price <= 0 && (metal || gem)) price = auto(stack, gem ? 24 : 8, gear.getOrDefault(item, 0.0));
                if (price <= 0 && (stack.is(raw) || stack.is(dusts))) {
                    derived.add(item);
                    continue;
                }
            }
            if (price <= 0) continue;
            if (metal || gem) material(stack, byMaterial, price);
            if (!id.startsWith("minecraft:")) modded.put(id, price);
        }
        // Сырьё и пыль стоят столько же, сколько слиток или камень того же материала
        for (Item item : derived) {
            ItemStack stack = new ItemStack(item);
            int price = 0;
            for (TagKey<Item> t : stack.getTags().toList()) {
                String name = materialName(t);
                if (name != null) price = Math.max(price, byMaterial.getOrDefault(name, 0));
            }
            modded.put(BuiltInRegistries.ITEM.getKey(item).toString(), price > 0 ? price : auto(stack, 6, gear.getOrDefault(item, 0.0)));
        }
        Map<String, Integer> out = new LinkedHashMap<>(vanilla);
        out.putAll(modded);
        return out;
    }

    private static boolean known(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key);
    }

    private static boolean banned(Item item, String id) {
        if (blacklist.contains(id)) return true;
        for (String b : blacklist) {
            if (b.startsWith("#") && new ItemStack(item).is(tag(b.substring(1)))) return true;
        }
        return false;
    }

    private static void material(ItemStack stack, Map<String, Integer> byMaterial, int price) {
        int p = price > 0 ? price : exact.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 0);
        if (p <= 0) return;
        stack.getTags().forEach(t -> {
            String name = materialName(t);
            if (name != null) byMaterial.merge(name, p, Math::max);
        });
    }

    /** «steel» из {@code c:ingots/steel}, {@code c:dusts/steel} и так далее. */
    private static String materialName(TagKey<Item> tag) {
        String path = tag.location().getPath();
        int slash = path.indexOf('/');
        if (!tag.location().getNamespace().equals("c") || slash < 0) return null;
        return switch (path.substring(0, slash)) {
            case "ingots", "gems", "raw_materials", "dusts" -> path.substring(slash + 1);
            default -> null;
        };
    }

    /** Цена неизвестного предмета мода: не ниже {@code base}, дороже за сильное снаряжение, редкость и огнестойкость. */
    private static int auto(ItemStack stack, int base, double gear) {
        double price = Math.max(base, gear);
        price *= switch (stack.getRarity()) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 4;
            default -> 8;
        };
        if (stack.has(DataComponents.FIRE_RESISTANT)) price *= 1.5;
        return (int) Math.min(MAX_AUTO, Math.round(price));
    }

    /**
     * Ценность материала по снаряжению, которое им чинят. Шкала выставлена по ванили: железо ≈ 2,
     * алмаз ≈ 40, незерит ≈ 100; для модов — вдвое дороже, чтобы неизвестное не было выгоднее известного.
     */
    private static Map<Item, Double> gearValue() {
        Map<Item, Double> out = new HashMap<>();
        Set<Tier> tiers = new HashSet<>();
        for (Item item : BuiltInRegistries.ITEM) if (item instanceof TieredItem t) tiers.add(t.getTier());
        for (Tier t : tiers) {
            try {
                double score = Math.sqrt(Math.max(1, t.getUses()) / 250.0) * (1 + Math.max(0, t.getAttackDamageBonus())) / 3.0 * Math.max(1, t.getSpeed()) / 6.0;
                for (ItemStack s : t.getRepairIngredient().getItems()) out.merge(s.getItem(), 4 * score * score, Math::max);
            } catch (RuntimeException broken) {
                MoonDark.LOGGER.debug("Материал инструмента без починки: {}", t);
            }
        }
        for (ArmorMaterial m : BuiltInRegistries.ARMOR_MATERIAL) {
            try {
                double defense = m.toughness() * 4 * 0.6;
                for (int d : m.defense().values()) defense += d;
                double price = 4 * Math.pow(defense / 20.0, 5); // у железа сумма 20 вместе с «телом» (лошадь)
                for (ItemStack s : m.repairIngredient().get().getItems()) out.merge(s.getItem(), price, Math::max);
            } catch (RuntimeException broken) {
                MoonDark.LOGGER.debug("Материал брони без починки: {}", m);
            }
        }
        return out;
    }

    // ===== Работа =====

    /** Такт раз в секунду у работающего Трансмутатора. @return изменилось ли что-нибудь */
    static boolean tick(MinecraftServer server, DomainManager.Plot plot, Building b, BuildingDefs.Level def) {
        if (b.transmuteTarget.isEmpty()) return false;
        int rate = rate(b.transmuteTarget, false);
        if (rate <= 0) return false;
        long day = Production.day(server.overworld());
        if (day != b.day) {
            b.day = day;
            b.dayUsed = 0;
        }
        long left = (long) def.stat("daily_limit") - b.dayUsed;
        long have = plot.storage.get(DomainResource.DARK_MATTER);
        if (b.orderLeft > 0) left = Math.min(left, (long) rate * b.orderLeft - b.paid);
        if (left > 0 && have > 0) b.buffer += def.stat("dark_matter_per_min") * b.workSpeed() * DomainLogic.debugSpeed / 60.0;
        else b.buffer = Math.min(b.buffer, 1); // простой не копит работу впрок
        long spend = Math.min((long) b.buffer, Math.min(left, have));
        boolean changed = false;
        if (spend > 0 && plot.storage.takeOne(DomainResource.DARK_MATTER, spend)) {
            b.buffer -= spend;
            b.dayUsed += spend;
            b.paid += spend;
            changed = true;
        }
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(b.transmuteTarget));
        while (b.paid >= rate && b.orderLeft != 0) {
            b.paid -= rate;
            plot.storage.addProduct(item, 1);
            changed = true;
            if (Production.made(server, plot, b, item)) break;
        }
        return changed;
    }
}
