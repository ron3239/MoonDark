package com.moonDark.client.tool;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.BooleanSupplier;

/** Общий вид окон строителя: тёмная панель, плоские кнопки, числовые поля с колесом. */
public final class ToolUi {

    public static final int TEXT = 0xFFE8D8FF, DIM = 0xFF9A90AA;

    private ToolUi() {
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF0A060E);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF7A5A92);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF2E2238);
    }

    public static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF120C18);
        g.fill(x, y, x + 16, y + 16, 0xFF3A2C46);
    }

    /** Плоская кнопка; {@code lit} — подсвечена, когда условие верно (вкладка, флажок). */
    public static class Btn extends Button {

        private final BooleanSupplier lit;

        public Btn(int x, int y, int w, int h, Component text, BooleanSupplier lit, Runnable action) {
            super(x, y, w, h, text, b -> action.run(), DEFAULT_NARRATION);
            this.lit = lit;
        }

        public Btn tip(String key, Object... args) {
            setTooltip(Tooltip.create(Component.translatable(key, args)));
            return this;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean on = lit.getAsBoolean();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            g.fill(x, y, x + w, y + h, !active ? 0xFF1E1826 : on ? 0xFF5A3A90 : isHoveredOrFocused() ? 0xFF4A3468 : 0xFF3A2456);
            g.renderOutline(x, y, w, h, !active ? 0xFF3A3046 : on ? 0xFFC9A6FF : 0xFF7A5A92);
            var font = Minecraft.getInstance().font;
            int tw = font.width(getMessage());
            float k = Math.min(1, (w - 4F) / tw);
            g.pose().pushPose();
            // Только целые пиксели: на половине пикселя у букв пропадает верхний ряд
            g.pose().translate(x + Math.round((w - tw * k) / 2), y + Math.round((h - 8 * k) / 2), 0);
            g.pose().scale(k, k, 1);
            g.drawString(font, getMessage(), 0, 0, active ? 0xFFFFFFFF : 0xFF7A7088, false);
            g.pose().popPose();
        }
    }

    /** Поле целого числа: колесо меняет на 1, с Shift — на 10. */
    public static class IntBox extends EditBox {

        private final int min, max;

        public IntBox(int x, int y, int w, int value, int min, int max, Component name) {
            super(Minecraft.getInstance().font, x, y, w, 16, name);
            this.min = min;
            this.max = max;
            setMaxLength(5);
            setFilter(s -> s.isEmpty() || s.equals("-") && min < 0 || s.matches("-?\\d{1,4}"));
            setValue(Integer.toString(value));
            setTooltip(Tooltip.create(name));
        }

        public int value() {
            try {
                return Mth.clamp(Integer.parseInt(getValue()), min, max);
            } catch (NumberFormatException e) {
                return Mth.clamp(0, min, max);
            }
        }

        public void set(int v) {
            setValue(Integer.toString(Mth.clamp(v, min, max)));
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            if (!isMouseOver(mx, my) || dy == 0) return false;
            set(value() + (dy > 0 ? 1 : -1) * (net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 10 : 1));
            return true;
        }
    }
}
