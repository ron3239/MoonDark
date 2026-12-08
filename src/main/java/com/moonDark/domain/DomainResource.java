package com.moonDark.domain;

import com.moonDark.MoonDark;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Ресурсы склада владений (правки 7, «Передача ресурсов»). Предметы, пришедшие через Передатчик,
 * превращаются в единицы ресурса: любое бревно — «Дерево», любой камень — «Камень». Так склад не
 * хранит тысячи разных предметов с компонентами (нечего дюпать), а стоимость зданий пишется
 * ресурсами, а не конкретными предметами. Теги {@code c:} подхватывают предметы других модов.
 * <p>
 * Тёмная материя через Передатчик не приходит: её добывает только Шахта.
 */
public enum DomainResource {
    /** Шахта. Основа всего: строительство, улучшения, Трансмутатор. */
    DARK_MATTER("dark_matter", null, null),
    /** Леса и каркасы ранних уровней. */
    WOOD("wood", tag("minecraft", "logs"), Items.OAK_LOG),
    /** Стены и фундаменты. */
    STONE("stone", tag("c", "cobblestones"), Items.STONE), // значок и выдача — камень (правки 8), принимается и булыжник
    /** Механизмы, крепления: Шахта, Кузня. */
    IRON("iron", tag("c", "ingots/iron"), Items.IRON_INGOT),
    /** Трубы и проводка: Трансмутатор, Кузня. */
    COPPER("copper", tag("c", "ingots/copper"), Items.COPPER_INGOT),
    /** Убранство средних уровней: Скрипторий, Алтарь, Замок. */
    GOLD("gold", tag("c", "ingots/gold"), Items.GOLD_INGOT),
    /** Свет и кристаллы. */
    AMETHYST("amethyst", tag("c", "gems/amethyst"), Items.AMETHYST_SHARD),
    /** Стены поздних уровней, Алтарь. */
    OBSIDIAN("obsidian", tag("c", "obsidians"), Items.OBSIDIAN),
    /** Уровни 7+. */
    DIAMOND("diamond", tag("c", "gems/diamond"), Items.DIAMOND),
    /** Уровни 9–10. */
    NETHERITE("netherite", tag("c", "ingots/netherite"), Items.NETHERITE_INGOT),
    /** Награда разломов Монарху: высшие уровни Скриптория и Замка. */
    VOID_PEARL("void_pearl", null, null);

    private final String id;
    @Nullable
    private final TagKey<Item> tag;
    @Nullable
    private final Item canonical;

    DomainResource(String id, @Nullable TagKey<Item> tag, @Nullable Item canonical) {
        this.id = id;
        this.tag = tag;
        this.canonical = canonical;
    }

    private static TagKey<Item> tag(String namespace, String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    public String id() {
        return id;
    }

    public Component displayName() {
        return Component.translatable("domain_resource.moon_dark." + id);
    }

    /** Предмет для иконки и для выдачи со склада. */
    public Item item() {
        return switch (this) {
            case DARK_MATTER -> com.moonDark.item.Items.DARK_MATTER.get();
            case VOID_PEARL -> com.moonDark.item.Items.VOID_PEARL.get();
            default -> canonical;
        };
    }

    public ItemStack icon() {
        return new ItemStack(item());
    }

    /** Можно ли отправить ресурс через Передатчик. */
    public boolean transferable() {
        return this != DARK_MATTER;
    }

    /** Ресурс, которым считается предмет; null — Передатчик его не примет. Предметы с компонентами не принимаются. */
    @Nullable
    public static DomainResource of(ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) return null;
        if (stack.is(com.moonDark.item.Items.VOID_PEARL.get())) return VOID_PEARL;
        for (DomainResource resource : values()) {
            if (resource.tag != null && stack.is(resource.tag)) return resource;
        }
        // Камень без тега c:cobblestones: гладкий камень, глубинный сланец, чернокамень
        if (stack.is(Items.STONE) || stack.is(Items.DEEPSLATE) || stack.is(Items.COBBLED_DEEPSLATE)
                || stack.is(Items.BLACKSTONE) || stack.is(Items.TUFF)) return STONE;
        return null;
    }

    public static DomainResource byId(String id) {
        for (DomainResource r : values()) {
            if (r.id.equals(id)) return r;
        }
        MoonDark.LOGGER.warn("Неизвестный ресурс владений: {}", id);
        return DARK_MATTER;
    }

    public static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
