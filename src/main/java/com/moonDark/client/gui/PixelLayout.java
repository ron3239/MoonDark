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

    /** Окно занимает не больше этой доли ширины экрана… */
    private static final double MAX_WIDTH_SHARE = 0.5;
    /** …и этой доли высоты. */
    private static final double MAX_HEIGHT_SHARE = 0.82;

    /**
     * Целый масштаб по размеру экрана: окно занимает около половины ширины при любом масштабе
     * интерфейса. Раньше окно растягивалось на весь экран (а до того — по масштабу интерфейса:
     * на мониторе 2K при масштабе 2 оно было огромным, при 1 — в самый раз, правки 4).
     */
    public static PixelLayout fit(int width, int height, int marginPx) {
        return fit(width, height, marginPx, MAX_WIDTH_SHARE);
    }

    /** То же, но окно может занять долю ширины {@code widthShare} (широкие окна — чтобы текст не мельчал). */
    public static PixelLayout fit(int width, int height, int marginPx, double widthShare) {
        Window window = Minecraft.getInstance().getWindow();
        int fbW = window.getWidth();
        int fbH = window.getHeight();
        int byShare = (int) Math.min(fbW * widthShare / width, fbH * MAX_HEIGHT_SHARE / height);
        int byScreen = Math.min((fbW - 2 * marginPx) / width, (fbH - 2 * marginPx) / height);
        int px = Math.max(1, Math.min(MAX_PIXEL, Math.min(Math.max(byShare, 2), byScreen)));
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
        fill(graphics, x0, y0, x1, y1, UiTheme.EDGE);
        fill(graphics, x0 + 1, y0 + 1, x1 - 1, y1 - 1, UiTheme.FRAME);
        fill(graphics, x0 + 2, y0 + 2, x1 - 2, y1 - 2, UiTheme.PANEL);
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
            float cx = i == 0 ? x0 + 1 : x1 - 5, cy = j == 0 ? y0 + 1 : y1 - 2, vx = i == 0 ? x0 + 1 : x1 - 2, vy = j == 0 ? y0 + 1 : y1 - 5;
            fill(graphics, cx, cy, cx + 4, cy + 1, UiTheme.ACCENT);
            fill(graphics, vx, vy, vx + 1, vy + 4, UiTheme.ACCENT);
        }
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

    private static final ResourceLocation BUTTON = ResourceLocation.fromNamespaceAndPath("moon_dark", "textures/gui/button.png");
    private static final ResourceLocation BUTTON_FOCUS = ResourceLocation.fromNamespaceAndPath("moon_dark", "textures/gui/button_focus.png");
    private static final int BUTTON_TEX_W = 32, BUTTON_TEX_H = 19, BUTTON_CORNER = 5;

    /**
     * Кнопка по шаблону {@code textures/gui/button.png} (скруглённая рамка, тёмный фон; под мышью —
     * {@code button_focus.png} с голубыми уголками). Шаблон растягивается по девяти частям:
     * углы не искажаются, пиксель шаблона — целое число пикселей экрана.
     *
     * @return мышь над кнопкой
     */
    public boolean button(GuiGraphics graphics, Font font, String label, float x0, float y0, float x1, float y1,
                          double mouseX, double mouseY, boolean active, int textColor) {
        boolean hover = active && inside(mouseX, mouseY, x0, y0, x1, y1);
        int sx0 = Math.round(originX + x0 * px), sy0 = Math.round(originY + y0 * px);
        int sx1 = Math.round(originX + x1 * px), sy1 = Math.round(originY + y1 * px);
        int t = Math.max(1, Math.min(px / 2, (sy1 - sy0) / (2 * BUTTON_CORNER))); // пикселей экрана на пиксель шаблона
        graphics.pose().pushPose();
        graphics.pose().scale((float) (1 / gs), (float) (1 / gs), 1);
        if (!active) graphics.setColor(0.6F, 0.6F, 0.6F, 1F);
        nineSlice(graphics, hover ? BUTTON_FOCUS : BUTTON, sx0, sy0, sx1 - sx0, sy1 - sy0, t);
        graphics.setColor(1F, 1F, 1F, 1F);
        graphics.pose().popPose();

        float rel = 0.4F;
        int fontPx = fontPixels(rel);
        float maxW = (x1 - x0 - 4) * px;
        while (fontPx > 1 && font.width(label) * fontPx > maxW) fontPx--;
        float w = (float) font.width(label) * fontPx / px;
        float h = 8F * fontPx / px;
        draw(graphics, font, label, Math.round(((x0 + x1) / 2 - w / 2) * px) / (float) px,
                Math.round(((y0 + y1) / 2 - h / 2 + 0.5F / px) * px) / (float) px, fontPx,
                !active ? 0xFF777777 : hover ? 0xFFFFFFFF : textColor);
        return hover;
    }

    /** Кнопка необратимого действия: та же, но рамка и фон красные. */
    public boolean dangerButton(GuiGraphics graphics, Font font, String label, float x0, float y0, float x1, float y1,
                                double mouseX, double mouseY, boolean active) {
        boolean hover = button(graphics, font, label, x0, y0, x1, y1, mouseX, mouseY, active, 0xFFFF9090);
        if (!active) return hover;
        int c = hover ? 0xFFFF7070 : 0xFFC04050;
        fill(graphics, x0 + 1, y0, x1 - 1, y0 + 0.5F, c);
        fill(graphics, x0 + 1, y1 - 0.5F, x1 - 1, y1, c);
        fill(graphics, x0, y0 + 1, x0 + 0.5F, y1 - 1, c);
        fill(graphics, x1 - 0.5F, y0 + 1, x1, y1 - 1, c);
        fill(graphics, x0 + 1, y0 + 0.5F, x1 - 1, y1 - 0.5F, 0x28FF3040);
        return hover;
    }

    /** Девять частей шаблона кнопки в пикселях экрана; {@code t} — пикселей экрана на пиксель шаблона. */
    private static void nineSlice(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int t) {
        int c = BUTTON_CORNER, cs = c * t;
        int midW = Math.max(0, w - 2 * cs), midH = Math.max(0, h - 2 * cs);
        int tw = BUTTON_TEX_W, th = BUTTON_TEX_H, tmw = tw - 2 * c, tmh = th - 2 * c;
        // углы
        g.blit(tex, x, y, cs, cs, 0, 0, c, c, tw, th);
        g.blit(tex, x + w - cs, y, cs, cs, tw - c, 0, c, c, tw, th);
        g.blit(tex, x, y + h - cs, cs, cs, 0, th - c, c, c, tw, th);
        g.blit(tex, x + w - cs, y + h - cs, cs, cs, tw - c, th - c, c, c, tw, th);
        // края и середина
        g.blit(tex, x + cs, y, midW, cs, c, 0, tmw, c, tw, th);
        g.blit(tex, x + cs, y + h - cs, midW, cs, c, th - c, tmw, c, tw, th);
        g.blit(tex, x, y + cs, cs, midH, 0, c, c, tmh, tw, th);
        g.blit(tex, x + w - cs, y + cs, cs, midH, tw - c, c, c, tmh, tw, th);
        g.blit(tex, x + cs, y + cs, midW, midH, c, c, tmw, tmh, tw, th);
    }
}
