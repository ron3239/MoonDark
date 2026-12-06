package com.moonDark.domain;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Здания Монарха (геймкарта, раздел 8). Размер и облик заданы кодом ({@link BuildingBlueprints}),
 * уровни — стоимость, время, рабочие места и характеристики — данными
 * ({@code data/<ns>/moon_dark_domain_building/<id>.json}, {@link BuildingDefs}).
 *
 * @param unlock уровень Замка, с которого здание можно поставить
 * @param limit  сколько таких зданий на участке (0 — без лимита)
 */
public enum BuildingType {
    CASTLE("castle", 17, 17, 1, 1, Items.LODESTONE),
    MINE("mine", 11, 11, 1, 0, Items.IRON_PICKAXE),
    BARRACKS("barracks", 13, 9, 2, 1, Items.IRON_SWORD),
    ALTAR("altar", 9, 9, 3, 1, Items.ENDER_EYE),
    FORGE("forge", 11, 9, 4, 1, Items.ANVIL),
    SCRIPTORIUM("scriptorium", 7, 7, 5, 1, Items.WRITABLE_BOOK),
    TRANSMUTER("transmuter", 11, 9, 6, 1, Items.BREWING_STAND);

    public static final int MAX_LEVEL = 10;

    private final String id;
    private final int width;
    private final int depth;
    private final int unlock;
    private final int limit;
    private final Item icon;

    BuildingType(String id, int width, int depth, int unlock, int limit, Item icon) {
        this.id = id;
        this.width = width;
        this.depth = depth;
        this.unlock = unlock;
        this.limit = limit;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    /** Ширина по X при повороте 0. Нечётная: у здания есть центральный блок. */
    public int width() {
        return width;
    }

    /** Глубина по Z при повороте 0. */
    public int depth() {
        return depth;
    }

    public int width(int rotation) {
        return (rotation & 1) == 0 ? width : depth;
    }

    public int depth(int rotation) {
        return (rotation & 1) == 0 ? depth : width;
    }

    public int unlock() {
        return unlock;
    }

    public int limit() {
        return limit;
    }

    public ItemStack icon() {
        return new ItemStack(icon);
    }

    public Component displayName() {
        return Component.translatable("building.moon_dark." + id);
    }

    public Component description() {
        return Component.translatable("building.moon_dark." + id + ".desc");
    }

    public static BuildingType byId(String id) {
        for (BuildingType t : values()) {
            if (t.id.equals(id)) return t;
        }
        return null;
    }
}
