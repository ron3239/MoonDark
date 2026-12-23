package com.moonDark.compat.jei;

import com.mojang.blaze3d.platform.InputConstants;
import com.moonDark.MoonDark;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Связь наших окон с JEI (обязательная зависимость с правок 4). Окна владений — не контейнеры, JEI
 * сам не видит предметов под указателем, поэтому клавиши «рецепт» и «применение» передаются отсюда.
 */
public final class JeiBridge {

    @Nullable
    private static IJeiRuntime runtime;
    /** Показанные цены Трансмутатора: при новых их прячут и добавляют заново. */
    private static List<MoonDarkJeiPlugin.Transmute> shown = List.of();

    private JeiBridge() {
    }

    static void start(IJeiRuntime started) {
        runtime = started;
        shown = List.of();
        refreshRates();
    }

    static void stop() {
        runtime = null;
        shown = List.of();
    }

    /** Нажата клавиша JEI над предметом нашего окна. @return true — открыто окно рецептов */
    public static boolean key(ItemStack stack, int key, int scan) {
        if (runtime == null || stack.isEmpty()) return false;
        InputConstants.Key input = InputConstants.getKey(key, scan);
        var keys = runtime.getKeyMappings();
        if (keys.getShowRecipe().isActiveAndMatches(input)) return show(stack, RecipeIngredientRole.OUTPUT);
        if (keys.getShowUses().isActiveAndMatches(input)) return show(stack, RecipeIngredientRole.INPUT);
        return false;
    }

    /** Открыть рецепты предмета или, при {@code uses}, где он применяется. */
    public static boolean open(ItemStack stack, boolean uses) {
        return runtime != null && show(stack, uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT);
    }

    /** Открыть страницы нашего вида рецептов: {@code forge}, {@code transmute} или {@code multiblock}. */
    public static boolean openCategory(String path) {
        if (runtime == null) return false;
        for (var type : List.of(MoonDarkJeiPlugin.FORGE, MoonDarkJeiPlugin.TRANSMUTE, MoonDarkJeiPlugin.MULTIBLOCK)) {
            if (!type.getUid().getPath().equals(path)) continue;
            runtime.getRecipesGui().showTypes(List.of(type));
            return true;
        }
        return false;
    }

    private static boolean show(ItemStack stack, RecipeIngredientRole role) {
        IFocusFactory focus = runtime.getJeiHelpers().getFocusFactory();
        runtime.getRecipesGui().show(focus.createFocus(role, VanillaTypes.ITEM_STACK, stack.copyWithCount(1)));
        return true;
    }

    /** Пришли цены Трансмутатора с сервера (вход в мир, /reload). */
    public static void refreshRates() {
        if (runtime == null) return;
        List<MoonDarkJeiPlugin.Transmute> next = MoonDarkJeiPlugin.transmutes();
        if (next.equals(shown)) return;
        try {
            if (!shown.isEmpty()) runtime.getRecipeManager().hideRecipes(MoonDarkJeiPlugin.TRANSMUTE, shown);
            if (!next.isEmpty()) runtime.getRecipeManager().addRecipes(MoonDarkJeiPlugin.TRANSMUTE, next);
            shown = next;
        } catch (RuntimeException e) {
            MoonDark.LOGGER.error("[JEI] Цены Трансмутатора не обновлены", e);
        }
    }
}
