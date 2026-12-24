package com.moonDark.client.gui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.moonDark.army.ArmyOrder;
import com.moonDark.bind.KeyBindings;
import com.moonDark.entity.ShadowRole;
import com.moonDark.network.ServerboundArmyOrderPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Колесо приказов армии (геймкарта, раздел 5, «Управление воинами»): четыре сектора со значками,
 * в центре — класс воинов, которому уйдёт приказ.
 * <p>
 * Открывается, пока удерживается клавиша (по умолчанию V). Направление мыши от центра
 * выбирает приказ, колесо мыши — класс воинов. Отпустили клавишу — приказ отправлен.
 */
public class ArmyRadialScreen extends Screen {

    /** Приказы по направлениям: вверх, вправо, вниз, влево. */
    private static final ArmyOrder[] ORDERS = {ArmyOrder.FOLLOW, ArmyOrder.ATTACK, ArmyOrder.HOLD, ArmyOrder.GATHER};
    private static final Item[] ICONS = {Items.LEAD, Items.IRON_SWORD, Items.SHIELD, Items.BELL};
    private static final int DEAD_ZONE = 18;
    /** Радиусы колеса: на низком экране меньше, чтобы не закрывать здоровье и броню. */
    private int inner = 34, outer = 98;
    /** Половина зазора между секторами, в пикселях на любом радиусе. */
    private static final float GAP = 1.5F;

    /** -1 — все классы, иначе индекс в {@link ShadowRole#values()}. */
    private static int filter = -1;
    /** Последний отправленный приказ: отмечен точкой у центра. */
    private static int last = -1;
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
        int cx = width / 2, cy = height / 2;
        outer = Math.max(70, Math.min(98, cy - 50));
        boolean small = outer < 90;
        inner = small ? 26 : 34;
        cy -= Mth.clamp(cy + outer - (height - 62), 0, 12); // не закрывать сердца и броню
        int middle = (inner + outer) / 2 + 1;
        double dx = mouseX - cx, dy = mouseY - cy;
        // Мышь открывает колесо в середине экрана: пока она там, приказ не выбран
        boolean rest = Math.hypot(dx, dy) < DEAD_ZONE || Math.hypot(dx, mouseY - height / 2.0) < DEAD_ZONE;
        selected = rest ? -1 : sector(dx, dy);

        for (int i = 0; i < ORDERS.length; i++) {
            boolean active = i == selected;
            float out = active ? outer + 5 : outer;
            float mid = (float) (-Math.PI / 2 + i * Math.PI / 2);
            ring(g, cx, cy, inner, out, mid, active ? 0xE0643096 : 0xC0140C1E, active ? 0xE0401C68 : 0xC0201430);
            ring(g, cx, cy, out - 2, out, mid, active ? UiTheme.ACCENT : UiTheme.FRAME, active ? UiTheme.ACCENT : UiTheme.FRAME);
            ring(g, cx, cy, inner, inner + 1.5F, mid, active ? UiTheme.ACCENT : UiTheme.FRAME_DARK, active ? UiTheme.ACCENT : UiTheme.FRAME_DARK);
        }
        g.flush();
        for (int i = 0; i < ORDERS.length; i++) {
            boolean active = i == selected;
            double a = -Math.PI / 2 + i * Math.PI / 2;
            int x = cx + (int) Math.round(Math.cos(a) * middle), y = cy + (int) Math.round(Math.sin(a) * middle);
            float s = small ? active ? 1.2F : 1 : active ? 1.5F : 1.2F;
            g.pose().pushPose();
            g.pose().translate(x - 8 * s, y - 8 * s - 8, 0);
            g.pose().scale(s, s, 1);
            g.renderItem(new ItemStack(ICONS[i]), 0, 0);
            g.pose().popPose();
            label(g, Component.translatable("army_order.moon_dark." + ORDERS[i].id()), x, y + (small ? 3 : 7), small ? outer - inner - 4 : 58, small ? 0.8F : 1, active ? 0xFFFFFFFF : 0xFFCFC4E0);
            if (i == last) {
                int px = cx + (int) Math.round(Math.cos(a) * (inner + 6)), py = cy + (int) Math.round(Math.sin(a) * (inner + 6));
                g.fill(px - 1, py - 1, px + 2, py + 2, UiTheme.HOVER);
            }
        }

