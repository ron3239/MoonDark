package com.moonDark.client.gui;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Раскладка окна в «пикселях холста» (пиксели текстуры окна), где каждый пиксель холста —
 * целое число пикселей экрана при любом масштабе интерфейса.
 * <p>
 * Раньше окно коллекции масштабировалось дробно в единицах интерфейса: при масштабе 1, 3 и 4
 * пиксели рамки и шрифта выходили разной ширины, текст расползался, окно «ломалось».
 * Здесь размер подбирается по пикселям экрана, шрифт — тоже целым числом пикселей экрана на пиксель
 * шрифта, а всё, что рисуется, привязано к сетке экрана.
 */
public final class PixelLayout {

    private static final int MAX_PIXEL = 12;

    /** Пикселей экрана на пиксель холста. */
    public final int px;
    /** Пикселей экрана на единицу интерфейса. */
    public final double gs;
    private final int originX;
    private final int originY;
    public final int width;
    public final int height;

    private PixelLayout(int px, double gs, int originX, int originY, int width, int height) {
        this.px = px;
        this.gs = gs;
        this.originX = originX;
        this.originY = originY;
        this.width = width;
        this.height = height;
    }

    /** Наибольший целый масштаб, при котором холст помещается в окно игры с отступом. */
    public static PixelLayout fit(int width, int height, int marginPx) {
        Window window = Minecraft.getInstance().getWindow();
        int fbW = window.getWidth();
        int fbH = window.getHeight();
        int px = Math.max(1, Math.min(MAX_PIXEL, Math.min((fbW - 2 * marginPx) / width, (fbH - 2 * marginPx) / height)));
        return new PixelLayout(px, window.getGuiScale(), (fbW - width * px) / 2, (fbH - height * px) / 2, width, height);
    }

    // ===== Координаты =====

    /** Холст → единицы интерфейса (точно на пикселе экрана). */
    public float x(float canvasX) {
        return (float) (Math.round(originX + canvasX * px) / gs);
    }

    public float y(float canvasY) {
        return (float) (Math.round(originY + canvasY * px) / gs);
    }

    public int ix(float canvasX) {
        return (int) Math.round(x(canvasX));
    }

    public int iy(float canvasY) {
        return (int) Math.round(y(canvasY));
    }

    /** Единицы интерфейса → холст (для мыши). */
    public float canvasX(double guiX) {
        return (float) ((guiX * gs - originX) / px);
    }

    public float canvasY(double guiY) {
        return (float) ((guiY * gs - originY) / px);
    }

    public boolean inside(double guiX, double guiY, float x0, float y0, float x1, float y1) {
        float cx = canvasX(guiX);
        float cy = canvasY(guiY);
        return cx >= x0 && cx < x1 && cy >= y0 && cy < y1;
    }

    /** Единиц интерфейса на пиксель холста. */
    public float scale() {
        return (float) (px / gs);
    }

    // ===== Рисование =====

    /** Прямоугольник в пикселях холста — точно по пикселям экрана. */
    public void fill(GuiGraphics graphics, float x0, float y0, float x1, float y1, int color) {
        graphics.pose().pushPose();
        graphics.pose().scale((float) (1 / gs), (float) (1 / gs), 1);
        graphics.fill(Math.round(originX + x0 * px), Math.round(originY + y0 * px),
                Math.round(originX + x1 * px), Math.round(originY + y1 * px), color);
        graphics.pose().popPose();
    }

