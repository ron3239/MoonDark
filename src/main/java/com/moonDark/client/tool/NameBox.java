package com.moonDark.client.tool;

import com.moonDark.network.ServerboundBlockEditPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Поле имени со списком подсказок под ним: структуры и таблицы добычи присылает сервер, мобы и блоки
 * берутся из реестров. Список рисует и обслуживает окно — он лежит поверх остальных кнопок.
 */
public class NameBox extends EditBox {

    private static final Map<String, List<String>> NAMES = new HashMap<>();
    private static final int ROWS = 7, ROW_H = 11;

    private final Supplier<List<String>> source;
    /** Второй текст строки (русское имя моба), по нему тоже ищется. */
    private final Function<String, String> title;
    private int scroll;
    private String shownFor = "";
    private List<String> found = List.of();
    /** Выбрали из списка — он закрыт, пока текст не изменят. */
    private boolean picked = true;

    public NameBox(int x, int y, int w, String value, Component name, Supplier<List<String>> source, Function<String, String> title) {
        super(Minecraft.getInstance().font, x, y, w, 16, name);
        this.source = source;
        this.title = title;
        setMaxLength(128);
        setHint(name.copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        setValue(value);
        moveCursorToStart(false);
    }

    public static void accept(String kind, List<String> names) {
        NAMES.put(kind, names);
    }

    public static List<String> names(String kind) {
        return NAMES.getOrDefault(kind, List.of());
    }

    public static void request(BlockPos pos, String kind) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Names", kind);
        ServerboundBlockEditPacket.send(pos, tag);
    }

    private boolean open() {
        return isFocused() && !picked && !found.isEmpty();
    }

    private void refresh() {
        String q = getValue().trim().toLowerCase(java.util.Locale.ROOT);
        String key = q + "#" + source.get().size();
        if (key.equals(shownFor)) return;
        shownFor = key;
        scroll = 0;
        found = source.get().stream().filter(n -> n.contains(q) || title.apply(n).toLowerCase(java.util.Locale.ROOT).contains(q)).limit(300).toList();
        if (found.size() == 1 && found.getFirst().equals(q)) found = List.of();
    }

    /** Поверх всех кнопок окна. */
    public void renderList(GuiGraphics g, int mx, int my) {
        refresh();
        if (!open()) return;
        var font = Minecraft.getInstance().font;
        int rows = Math.min(ROWS, found.size()), x = getX(), y = getY() + getHeight() + 1;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x, y, x + getWidth(), y + rows * ROW_H + 2, 0xFF7A5A92);
        g.fill(x + 1, y, x + getWidth() - 1, y + rows * ROW_H + 1, 0xFF140C1C);
        for (int i = 0; i < rows; i++) {
            String n = found.get(i + scroll), t = title.apply(n);
            int ry = y + 1 + i * ROW_H;
            if (row(mx, my) == i) g.fill(x + 1, ry, x + getWidth() - 1, ry + ROW_H, 0xFF4A3468);
            int tw = t.isEmpty() ? 0 : Math.min(font.width(t), getWidth() / 2 - 6);
            g.drawString(font, font.plainSubstrByWidth(n, getWidth() - tw - 12), x + 4, ry + 1, ToolUi.TEXT, false);
            if (tw > 0) g.drawString(font, font.plainSubstrByWidth(t, tw), x + getWidth() - 4 - tw, ry + 1, ToolUi.DIM, false);
        }
        g.pose().popPose();
    }

    private int row(double mx, double my) {
        if (!open() || mx < getX() || mx >= getX() + getWidth()) return -1;
        int i = (int) Math.floor((my - getY() - getHeight() - 2) / ROW_H);
        return i >= 0 && i < Math.min(ROWS, found.size()) ? i : -1;
    }

    /** Щелчок по списку; окно спрашивает раньше остальных кнопок. */
    public boolean clickList(double mx, double my) {
        int i = row(mx, my);
        if (i < 0) return false;
        pick(found.get(i + scroll));
        return true;
    }

    private void pick(String name) {
        setValue(name);
        picked = true;
    }

    public boolean scrollList(double mx, double my, double dy) {
        if (row(mx, my) < 0) return false;
        scroll = Math.max(0, Math.min(found.size() - Math.min(ROWS, found.size()), scroll - (int) Math.signum(dy) * 2));
        return true;
    }

    @Override
    public void onClick(double mx, double my) {
        super.onClick(mx, my);
        picked = false;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        boolean ok = super.charTyped(c, modifiers);
        if (ok) picked = false;
        return ok;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (open() && (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ENTER)) {
            pick(found.get(scroll));
            return true;
        }
        if (open() && key == GLFW.GLFW_KEY_ESCAPE) {
            picked = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) picked = false;
        return super.keyPressed(key, scan, modifiers);
    }
}
