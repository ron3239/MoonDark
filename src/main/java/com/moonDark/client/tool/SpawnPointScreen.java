package com.moonDark.client.tool;

import com.moonDark.client.gui.UiTheme;
import com.moonDark.client.tool.ToolUi.Btn;
import com.moonDark.client.tool.ToolUi.IntBox;
import com.moonDark.network.ServerboundBlockEditPacket;
import com.moonDark.structure.SpawnPointBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Окно точки моба: кто появится, сколько и чем станет сам блок. Имя ищется и по-русски. */
public class SpawnPointScreen extends Screen {

    private static final int W = 232, H = 148;
    private static List<String> mobs, blocks;

    private final SpawnPointBlockEntity be;
    private String mob, replacement;
    private NameBox mobBox, blockBox;
    private IntBox count;
    private int x, y;
    private boolean converted;

    public SpawnPointScreen(SpawnPointBlockEntity be) {
        super(be.getBlockState().getBlock().getName());
        this.be = be;
        this.mob = be.mob;
        this.replacement = be.replacement;
    }

    private static List<String> mobs() {
        if (mobs == null) {
            mobs = BuiltInRegistries.ENTITY_TYPE.stream()
                    .filter(t -> t.getCategory() != MobCategory.MISC || t == EntityType.IRON_GOLEM || t == EntityType.SNOW_GOLEM || t == EntityType.VILLAGER)
                    .map(t -> BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()).sorted().toList();
        }
        return mobs;
    }

    private static List<String> blocks() {
        if (blocks == null) blocks = BuiltInRegistries.BLOCK.keySet().stream().map(ResourceLocation::toString).sorted().toList();
        return blocks;
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = (height - H) / 2;
        mobBox = addRenderableWidget(new NameBox(x + 8, y + 30, W - 58, mob, Component.translatable("gui.moon_dark.spawn_point.mob"), SpawnPointScreen::mobs,
                n -> BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(n)).map(t -> t.getDescription().getString()).orElse("")));
        mobBox.setResponder(s -> mob = s);
        count = addRenderableWidget(new IntBox(x + W - 44, y + 30, 36, count == null ? be.count : count.value(), 1, SpawnPointBlockEntity.MAX_COUNT,
                Component.translatable("gui.moon_dark.spawn_point.count")));
        blockBox = addRenderableWidget(new NameBox(x + 8, y + 66, W - 34, replacement, Component.translatable("gui.moon_dark.spawn_point.replacement"), SpawnPointScreen::blocks,
                n -> BuiltInRegistries.BLOCK.get(ResourceLocation.parse(n)).getName().getString()));
        blockBox.setResponder(s -> replacement = s);
        addRenderableWidget(new Btn(x + 8, y + H - 24, 106, 17, Component.translatable("gui.done"), () -> true, this::onClose));
        addRenderableWidget(new Btn(x + 118, y + H - 24, 106, 17, Component.translatable("gui.moon_dark.spawn_point.convert"), () -> false, () -> {
            push("convert");
            converted = true;
            onClose();
        }).tip("gui.moon_dark.spawn_point.convert_tip"));
    }

    private void push(String action) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Mob", mob);
        tag.putInt("Count", count.value());
        tag.putString("Replacement", replacement);
        tag.putString("Action", action);
        ServerboundBlockEditPacket.send(be.getBlockPos(), tag);
    }

    @Override
    public void removed() {
        if (!converted) push("");
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        ToolUi.panel(g, x, y, W, H);
        UiTheme.title(g, font, title, x + 2, y + 2, W - 4, 0);
        boolean mobOk = SpawnPointBlockEntity.type(mob) != null;
        var state = SpawnPointBlockEntity.parse(replacement);
        g.drawString(font, Component.translatable("gui.moon_dark.spawn_point.mob"), x + 8, y + 20, mobOk ? ToolUi.DIM : UiTheme.BAD, false);
        g.drawString(font, Component.translatable("gui.moon_dark.spawn_point.replacement"), x + 8, y + 56, state != null ? ToolUi.DIM : UiTheme.BAD, false);
        ToolUi.slot(g, x + W - 24, y + 66);
        if (state != null) g.renderItem(new ItemStack(state.getBlock()), x + W - 24, y + 66);
        int ly = y + 88;
        for (var line : font.split(Component.translatable("gui.moon_dark.spawn_point.hint"), W - 16)) {
            g.drawString(font, line, x + 8, ly, ToolUi.DIM, false);
            ly += 9;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        mobBox.renderList(g, mx, my);
        blockBox.renderList(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return mobBox.clickList(mx, my) || blockBox.clickList(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return mobBox.scrollList(mx, my, dy) || blockBox.scrollList(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
