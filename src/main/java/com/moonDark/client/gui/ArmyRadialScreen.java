package com.moonDark.client.gui;

import com.moonDark.army.ArmyOrder;
import com.moonDark.bind.KeyBindings;
import com.moonDark.entity.ShadowRole;
import com.moonDark.network.ServerboundArmyOrderPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Радиальное меню приказов армии (геймкарта, раздел 5, «Управление воинами»).
 * <p>
 * Открывается, пока удерживается клавиша (по умолчанию V). Направление мыши от центра
 * выбирает приказ, колесо мыши — класс воинов. Отпустили клавишу — приказ отправлен.
 */
public class ArmyRadialScreen extends Screen {

    /** Приказы по направлениям: вверх, вправо, вниз, влево. */
    private static final ArmyOrder[] ORDERS = {ArmyOrder.FOLLOW, ArmyOrder.ATTACK, ArmyOrder.HOLD, ArmyOrder.GATHER};
    private static final int BUTTON_HALF_H = 11;
    private static final int CENTER_HALF_H = 10;
    private static final int GAP = 12;
    private static final int DEAD_ZONE = 18;

    /** -1 — все классы, иначе индекс в {@link ShadowRole#values()}. */
    private static int filter = -1;
    private int selected = -1;

    public ArmyRadialScreen() {
        super(Component.translatable("key.moon_dark.army_menu"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = width / 2;
        int cy = height / 2;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        selected = Math.hypot(dx, dy) < DEAD_ZONE ? -1 : sector(dx, dy);

        // Раскладка от ширины подписей: кнопки одного размера, между ними и центром — зазор GAP
        Component[] labels = new Component[ORDERS.length];
        int buttonW = 0;
        for (int i = 0; i < ORDERS.length; i++) {
            labels[i] = Component.translatable("army_order.moon_dark." + ORDERS[i].id());
            buttonW = Math.max(buttonW, font.width(labels[i]) + 16);
        }
        Component filterName = filter < 0 ? Component.translatable("gui.moon_dark.radial.all")
                : ShadowRole.values()[filter].displayName();
        int centerHalfW = Math.max(44, font.width(filterName) / 2 + 8);
        int sideOffset = centerHalfW + GAP + buttonW / 2;   // левая и правая кнопки
        int vertOffset = CENTER_HALF_H + GAP + BUTTON_HALF_H; // верхняя и нижняя
        int[] off = {0, -vertOffset, sideOffset, 0, 0, vertOffset, -sideOffset, 0};

        for (int i = 0; i < ORDERS.length; i++) {
            int x = cx + off[i * 2];
            int y = cy + off[i * 2 + 1];
            boolean active = i == selected;
            g.fill(x - buttonW / 2, y - BUTTON_HALF_H, x + buttonW / 2, y + BUTTON_HALF_H, active ? 0xE0602090 : 0xB0101018);
            g.renderOutline(x - buttonW / 2, y - BUTTON_HALF_H, buttonW, BUTTON_HALF_H * 2, active ? 0xFFD8A8FF : 0xFF5A3A78);
            g.drawCenteredString(font, labels[i], x, y - 4, active ? 0xFFFFFFFF : 0xFFCFC4E0);
        }

        g.fill(cx - centerHalfW, cy - CENTER_HALF_H, cx + centerHalfW, cy + CENTER_HALF_H, 0xC0000000);
        g.drawCenteredString(font, filterName, cx, cy - 4, 0xFFE8D8FF);
        g.drawCenteredString(font, Component.translatable("gui.moon_dark.radial.filter"),
                cx, cy - vertOffset - BUTTON_HALF_H - 14, 0xFF9A90AA); // над меню: внизу HUD
    }

    /** Сектор по направлению: 0 вверх, 1 вправо, 2 вниз, 3 влево. */
    private static int sector(double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? 1 : 3;
        return dy > 0 ? 2 : 0;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int n = ShadowRole.values().length;
        filter += scrollY > 0 ? 1 : -1;
        if (filter >= n) filter = -1;
        if (filter < -1) filter = n - 1;
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        sendAndClose();
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (KeyBindings.ARMY_MENU.matches(keyCode, scanCode)) {
            sendAndClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    private void sendAndClose() {
        if (selected >= 0) {
            String role = filter < 0 ? "" : ShadowRole.values()[filter].id();
            PacketDistributor.sendToServer(new ServerboundArmyOrderPacket(ORDERS[selected].id(), role));
        }
        onClose();
    }
}