        // Центр: кому приказ
        for (int i = 0; i < 4; i++) ring(g, cx, cy, 0, inner - 4, (float) (i * Math.PI / 2), 0xD0100818, 0xD0100818);
        g.flush();
        ShadowRole role = filter < 0 ? null : ShadowRole.values()[filter];
        int color = role == null ? UiTheme.ACCENT : UiTheme.role(role);
        for (int i = 0; i < 4; i++) ring(g, cx, cy, inner - 5.5F, inner - 4, (float) (i * Math.PI / 2), color, color);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy - inner * 0.4F, 0);
        g.pose().scale(1.5F, 1.5F, 1);
        g.drawCenteredString(font, role == null ? "✦" : UiTheme.roleGlyph(role), 0, 0, color);
        g.pose().popPose();
        label(g, role == null ? Component.translatable("gui.moon_dark.radial.all") : role.displayName(), cx, cy + 2, inner * 2 - 16, 1, 0xFFE8D8FF);
        g.drawCenteredString(font, Component.translatable("gui.moon_dark.radial.filter"), cx, cy - outer - 20, UiTheme.DIM); // над меню: внизу HUD
    }

    /** Подпись не шире {@code max}: длинная — в две строки по словам, иначе мельче. */
    private void label(GuiGraphics g, Component text, int x, int y, int max, float scale, int color) {
        int wrap = (int) (max / scale), w = 0;
        for (String word : text.getString().split(" ")) wrap = Math.max(wrap, font.width(word)); // слово не рвать
        var lines = font.split(text, wrap);
        for (var line : lines) w = Math.max(w, font.width(line));
        float k = Math.min(scale, max / (float) Math.max(1, w));
        for (var line : lines) {
            g.pose().pushPose();
            g.pose().translate(x - font.width(line) * k / 2, y, 0);
            g.pose().scale(k, k, 1);
            g.drawString(font, line, 0, 0, color);
            g.pose().popPose();
            y += Math.round(9 * scale);
        }
    }

    /** Четверть кольца вокруг направления {@code mid}; цвет переходит от внутреннего края к внешнему. */
    private static void ring(GuiGraphics g, int cx, int cy, float r0, float r1, float mid, int in, int out) {
        VertexConsumer v = g.bufferSource().getBuffer(RenderType.gui());
        var m = g.pose().last().pose();
        int steps = 24;
        float half = (float) (Math.PI / 4), g0 = r0 < 1 ? 0 : GAP / r0, g1 = r0 < 1 ? 0 : GAP / r1;
        for (int i = 0; i < steps; i++) {
            float t0 = -1 + 2F * i / steps, t1 = -1 + 2F * (i + 1) / steps;
            float ai0 = mid + t0 * (half - g0), ai1 = mid + t1 * (half - g0), ao0 = mid + t0 * (half - g1), ao1 = mid + t1 * (half - g1);
            v.addVertex(m, cx + Mth.cos(ao0) * r1, cy + Mth.sin(ao0) * r1, 0).setColor(out);
            v.addVertex(m, cx + Mth.cos(ai0) * r0, cy + Mth.sin(ai0) * r0, 0).setColor(in);
            v.addVertex(m, cx + Mth.cos(ai1) * r0, cy + Mth.sin(ai1) * r0, 0).setColor(in);
            v.addVertex(m, cx + Mth.cos(ao1) * r1, cy + Mth.sin(ao1) * r1, 0).setColor(out);
        }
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
            last = selected;
        }
        onClose();
    }
}
