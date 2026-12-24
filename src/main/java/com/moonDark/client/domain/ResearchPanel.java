package com.moonDark.client.domain;

import com.moonDark.client.gui.UiTheme;
import com.moonDark.army.WarriorSkill;
import com.moonDark.client.domain.DomainScreen.Hit;
import com.moonDark.domain.Building;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.Scriptorium;
import com.moonDark.entity.ShadowRole;
import com.moonDark.network.ServerboundDomainActionPacket;
import com.moonDark.player.MonarchManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Скрипторий (правки 4): вкладки классов, навыки класса с ценой в Жемчужинах Пустоты и временем при
 * нынешних рабочих. Изучается один навык за раз; ход работы виден сверху и в строке навыка.
 */
final class ResearchPanel {

    private static final int W = 168, ROW = 24;
    private static final ShadowRole[] TABS = {ShadowRole.SWORDSMAN, ShadowRole.MAGE, ShadowRole.TANK, ShadowRole.HEALER, ShadowRole.CRAFTSMAN};

    private final DomainScreen screen;
    private ShadowRole tab = ShadowRole.SWORDSMAN;
    /** Для сценария: где на экране строки навыков. */
    final java.util.Map<String, int[]> rows = new java.util.HashMap<>();

    ResearchPanel(DomainScreen screen) {
        this.screen = screen;
    }

    void render(GuiGraphics g, DomainManager.Plot plot, Building b) {
        Font font = screen.font();
        int x = screen.width - W - 4, y = DomainScreen.BAR_H + 18;
        var stats = MonarchManager.getClientStats(Minecraft.getInstance().player);
        long pearls = plot.storage.get(DomainResource.VOID_PEARL);
        WarriorSkill current = WarriorSkill.byId(b.transmuteTarget);

        List<FormattedCharSequence> state = new ArrayList<>();
        if (current != null) {
            int left = Scriptorium.secondsLeft(b, current);
            state.addAll(font.split(left < 0 ? Component.translatable("research.moon_dark.stopped").withStyle(ChatFormatting.RED)
                    : Component.translatable("research.moon_dark.left", DomainScreen.duration(left), b.workers.size()).withStyle(ChatFormatting.GREEN), W - 12));
        } else {
            state.addAll(font.split(Component.translatable(b.workers.isEmpty() ? "research.moon_dark.need_workers" : "research.moon_dark.pick")
                    .withStyle(b.workers.isEmpty() ? ChatFormatting.RED : ChatFormatting.GRAY), W - 12));
        }
        List<WarriorSkill> skills = new ArrayList<>();
        for (WarriorSkill s : WarriorSkill.values()) if (s.role == tab) skills.add(s);
        skills.sort(java.util.Comparator.comparingInt(s -> s.level));
        int stateH = state.size() * 9 + (current != null ? 18 : 0);
        int h = 20 + stateH + 4 + 20 + 12 + 4 * ROW + 4;
        UiTheme.glass(g, x, y, W, h);
        String have = Long.toString(pearls);
        UiTheme.title(g, font, Component.translatable("research.moon_dark.title"), x + 1, y + 1, W - 2, font.width(have) + 18);
        g.drawString(font, have, x + W - 6 - font.width(have), y + 3, 0xFFFFFFFF);
        screen.renderItemScaled(g, DomainResource.VOID_PEARL.icon(), x + W - 20 - font.width(have), y + 1, 0.75F);

        int sy = y + 20;
        if (current != null) {
            g.drawString(font, font.plainSubstrByWidth(current.title().getString(), W - 30), x + 6, sy + 1, UiTheme.HOVER);
            screen.textButton(g, x + W - 19, sy - 1, x + W - 5, sy + 11, "✕", () -> DomainScreen.send(ServerboundDomainActionPacket.of("research_stop").with("Id", b.id)),
                    List.of(Component.translatable("research.moon_dark.cancel")));
            bar(g, x + 6, sy + 12, W - 12, b.buffer / current.work(), b.workers.isEmpty());
            sy += 18;
        }
        for (FormattedCharSequence line : state) {
            g.drawString(font, line, x + 6, sy, 0xFFFFFFFF);
            sy += 9;
        }

        // Вкладки классов
        int ty = sy + 4, tw = (W - 12) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            ShadowRole role = TABS[i];
            int tx = x + 6 + i * tw;
            boolean on = role == tab, hover = screen.hover(tx, ty, tx + tw - 2, ty + 16);
            g.fill(tx, ty, tx + tw - 2, ty + 16, on ? 0xFF5A3A90 : hover ? 0xFF3A2A50 : UiTheme.DEEP);
            g.renderOutline(tx, ty, tw - 2, 16, on ? UiTheme.HOVER : UiTheme.FRAME_DARK);
            g.drawCenteredString(font, UiTheme.roleGlyph(role), tx + tw / 2 - 1, ty + 4, UiTheme.role(role));
            screen.hits.add(new Hit(tx, ty, tx + tw - 2, ty + 16, () -> tab = role, List.of(role.displayName())));
        }
        long known = skills.stream().filter(stats::knows).count();
        g.drawString(font, tab.displayName().copy().append(" · " + known + "/" + skills.size()), x + 6, ty + 20, 0xFFFFD780);

