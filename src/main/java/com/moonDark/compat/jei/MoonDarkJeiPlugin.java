package com.moonDark.compat.jei;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.moonDark.MoonDark;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.PylonBlock;
import com.moonDark.block.StorageGateStructure;
import com.moonDark.block.TransmitterStructure;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.ForgeRecipes;
import com.moonDark.domain.Transmutation;
import com.moonDark.item.Items;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Рецепты MoonDark в JEI: ковка Кузни, цены Трансмутатора, многоблочные постройки с объёмной схемой и
 * справки к предметам, которые не крафтятся. Данные — те же классы, по которым работает игра.
 */
@JeiPlugin
public class MoonDarkJeiPlugin implements IModPlugin {

    public record Transmute(Item item, int matter) {
    }

    /** Постройка: блоки вокруг ядра и число каждого. */
    public record Multiblock(String id, ItemStack core, Map<BlockPos, BlockState> blocks, Map<Block, Integer> need) {
    }

    static final RecipeType<ForgeRecipes.Recipe> FORGE = RecipeType.create(MoonDark.MOD_ID, "forge", ForgeRecipes.Recipe.class);
    static final RecipeType<Transmute> TRANSMUTE = RecipeType.create(MoonDark.MOD_ID, "transmute", Transmute.class);
    static final RecipeType<Multiblock> MULTIBLOCK = RecipeType.create(MoonDark.MOD_ID, "multiblock", Multiblock.class);

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new ForgeCategory(gui), new TransmuteCategory(gui), new MultiblockCategory(gui));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(FORGE, ForgeRecipes.all());
        registration.addRecipes(MULTIBLOCK, multiblocks());
        registration.addItemStackInfo(new ItemStack(Items.DARK_MATTER.get()), info("dark_matter"));
        registration.addItemStackInfo(new ItemStack(Items.AURA_CORE.get()), info("aura_core"));
        registration.addItemStackInfo(new ItemStack(Items.VOID_PEARL.get()), info("void_pearl"));
        registration.addItemStackInfo(List.of(new ItemStack(Items.SEAL_SHARD_CASTELLAN.get()), new ItemStack(Items.SEAL_SHARD_ASKADAR.get()),
                new ItemStack(Items.SEAL_SHARD_MALKHOR.get())), info("seal_shard"));
        registration.addItemStackInfo(new ItemStack(ModBlocks.TRANSMITTER_PORT.get()), info("transmitter_port"));
        registration.addItemStackInfo(new ItemStack(ModBlocks.STRUCTURE_CONSTRUCTOR.get()), info("structure_constructor"));
        registration.addItemStackInfo(new ItemStack(ModBlocks.LOOT_CACHE.get()), info("loot_cache"));
        registration.addItemStackInfo(new ItemStack(ModBlocks.SPAWN_POINT.get()), info("spawn_point"));
    }

    private static Component info(String key) {
        return Component.translatable("jei.moon_dark.info." + key);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ModBlocks.TRANSMITTER.get(), MULTIBLOCK);
        registration.addRecipeCatalyst(ModBlocks.STORAGE_GATE.get(), MULTIBLOCK);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiBridge.start(runtime);
    }

    @Override
    public void onRuntimeUnavailable() {
        JeiBridge.stop();
    }

    static List<Transmute> transmutes() {
        List<Transmute> out = new ArrayList<>();
        for (Item item : Transmutation.targets(true)) {
            out.add(new Transmute(item, Transmutation.rate(BuiltInRegistries.ITEM.getKey(item).toString(), true)));
        }
        return out;
    }

    private static List<Multiblock> multiblocks() {
        List<Multiblock> out = new ArrayList<>();
        for (int tier = 2; tier <= 3; tier++) {
            int t = tier;
            out.add(multiblock("altar_" + tier, ModBlocks.TRANSMITTER.get(), TransmitterStructure.parts().stream().filter(p -> p.tier() <= t).toList()));
        }
        out.add(multiblock("storage_gate", ModBlocks.STORAGE_GATE.get(), StorageGateStructure.parts()));
        return out;
    }

    private static Multiblock multiblock(String id, Block core, List<TransmitterStructure.Part> parts) {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Map<Block, Integer> need = new LinkedHashMap<>();
        blocks.put(BlockPos.ZERO, core.defaultBlockState());
        for (TransmitterStructure.Part p : parts) {
            BlockState s = p.block().defaultBlockState();
            if (s.hasProperty(PylonBlock.PART)) s = s.setValue(PylonBlock.PART, p.offset().getY() == 0 ? PylonBlock.Part.BOTTOM : PylonBlock.Part.TOP);
            blocks.put(p.offset(), s);
            need.merge(p.block(), 1, Integer::sum);
        }
        return new Multiblock(id, new ItemStack(core), blocks, need);
    }

    private static Component title(String key) {
        return Component.translatable("jei.moon_dark." + key);
    }

    /** Значок здания владений 64 × 64, уменьшенный до 16. */
    private record BuildingIcon(ResourceLocation texture) implements IDrawable {

        static BuildingIcon of(String name) {
            return new BuildingIcon(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/gui/domain/" + name + ".png"));
        }

        @Override
        public int getWidth() {
            return 16;
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public void draw(GuiGraphics g, int x, int y) {
            g.blit(texture, x, y, 16, 16, 0, 0, 64, 64, 64, 64);
        }
    }

    // ===== Кузня =====

    private static final class ForgeCategory extends AbstractRecipeCategory<ForgeRecipes.Recipe> {

        ForgeCategory(IGuiHelper gui) {
            super(FORGE, BuildingType.FORGE.displayName(), BuildingIcon.of("forge"), 134, 44);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ForgeRecipes.Recipe recipe, IFocusGroup focuses) {
            int x = 1;
            for (var e : recipe.cost().entrySet()) {
                builder.addInputSlot(x, 5).setStandardSlotBackground().addItemStack(e.getKey().icon().copyWithCount(e.getValue()));
                x += 19;
            }
            builder.addOutputSlot(112, 5).setOutputSlotBackground().addItemStack(new ItemStack(recipe.item()));
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, ForgeRecipes.Recipe recipe, IFocusGroup focuses) {
            builder.addRecipeArrow(82, 5);
        }

        @Override
        public void draw(ForgeRecipes.Recipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
            Font font = Minecraft.getInstance().font;
            g.drawString(font, Component.translatable("jei.moon_dark.forge_level", recipe.level()), 1, 32, 0xFF5A3A78, false);
        }
    }

    // ===== Трансмутатор =====

    private static final class TransmuteCategory extends AbstractRecipeCategory<Transmute> {

        TransmuteCategory(IGuiHelper gui) {
            super(TRANSMUTE, BuildingType.TRANSMUTER.displayName(), BuildingIcon.of("transmute"), 110, 28);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Transmute recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 6).setStandardSlotBackground().addItemStack(DomainResource.DARK_MATTER.icon());
            builder.addOutputSlot(88, 6).setOutputSlotBackground().addItemStack(new ItemStack(recipe.item));
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Transmute recipe, IFocusGroup focuses) {
            builder.addRecipeArrow(56, 6);
        }

        @Override
        public void draw(Transmute recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
            g.drawString(Minecraft.getInstance().font, "× " + recipe.matter, 21, 11, 0xFF5A3A78, false);
        }
    }

    // ===== Постройки =====

    private static final class MultiblockCategory extends AbstractRecipeCategory<Multiblock> {

        private static final int W = 150, H = 104;

        MultiblockCategory(IGuiHelper gui) {
            super(MULTIBLOCK, title("multiblock"), gui.createDrawableItemLike(ModBlocks.TRANSMITTER.get()), W, H);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Multiblock recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 14).setStandardSlotBackground().addItemStack(recipe.core);
            int i = 1;
            for (var e : recipe.need.entrySet()) {
                builder.addInputSlot(1 + i / 4 * 19, 14 + i % 4 * 19).setStandardSlotBackground().addItemStack(new ItemStack(e.getKey(), e.getValue()));
                i++;
            }
            builder.addInvisibleIngredients(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT).addItemStack(recipe.core);
        }

        @Override
        public void draw(Multiblock recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
            Minecraft mc = Minecraft.getInstance();
            g.drawString(mc.font, title("multiblock." + recipe.id), 1, 1, 0xFF5A3A78, false);
            // Постройка в объёме медленно поворачивается; под указателем останавливается лицом
            boolean over = mx > 44 && mx < W && my > 10 && my < H;
            float angle = over ? 205 : (System.currentTimeMillis() % 24000) * 360F / 24000F;
            PoseStack pose = g.pose();
            pose.pushPose();
            boolean gate = recipe.id.equals("storage_gate");
            pose.translate(98, gate ? 58 : 60, 150);
            float s = gate ? 13.5F : 14F;
            pose.scale(s, -s, s);
            pose.mulPose(Axis.XP.rotationDegrees(gate ? 15 : 28));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(-0.5, gate ? -2.5 : -0.5, -0.5);
            var buffers = g.bufferSource();
            for (var e : recipe.blocks.entrySet()) {
                pose.pushPose();
                pose.translate(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ());
                mc.getBlockRenderer().renderSingleBlock(e.getValue(), pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                pose.popPose();
            }
            g.flush();
            pose.popPose();
        }
    }
}
