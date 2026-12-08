package com.moonDark.item;

import com.moonDark.MoonDark;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumSet;
import java.util.function.Supplier;

/**
 * Печать Повышения из Осколков Печати: в сетке ровно {@link PromotionSealItem#shardsNeeded()}
 * осколков разных тем и ничего больше (число зависит от конфига, поэтому рецепт особый).
 * Привязка к собравшему — {@link SealEvents}.
 */
public class PromotionSealRecipe extends CustomRecipe {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MoonDark.MOD_ID);

    public static final Supplier<RecipeSerializer<PromotionSealRecipe>> SERIALIZER =
            SERIALIZERS.register("promotion_seal", () -> new SimpleCraftingRecipeSerializer<>(PromotionSealRecipe::new));

    public PromotionSealRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        EnumSet<com.moonDark.rift.RiftTheme> themes = EnumSet.noneOf(com.moonDark.rift.RiftTheme.class);
        int count = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (!(stack.getItem() instanceof SealShardItem shard) || !themes.add(shard.theme())) return false;
            count++;
        }
        return count == PromotionSealItem.shardsNeeded();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return new ItemStack(Items.PROMOTION_SEAL.get());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= PromotionSealItem.shardsNeeded();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }
}
