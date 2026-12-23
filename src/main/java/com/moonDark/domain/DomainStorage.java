package com.moonDark.domain;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Склад владений: единицы ресурсов ({@link DomainResource}) и готовые предметы Трансмутатора.
 * Все изменения идут на серверном потоке, в одном такте с изъятием из Передатчика или выдачей в него,
 * поэтому предмет не может оказаться в двух местах сразу. Ёмкость по каждому ресурсу задаёт Замок.
 */
public final class DomainStorage {

    private final EnumMap<DomainResource, Long> resources = new EnumMap<>(DomainResource.class);
    /** Предметы Трансмутатора (слитки, руды других модов): id предмета → число. */
    private final Map<ResourceLocation, Long> goods = new LinkedHashMap<>();

    public long get(DomainResource resource) {
        return resources.getOrDefault(resource, 0L);
    }

    public Map<DomainResource, Long> resources() {
        return resources;
    }

    public Map<ResourceLocation, Long> goods() {
        return goods;
    }

    /**
     * Положить не больше {@code room} сверх лимита.
     *
     * @return сколько поместилось
     */
    public long add(DomainResource resource, long amount, long capacity) {
        long have = get(resource);
        long put = Math.max(0, Math.min(amount, capacity - have));
        if (put > 0) resources.put(resource, have + put);
        return put;
    }

    public boolean has(Map<DomainResource, Integer> cost) {
        for (var e : cost.entrySet()) {
            if (get(e.getKey()) < e.getValue()) return false;
        }
        return true;
    }

    /** Списать стоимость; false — не хватает, ничего не списано. */
    public boolean take(Map<DomainResource, Integer> cost) {
        if (!has(cost)) return false;
        cost.forEach((r, n) -> resources.put(r, get(r) - n));
        return true;
    }

    /** Вернуть стоимость (отмена стройки) — без лимита: ресурсы уже были на складе. */
    public void refund(Map<DomainResource, Integer> cost) {
        cost.forEach((r, n) -> resources.put(r, get(r) + n));
    }

    public boolean takeOne(DomainResource resource, long amount) {
        if (get(resource) < amount) return false;
        resources.put(resource, get(resource) - amount);
        return true;
    }

    public long goods(Item item) {
        return goods.getOrDefault(BuiltInRegistries.ITEM.getKey(item), 0L);
    }

    public void addGoods(Item item, long amount) {
        goods.merge(BuiltInRegistries.ITEM.getKey(item), amount, Long::sum);
    }

    /**
     * Продукция зданий. Слиток, который для склада — ресурс (железо, золото…), идёт в ресурс: из него
     * строят и куют. Раньше он ложился отдельной строкой, которую нельзя было ни потратить, ни забрать.
     */
    public void addProduct(Item item, long amount) {
        DomainResource resource = DomainTransfer.resourceFor(item);
        if (resource != null) resources.merge(resource, amount, Long::sum);
        else addGoods(item, amount);
    }

    public boolean takeGoods(Item item, long amount) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        long have = goods.getOrDefault(id, 0L);
        if (have < amount) return false;
        if (have == amount) goods.remove(id);
        else goods.put(id, have - amount);
        return true;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag res = new CompoundTag();
        resources.forEach((r, n) -> {
            if (n > 0) res.putLong(r.id(), n);
        });
        tag.put("Resources", res);
        CompoundTag g = new CompoundTag();
        goods.forEach((id, n) -> {
            if (n > 0) g.putLong(id.toString(), n);
        });
        tag.put("Goods", g);
        return tag;
    }

    public static DomainStorage load(CompoundTag tag) {
        DomainStorage storage = new DomainStorage();
        CompoundTag res = tag.getCompound("Resources");
        for (String key : res.getAllKeys()) storage.resources.put(DomainResource.byId(key), res.getLong(key));
        CompoundTag g = tag.getCompound("Goods");
        for (String key : g.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) storage.addProduct(BuiltInRegistries.ITEM.get(id), g.getLong(key));
        }
        return storage;
    }
}
