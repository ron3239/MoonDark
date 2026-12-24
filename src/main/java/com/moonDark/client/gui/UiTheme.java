package com.moonDark.client.gui;

import com.moonDark.entity.ShadowRole;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Общий вид окон мода (визуальный аудит, раздел 1): палитра, рамки, заголовки, слоты и запись чисел.
 * Новое окно берёт цвета и рамку отсюда, а не задаёт свои.
 */
public final class UiTheme {

    public static final int EDGE = 0xFF0A060E, FRAME = 0xFF7A5A92, FRAME_DARK = 0xFF5A3A78, PANEL = 0xFF2E2238, DEEP = 0xFF1C1424;
    /** Фон панелей поверх мира: сквозь него немного видно. */
    public static final int GLASS = 0xE8100818;
    public static final int TITLE_BAR = 0xFF3C2A4E, ACCENT = 0xFFC9A6FF, HOVER = 0xFFFFE070;
    public static final int TITLE = 0xFFF2E8FF, TEXT = 0xFFE8D8FF, DIM = 0xFF9A90AA;
    public static final int GOOD = 0xFF8CE8A0, WARN = 0xFFFFC860, BAD = 0xFFFF8080;
    public static final int SLOT_EDGE = 0xFF120C18, SLOT = 0xFF3A2C46;

    private UiTheme() {
    }

    /** Непрозрачное окно: тёмный край, фиолетовая рамка со светлыми уголками, фон. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, FRAME);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
        corners(g, x + 1, y + 1, w - 2, h - 2);
    }

    /** Полупрозрачная панель поверх мира (владения, HUD). */
    public static void glass(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, GLASS);
        g.renderOutline(x, y, w, h, FRAME);
        corners(g, x, y, w, h);
    }

    private static void corners(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
            int cx = i == 0 ? x : x + w - 4, cy = j == 0 ? y : y + h - 1, vx = i == 0 ? x : x + w - 1, vy = j == 0 ? y : y + h - 4;
            g.fill(cx, cy, cx + 4, cy + 1, ACCENT);
            g.fill(vx, vy, vx + 1, vy + 4, ACCENT);
        }
    }

    /** Полоса заголовка 12 px: акцент слева, под ней — разделитель. Текст рисует {@link #title}. */
    public static void titleBar(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 12, TITLE_BAR);
        g.fill(x, y, x + 2, y + 12, ACCENT);
        g.fill(x, y + 12, x + w, y + 13, FRAME);
    }

    /** Полоса с жирным заголовком; {@code room} — сколько места справа занято кнопками. */
    public static void title(GuiGraphics g, Font font, Component text, int x, int y, int w, int room) {
        titleBar(g, x, y, w);
        titleText(g, font, text, x, y, w, room);
    }

    public static void titleText(GuiGraphics g, Font font, Component text, int x, int y, int w, int room) {
        String s = "§l" + text.getString();
        int max = w - 8 - room;
        // Не влезает жирным — обычным; и так не влезает — с многоточием
        if (font.width(s) > max) s = text.getString();
        if (font.width(s) > max) s = font.plainSubstrByWidth(s, max - font.width("…")) + "…";
        g.drawString(font, s, x + 6, y + 2, TITLE, false);
    }

    /** Маленький замок 7 × 8: закрыто до следующего уровня. */
    public static void lock(GuiGraphics g, int x, int y) {
        g.renderOutline(x + 1, y, 5, 5, DIM);
        g.fill(x, y + 3, x + 7, y + 8, DIM);
        g.fill(x + 3, y + 5, x + 4, y + 7, DEEP);
    }

    public static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, SLOT_EDGE);
        g.fill(x, y, x + 16, y + 16, SLOT);
    }

    /** Строка не шире {@code max}: длинная сжимается, а не обрезается. */
    public static void fitted(GuiGraphics g, Font font, Component text, int x, int y, int max, int color) {
        float k = Math.min(1, max / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y + Math.round((1 - k) * 4), 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    public static int alpha(int color, float a) {
        return Math.round(Math.max(0, Math.min(1, a)) * 255) << 24 | color & 0xFFFFFF;
    }

    /** Цвет класса воина: рамки, заголовки групп. */
    public static int role(ShadowRole role) {
        return switch (role) {
            case SWORDSMAN -> 0xFFE07070;
            case MAGE -> 0xFF80A8FF;
            case TANK -> 0xFFE0B860;
            case HEALER -> 0xFF80E0A0;
            case CRAFTSMAN -> 0xFFE09858;
            case UNASSIGNED -> 0xFFA898B8;
        };
    }

    public static String roleGlyph(ShadowRole role) {
        return switch (role) {
            case CRAFTSMAN -> "⚒";
            case MAGE -> "✦";
            case TANK -> "⛨";
            case HEALER -> "✚";
            default -> "⚔";
        };
    }

    // ===== Числа: множители — проценты, плоские значения — «+N», знак всегда =====

    public static String number(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-4) return Long.toString(Math.round(v));
        return String.format(Math.abs(v * 10 - Math.rint(v * 10)) < 1e-3 ? "%.1f" : "%.2f", v);
    }

    public static String flat(double v) {
        return (v < 0 ? "−" : "+") + number(Math.abs(v));
    }

    public static String percent(double share) {
        return (share < 0 ? "−" : "+") + number(Math.abs(Math.round(share * 1000) / 10.0)) + "%";
    }

    // ===== Подсказки: группы строк через пустую =====

    /** Разделитель групп: ставится, только если перед ним уже есть строки и он не повторяется. */
    public static void gap(List<Component> lines) {
        if (!lines.isEmpty() && !lines.get(lines.size() - 1).getString().isEmpty()) lines.add(Component.empty());
    }

    /** Перенос по ширине с сохранением пустых строк (сам {@code Font.split} их выбрасывает). */
    public static List<FormattedCharSequence> wrap(Font font, List<Component> lines, int width) {
        List<FormattedCharSequence> out = new ArrayList<>();
        int last = lines.size();
        while (last > 0 && lines.get(last - 1).getString().isEmpty()) last--;
        for (Component line : lines.subList(0, last)) {
            if (line.getString().isEmpty()) out.add(FormattedCharSequence.EMPTY);
            else out.addAll(font.split(line, width));
        }
        return out;
    }
}
