package com.moonDark.item;

import com.moonDark.MoonDark;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Снаряжение Кузни владений (правки 8): четыре ступени — Сумеречная, Теневая, Пустотная и Легата.
 * У каждой меч, топор и четыре части брони. Куётся только в Кузне (рецептов верстака нет); носят
 * воины армии и сам игрок. Верхняя ступень чуть слабее незеритовой — место для будущей брони Монарха.
 * <pre>
 * ступень   броня (шлем/грудь/ноги/ботинки)  прочн.  отбр.   меч (урон)  прочность
 * Сумерки   2/6/5/2                           0       0       6           300
 * Тень      2/6/5/2                           1       0       6,5         800
 * Пустота   3/8/6/3                           2       0       7           1600
 * Легат     3/8/6/3                           2,5     0,05    7,5         1900
 * </pre>
 * Незерит для сравнения: 3/8/6/3, прочность брони 3, отбрасывание 0,1, меч 8, прочность 2031.
 */
public final class ShadowGear {

    private ShadowGear() {
    }

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, MoonDark.MOD_ID);

    public enum Grade {
        DUSK("dusk", new int[]{2, 6, 5, 2}, 0F, 0F, 2F, 300, 12),
        SHADE("shade", new int[]{2, 6, 5, 2}, 1F, 0F, 2.5F, 800, 14),
        VOID("void", new int[]{3, 8, 6, 3}, 2F, 0F, 3F, 1600, 15),
        LEGATE("legate", new int[]{3, 8, 6, 3}, 2.5F, 0.05F, 3.5F, 1900, 16);

        public final String id;
        final int[] defense; // шлем, грудь, ноги, ботинки
        final float toughness;
        final float knockback;
        final float damage;
        final int uses;
        final int enchant;

        Grade(String id, int[] defense, float toughness, float knockback, float damage, int uses, int enchant) {
            this.id = id;
            this.defense = defense;
            this.toughness = toughness;
            this.knockback = knockback;
            this.damage = damage;
            this.uses = uses;
            this.enchant = enchant;
        }

        Tier tier() {
            return new SimpleTier(this == DUSK ? BlockTags.INCORRECT_FOR_IRON_TOOL : BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
                    uses, this == DUSK ? 6F : 8F, damage, enchant, () -> Ingredient.of(net.minecraft.world.item.Items.IRON_INGOT));
        }
    }

    /** Часть снаряжения: что это и сколько «весит» в цене и времени Кузни. */
    public enum Piece {
        SWORD("sword", 2), AXE("axe", 3), HELMET("helmet", 5), CHESTPLATE("chestplate", 8), LEGGINGS("leggings", 7), BOOTS("boots", 4);

        public final String id;
        public final int weight;

        Piece(String id, int weight) {
            this.id = id;
            this.weight = weight;
        }
    }

    private static final Map<Grade, DeferredHolder<ArmorMaterial, ArmorMaterial>> MATERIALS = new EnumMap<>(Grade.class);
    /** Все предметы: ступень → часть → предмет, в порядке объявления. */
    public static final Map<Grade, Map<Piece, DeferredItem<? extends Item>>> ITEMS = new EnumMap<>(Grade.class);

    static {
        for (Grade g : Grade.values()) {
            MATERIALS.put(g, ARMOR_MATERIALS.register(g.id, () -> {
                EnumMap<ArmorItem.Type, Integer> def = new EnumMap<>(ArmorItem.Type.class);
                def.put(ArmorItem.Type.HELMET, g.defense[0]);
                def.put(ArmorItem.Type.CHESTPLATE, g.defense[1]);
                def.put(ArmorItem.Type.LEGGINGS, g.defense[2]);
                def.put(ArmorItem.Type.BOOTS, g.defense[3]);
                def.put(ArmorItem.Type.BODY, g.defense[1]);
                return new ArmorMaterial(def, g.enchant, SoundEvents.ARMOR_EQUIP_NETHERITE,
                        () -> Ingredient.of(net.minecraft.world.item.Items.IRON_INGOT),
                        List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, g.id))), g.toughness, g.knockback);
            }));
        }
        for (Grade g : Grade.values()) {
            Map<Piece, DeferredItem<? extends Item>> m = new LinkedHashMap<>();
            Tier tier = g.tier();
            m.put(Piece.SWORD, Items.ITEMS.register(g.id + "_sword", () -> new GearSword(tier,
                    new Item.Properties().attributes(SwordItem.createAttributes(tier, 3, -2.4F)))));
            m.put(Piece.AXE, Items.ITEMS.register(g.id + "_axe", () -> new GearAxe(tier,
                    new Item.Properties().attributes(AxeItem.createAttributes(tier, 5F, -3.0F)))));
            m.put(Piece.HELMET, armor(g, ArmorItem.Type.HELMET, "helmet"));
            m.put(Piece.CHESTPLATE, armor(g, ArmorItem.Type.CHESTPLATE, "chestplate"));
            m.put(Piece.LEGGINGS, armor(g, ArmorItem.Type.LEGGINGS, "leggings"));
            m.put(Piece.BOOTS, armor(g, ArmorItem.Type.BOOTS, "boots"));
            ITEMS.put(g, m);
        }
    }

    private static DeferredItem<? extends Item> armor(Grade g, ArmorItem.Type type, String piece) {
        int factor = g.uses / 60;
        return Items.ITEMS.register(g.id + "_" + piece, () -> new GearArmor(MATERIALS.get(g), type,
                new Item.Properties().durability(type.getDurability(factor))));
    }

    /** Подсказка всех предметов Кузни: откуда и для кого. */
    static void hint(List<Component> tooltip) {
        tooltip.add(Component.translatable("item.moon_dark.shadow_gear.hint").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
    }

    static final class GearSword extends SwordItem {
        GearSword(Tier tier, Properties properties) {
            super(tier, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            hint(tooltip);
        }
    }

    static final class GearAxe extends AxeItem {
        GearAxe(Tier tier, Properties properties) {
            super(tier, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            hint(tooltip);
        }
    }

    static final class GearArmor extends ArmorItem {
        GearArmor(Holder<ArmorMaterial> material, Type type, Properties properties) {
            super(material, type, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            hint(tooltip);
        }
    }

    /** Заставить статический блок выполниться до регистрации предметов. */
    public static void init() {
    }
}
