package com.moonDark.item.MoonDark;

import com.moonDark.MoonDark;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Облики «Чёрной Луны»: только внешний вид, свойства меча одни и те же. Облик хранится в самом мече;
 * сменить — положить меч в сетку крафта. Модели и текстуры делает {@code tools/monarch_sword/gen.py}.
 */
public enum SwordLook {
    ECLIPSE("monarch_eclipse"), CRESCENT("monarch_crescent"), SHARD("monarch_shard"), CROWN("monarch_crown"),
    /** Прежний меч. */
    CLASSIC("moondark_sword");

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MoonDark.MOD_ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COMPONENT = COMPONENTS.registerComponentType("sword_look",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    public final ResourceLocation geo, texture;

    SwordLook(String file) {
        geo = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "geo/" + file + ".geo.json");
        texture = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/item/" + file + ".png");
    }

    public static SwordLook of(ItemStack stack) {
        return values()[Mth.clamp(stack.getOrDefault(COMPONENT, 0), 0, values().length - 1)];
    }

    public ItemStack on(ItemStack stack) {
        stack.set(COMPONENT, ordinal());
        return stack;
    }

    public Component title() {
        return Component.translatable("item.moon_dark.moondark_sword.look." + name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Меч один в сетке → он же со следующим обликом: чары, имя и прочность остаются. */
    public static class Recipe extends CustomRecipe {

        public static final Supplier<RecipeSerializer<Recipe>> SERIALIZER =
                com.moonDark.item.PromotionSealRecipe.SERIALIZERS.register("sword_look", () -> new SimpleCraftingRecipeSerializer<>(Recipe::new));

        public Recipe(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack only(CraftingInput input) {
            ItemStack found = ItemStack.EMPTY;
            for (int i = 0; i < input.size(); i++) {
                if (input.getItem(i).isEmpty()) continue;
                if (!found.isEmpty()) return ItemStack.EMPTY;
                found = input.getItem(i);
            }
            return found.getItem() instanceof MoonDarkSword ? found : ItemStack.EMPTY;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !only(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack sword = only(input);
            return sword.isEmpty() ? ItemStack.EMPTY : values()[(of(sword).ordinal() + 1) % values().length].on(sword.copyWithCount(1));
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return true;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SERIALIZER.get();
        }

        /** Загрузить класс до регистрации сериализаторов. */
        public static void init() {
        }
    }
}