    /** Рамка толщиной в пиксель холста. */
    public void frame(GuiGraphics graphics, float x0, float y0, float x1, float y1, int color) {
        fill(graphics, x0, y0, x1, y0 + 1, color);
        fill(graphics, x0, y1 - 1, x1, y1, color);
        fill(graphics, x0, y0 + 1, x0 + 1, y1 - 1, color);
        fill(graphics, x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    /** Панель в стиле окна коллекции: тёмный фон, светлая и тёмная рамки. */
    public void panel(GuiGraphics graphics, float x0, float y0, float x1, float y1) {
        fill(graphics, x0, y0, x1, y1, 0xFF0A060E);
        fill(graphics, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF7A5A92);
        fill(graphics, x0 + 2, y0 + 2, x1 - 2, y1 - 2, 0xFF2E2238);
    }

    /** Текстура целиком: пиксель текстуры = пиксель холста. */
    public void blit(GuiGraphics graphics, ResourceLocation texture, int u, int v, int w, int h, int texW, int texH) {
        graphics.pose().pushPose();
        graphics.pose().translate(x(0), y(0), 0);
        graphics.pose().scale(scale(), scale(), 1);
        graphics.blit(texture, 0, 0, u, v, w, h, texW, texH);
        graphics.pose().popPose();
    }

    /** Предмет размером {@code size} пикселей холста. */
    public void item(GuiGraphics graphics, ItemStack stack, float x, float y, float size) {
        graphics.pose().pushPose();
        graphics.pose().translate(x(x), y(y), 0);
        float s = size * scale() / 16F;
        graphics.pose().scale(s, s, 1);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popPose();
    }

    // ===== Текст =====

    /** Пикселей экрана на пиксель шрифта для размера {@code rel} (доля пикселя холста). */
    public int fontPixels(float rel) {
        return Math.max(1, Math.round(px * rel));
    }

    public float textHeight(float rel) {
        return 8F * fontPixels(rel) / px;
    }

    public float textWidth(Font font, String text, float rel) {
        return (float) font.width(text) * fontPixels(rel) / px;
    }

    private void draw(GuiGraphics graphics, Font font, String text, float x, float y, int fontPx, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x(x), y(y), 0);
        float s = (float) (fontPx / gs);
        graphics.pose().scale(s, s, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /**
     * Строка не шире {@code maxWidth} пикселей холста: сначала шрифт уменьшается на целые пиксели
     * экрана (не больше чем на треть), затем — многоточие.
     */
    public void text(GuiGraphics graphics, Font font, String text, float x, float y, float rel, float maxWidth, int color) {
        int fontPx = fontPixels(rel);
        int minPx = Math.max(1, (int) Math.ceil(fontPx * 0.67));
        float maxScreen = maxWidth * px;
        while (fontPx > minPx && font.width(text) * fontPx > maxScreen) fontPx--;
        if (font.width(text) * fontPx > maxScreen) {
            text = font.plainSubstrByWidth(text, (int) (maxScreen / fontPx) - font.width("…")) + "…";
        }
        draw(graphics, font, text, x, y, fontPx, color);
    }

    public void centered(GuiGraphics graphics, Font font, String text, float centerX, float y, float rel, int color) {
        int fontPx = fontPixels(rel);
        float w = (float) font.width(text) * fontPx / px;
        draw(graphics, font, text, Math.round((centerX - w / 2) * px) / (float) px, y, fontPx, color);
    }

    /**
     * Кнопка холста: рамка, фон (подсветка под мышью), подпись по центру.
     *
     * @return мышь над кнопкой
     */
    public boolean button(GuiGraphics graphics, Font font, String label, float x0, float y0, float x1, float y1,
                          double mouseX, double mouseY, boolean active, int textColor) {
        boolean hover = active && inside(mouseX, mouseY, x0, y0, x1, y1);
        fill(graphics, x0, y0, x1, y1, 0xFF0A060E);
        fill(graphics, x0 + 1, y0 + 1, x1 - 1, y1 - 1, hover ? 0xFFB080D8 : active ? 0xFF7A5A92 : 0xFF4A3A55);
        fill(graphics, x0 + 2, y0 + 2, x1 - 2, y1 - 2, hover ? 0xFF4A3260 : 0xFF2E2238);
        float rel = 0.4F;
        int fontPx = fontPixels(rel);
        float maxW = (x1 - x0 - 4) * px;
        while (fontPx > 1 && font.width(label) * fontPx > maxW) fontPx--;
        float w = (float) font.width(label) * fontPx / px;
        float h = 8F * fontPx / px;
        draw(graphics, font, label, Math.round(((x0 + x1) / 2 - w / 2) * px) / (float) px,
                Math.round(((y0 + y1) / 2 - h / 2 + 0.5F / px) * px) / (float) px, fontPx, active ? textColor : 0xFF777777);
        return hover;
    }
}
