package com.moonDark.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.moonDark.MoonDark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class CustomButton extends Button {

    // ===== ТЕКСТУРЫ =====
    private static final ResourceLocation TEXTURE_NORMAL =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/button.png");

    private static final ResourceLocation TEXTURE_HOVER =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/button_focus.png");

    private static final ResourceLocation TEXTURE_DISABLED =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/button.png");

    // ===== ПАРАМЕТРЫ =====
    private final int textureWidth;
    private final int textureHeight;
    private final int sliceSize;

    private ResourceLocation currentTexture;
    /** Масштаб подписи: у крупных окон текст растёт вместе с кнопкой. */
    private float textScale = 1.0F;

    public CustomButton(int x, int y, int width, int height, Component message, OnPress onPress) {
        this(x, y, width, height, message, onPress, null);
    }

    public CustomButton(int x, int y, int width, int height, Component message,
                        OnPress onPress, @Nullable Tooltip tooltip) {
        this(x, y, width, height, message, onPress, tooltip, 64, 64, 0);
    }

    public CustomButton(int x, int y, int width, int height, Component message,
                        OnPress onPress, @Nullable Tooltip tooltip,
                        int textureWidth, int textureHeight, int sliceSize) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);

        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.sliceSize = sliceSize;
        this.currentTexture = TEXTURE_NORMAL;

        if (tooltip != null) {
            this.setTooltip(tooltip);
        }
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {

        boolean isMouseHover = this.active && this.isMouseOver(mouseX,mouseY);
        // ===== 1. ВЫБОР ТЕКСТУРЫ =====
        if (!this.active) {
            currentTexture = TEXTURE_DISABLED;
        } else if (isMouseHover) {
            currentTexture = TEXTURE_HOVER;
        } else {
            currentTexture = TEXTURE_NORMAL;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // ===== 2. РЕНДЕР ФОНА =====
        if (sliceSize > 0) {
            // NineSliced (Оставляем твой рабочий вариант)
            graphics.blit(
                    currentTexture,
                    getX(), getY(),
                    getWidth(), getHeight(),
                    sliceSize, sliceSize,
                    sliceSize, sliceSize,
                    textureWidth, textureHeight
            );
        } else {
            // ИСПРАВЛЕНО: Этот метод blit принудительно растягивает текстуру 32x19 на экранную область getWidth() x getHeight()
            graphics.blit(
                    currentTexture,
                    getX(), getY(),                   // Координаты на экране
                    getWidth(), getHeight(),          // Размеры виджета на экране (например, 100х30)
                    0.0F, 0.0F,                       // Начало координат U V в файле
                    textureWidth, textureHeight,      // Ширина и высота считываемой области из файла (32х19)
                    textureWidth, textureHeight       // Полные физические размеры файла PNG (32х19)
            );
        }

        RenderSystem.disableBlend();

        // ===== 3. РЕНДЕР ТЕКСТА =====
        Font font = Minecraft.getInstance().font;
        int textColor = this.active ? 0xFFFFFF : 0x888888;

        // Подпись не шире кнопки
        float scale = Math.min(textScale, (getWidth() - 4) / (float) Math.max(1, font.width(this.getMessage())));
        graphics.pose().pushPose();
        graphics.pose().translate(getX() + (getWidth() - font.width(this.getMessage()) * scale) / 2,
                getY() + (getHeight() - 8 * scale) / 2, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, this.getMessage(), 0, 0, textColor, false);
        graphics.pose().popPose();
    }

    public void setTextScale(float textScale) {
        this.textScale = textScale;
    }

    public static CustomBuilder customBuilder(Component message, OnPress onPress) {
        return new CustomBuilder(message, onPress);
    }

    public static class CustomBuilder {
        private int x = 0;
        private int y = 0;
        private int width = 100;
        private int height = 30;
        private final Component message;
        private final OnPress onPress;
        private Tooltip tooltip = null;
        private int textureWidth = 32;
        private int textureHeight = 19;
        private int sliceSize = 0;

        public CustomBuilder(Component message, OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public CustomBuilder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public CustomBuilder size(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }

        public CustomBuilder bounds(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        public CustomBuilder tooltip(Tooltip tooltip) {
            this.tooltip = tooltip;
            return this;
        }

        public CustomBuilder textureSize(int width, int height) {
            this.textureWidth = width;
            this.textureHeight = height;
            return this;
        }

        public CustomBuilder slice(int size) {
            this.sliceSize = size;
            return this;
        }

        public CustomBuilder nineSliced(int sliceSize) {
            this.sliceSize = sliceSize;
            return this;
        }

        public CustomButton build() {
            return new CustomButton(
                    x, y, width, height,
                    message, onPress, tooltip,
                    textureWidth, textureHeight, sliceSize
            );
        }
    }
}