        int ry = ty + 31;
        for (WarriorSkill skill : skills) {
            boolean learned = stats.knows(skill), busy = skill == current, open = b.level >= skill.level;
            boolean can = !learned && open && current == null && !b.workers.isEmpty() && pearls >= skill.pearls;
            boolean hover = screen.hover(x + 4, ry, x + W - 4, ry + ROW - 2);
            g.fill(x + 4, ry, x + W - 4, ry + ROW - 2, busy ? 0xFF3A2468 : hover && can ? 0xFF583975 : 0xFF1C1430);
            int color = learned ? 0xFF95E8BA : can || busy ? 0xFFFFFFFF : 0xFF8F809E;
            g.drawString(font, skill.title(), x + 8, ry + 3, color);
            if (learned) {
                g.drawString(font, "✓", x + W - 16, ry + 7, color);
            } else if (!open && !busy) {
                UiTheme.lock(g, x + W - 17, ry + 7);
                g.pose().pushPose();
                g.pose().translate(x + 8, ry + 13, 0);
                g.pose().scale(0.8F, 0.8F, 1);
                g.drawString(font, Component.translatable("research.moon_dark.level", skill.level), 0, 0, UiTheme.DIM);
                g.pose().popPose();
            } else {
                double speed = Math.max(1, b.workSpeed());
                String time = "⌚ " + DomainScreen.duration((int) Math.ceil(skill.work() / speed));
                g.pose().pushPose();
                g.pose().translate(x + 8, ry + 13, 0);
                g.pose().scale(0.8F, 0.8F, 1);
                g.drawString(font, time, 0, 0, UiTheme.DIM);
                g.pose().popPose();
                String price = Integer.toString(skill.pearls);
                g.drawString(font, price, x + W - 9 - font.width(price), ry + 7, pearls >= skill.pearls ? 0xFFFFFFFF : UiTheme.BAD);
                screen.renderItemScaled(g, DomainResource.VOID_PEARL.icon(), x + W - 23 - font.width(price), ry + 4, 0.8F);
            }
            List<Component> tip = new ArrayList<>();
            tip.add(skill.title().copy().withStyle(ChatFormatting.GOLD));
            tip.add(Component.translatable("skill.moon_dark." + skill.id + ".desc"));
            UiTheme.gap(tip);
            if (learned) tip.add(Component.translatable("research.moon_dark.known").withStyle(ChatFormatting.GREEN));
            else if (busy) tip.add(Component.translatable("research.moon_dark.busy_this").withStyle(ChatFormatting.LIGHT_PURPLE));
            else if (!open) tip.add(Component.translatable("research.moon_dark.level.tip", skill.level).withStyle(ChatFormatting.RED));
            else {
                tip.add(Component.translatable("research.moon_dark.cost", skill.pearls).withStyle(pearls >= skill.pearls ? ChatFormatting.AQUA : ChatFormatting.RED));
                if (b.workers.isEmpty()) tip.add(Component.translatable("research.moon_dark.worker").withStyle(ChatFormatting.RED));
                else if (current != null) tip.add(Component.translatable("research.moon_dark.busy").withStyle(ChatFormatting.RED));
            }
            rows.put(skill.id, new int[]{x + W / 2, ry + ROW / 2 - 1});
            screen.hits.add(new Hit(x + 4, ry, x + W - 4, ry + ROW - 2, can ? () -> DomainScreen.send(ServerboundDomainActionPacket.of("research")
                    .with("Id", b.id).with("Skill", skill.id)) : DomainScreen.NOTHING, tip));
            ry += ROW;
        }
        screen.hits.add(new Hit(x, y, x + W, y + h, DomainScreen.NOTHING, List.of()));
    }

    private static void bar(GuiGraphics g, int x, int y, int w, double f, boolean stopped) {
        g.fill(x, y, x + w, y + 3, UiTheme.DEEP);
        g.fill(x, y, x + (int) (w * Math.min(1, f)), y + 3, stopped ? 0xFF804050 : 0xFFB080FF);
    }
}
