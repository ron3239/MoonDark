package com.moonDark.domain;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Трансмутатор (геймкарта, раздел 8): Тёмная материя → обычные руды и слитки, в одну сторону.
 * Курс — сколько материи стоит предмет: свой для ванильных, для предметов других модов — по тегам
 * {@code c:ingots}, {@code c:gems}, {@code c:raw_materials}, {@code c:dusts}. Предметы боссов
 * и бедрок в чёрном списке. Суточный лимит материи задаёт уровень. Готовое ложится на склад,
 * забирается через Передатчик. TODO(balance): курс.
 */
public final class Transmutation {

    private static final Map<String, Integer> VANILLA = new LinkedHashMap<>();
    private static final Set<String> BLACKLIST = Set.of("minecraft:nether_star", "minecraft:dragon_egg", "minecraft:bedrock",
            "minecraft:elytra", "minecraft:heavy_core", "minecraft:totem_of_undying", "moon_dark:void_pearl", "moon_dark:dark_matter");

    static {
        VANILLA.put("minecraft:coal", 1);
        VANILLA.put("minecraft:copper_ingot", 1);
        VANILLA.put("minecraft:redstone", 1);
        VANILLA.put("minecraft:lapis_lazuli", 1);
        VANILLA.put("minecraft:iron_ingot", 2);
        VANILLA.put("minecraft:quartz", 2);
        VANILLA.put("minecraft:amethyst_shard", 2);
        VANILLA.put("minecraft:gold_ingot", 4);
        VANILLA.put("minecraft:emerald", 24);
        VANILLA.put("minecraft:diamond", 32);
        VANILLA.put("minecraft:netherite_scrap", 96);
    }

    private static final String[][] TAGS = {{"ingots", "4"}, {"gems", "16"}, {"raw_materials", "3"}, {"dusts", "2"}};

    private Transmutation() {
    }

    /** Стоимость предмета в Тёмной материи; 0 — нельзя. */
    public static int rate(String itemId) {
        if (BLACKLIST.contains(itemId)) return 0;
        Integer fixed = VANILLA.get(itemId);
        if (fixed != null) return fixed;
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return 0;
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (id.getNamespace().equals("minecraft")) return 0; // ванильное — только из списка
        for (String[] t : TAGS) {
            if (stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", t[0])))) return Integer.parseInt(t[1]);
        }
        return 0;
    }

    /** Все предметы, которые можно получить: ванильные из списка и предметы модов по тегам. */
    public static List<Item> targets() {
        List<Item> out = new ArrayList<>();
        for (String id : VANILLA.keySet()) out.add(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals("minecraft") && rate(id.toString()) > 0) out.add(item);
        }
        return out;
    }

    /** Такт раз в секунду у работающего Трансмутатора. @return изменился ли склад */
    static boolean tick(MinecraftServer server, DomainManager.Plot plot, Building b, BuildingDefs.Level def) {
        if (b.transmuteTarget.isEmpty()) return false;
        int rate = rate(b.transmuteTarget);
        if (rate <= 0) return false;
        long day = server.overworld().getDayTime() / 24000L;
        if (day != b.day) {
            b.day = day;
            b.dayUsed = 0;
        }
        long limit = (long) def.stat("daily_limit");
        if (b.dayUsed + rate > limit) return false;
        b.buffer += def.stat("dark_matter_per_min") * b.workSpeed() * DomainLogic.debugSpeed / 60.0;
        boolean changed = false;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(b.transmuteTarget));
        while (b.buffer >= rate && b.dayUsed + rate <= limit && plot.storage.takeOne(DomainResource.DARK_MATTER, rate)) {
            b.buffer -= rate;
            b.dayUsed += rate;
            plot.storage.addGoods(item, 1);
            changed = true;
        }
        // Нет материи — не копим «долг»
        if (plot.storage.get(DomainResource.DARK_MATTER) < rate) b.buffer = Math.min(b.buffer, rate);
        return changed;
    }
}
