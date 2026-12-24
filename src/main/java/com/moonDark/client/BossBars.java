package com.moonDark.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.moonDark.MoonDark;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Свои полосы здоровья боссов MoonDark поверх ванильной очереди полос: место каждой выделяет игра, поэтому
 * несколько боссов (и боссы других модов) встают друг под другом, а не друг на друге. Вид — по имени
 * сущности внутри названия полосы. Появляется и гаснет плавно.
 * Картинка — готовый файл {@code textures/gui/hud/boss_bars.png} ({@code tools/gui_art/gen.py}).
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class BossBars {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/gui/hud/boss_bars.png");
    /** Ряд картинки: рамка 216 × 32, под ней заливка 184 × 8 и отметки фаз 7 × 7. Окно заливки в рамке — (16; 14). */
    private static final int W = 216, H = 32, ROW = 48, FILL_W = 184, FILL_H = 8, WIN_X = 16, WIN_Y = 14, PIP = 7;
    /** Полоса с названием занимает по высоте столько вместо ванильных 19. */
    private static final int STEP = 43;
    private static final int FADE_MS = 350;
    /** Сущность → ряд картинки. */
    private static final Map<String, Integer> STYLES = Map.of(
            "komandor_avtomat", 0, "strazh_citadeli", 1, "zvezdny_starejshina", 2, "bezymyanny_ferz", 3);
    private static final int PHASES = 3;

    /** Последний кадр полосы: по нему она гаснет после смерти или ухода босса. */
    private static final class Seen {
        long since, last;
        int style, phase, x, y;
        float progress;
        Component name = Component.empty();
    }

    private static final Map<UUID, Seen> SEEN = new LinkedHashMap<>();
    /** Нижний край занятого в этом кадре места: угасающая полоса не ложится на живую. */
    private static int used;

    private BossBars() {
    }

    /** Имя сущности мода внутри названия (в названии разлома оно вложено: «босс: Командор — фаза 2»). */
    @Nullable
    private static String entity(Component name) {
        if (!(name.getContents() instanceof TranslatableContents t)) return null;
        String prefix = "entity." + MoonDark.MOD_ID + ".";
        if (t.getKey().startsWith(prefix)) return t.getKey().substring(prefix.length());
        for (Object arg : t.getArgs()) {
            String inner = arg instanceof Component c ? entity(c) : null;
            if (inner != null) return inner;
        }
        return null;
    }

    /** Название без номера фазы: фазу показывают отметки. */
    private static Component title(Component name, int[] phase) {
        if (name.getContents() instanceof TranslatableContents t && t.getKey().equals("rift.moon_dark.boss_phase") && t.getArgs().length == 2) {
            phase[0] = t.getArgs()[1] instanceof Number n ? n.intValue() : parse(t.getArgs()[1]);
            if (t.getArgs()[0] instanceof Component inner) return inner;
        }
        return name;
    }

    private static int parse(Object arg) {
        try {
            return Integer.parseInt(arg instanceof Component c ? c.getString() : String.valueOf(arg));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @SubscribeEvent
    public static void onBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent boss = event.getBossEvent();
        String id = entity(boss.getName());
        Integer style = id == null ? null : STYLES.get(id);
        used = event.getY() + 19;
        if (style == null) return;
        event.setCanceled(true);
        event.setIncrement(STEP);
        long now = Util.getMillis();
        Seen s = SEEN.computeIfAbsent(boss.getId(), k -> new Seen());
        if (now - s.last > FADE_MS) s.since = now;
        int[] phase = {0};
        s.name = title(boss.getName(), phase);
        s.phase = phase[0];
        s.style = style;
        s.last = now;
        s.progress = boss.getProgress();
        s.x = event.getX() + 91 - W / 2;
        s.y = event.getY() - 10;
        used = event.getY() - 10 + STEP;
        draw(event.getGuiGraphics(), s, Mth.clamp((now - s.since) / (float) FADE_MS, 0, 1));
    }

    @SubscribeEvent
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.BOSS_OVERLAY)) used = 0;
    }

    /** Полосы, которых в этом кадре уже нет, догорают на своём месте, если его никто не занял. */
    @SubscribeEvent
    public static void onLayer(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.BOSS_OVERLAY) || SEEN.isEmpty()) return;
        long now = Util.getMillis();
        if (Minecraft.getInstance().level == null) SEEN.clear();
        SEEN.values().removeIf(s -> now - s.last > FADE_MS * 2);
        for (Seen s : SEEN.values()) {
            float left = 1 - (now - s.last - 60) / (float) FADE_MS;
            if (now - s.last > 60 && left > 0 && s.y >= used) draw(event.getGuiGraphics(), s, left);
        }
    }

    private static void draw(GuiGraphics g, Seen s, float alpha) {
        if (alpha <= 0.02F) return;
        var font = Minecraft.getInstance().font;
        int v = s.style * ROW;
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(TEXTURE, s.x, s.y, 0, v, W, H, 256, 256);
        int fill = Mth.clamp(Math.round(FILL_W * s.progress), s.progress > 0 ? 1 : 0, FILL_W);
        if (fill > 0) g.blit(TEXTURE, s.x + WIN_X, s.y + WIN_Y, 0, v + H, fill, FILL_H, 256, 256);
        int pips = s.phase > 0 ? PHASES * (PIP + 1) + 3 : 0;
        String name = font.plainSubstrByWidth(s.name.getString(), W - pips);
        int tx = s.x + (W - font.width(name) - pips) / 2, ty = s.y + H - 1;
        for (int i = 0; i < PHASES && pips > 0; i++) {
            g.blit(TEXTURE, tx + font.width(name) + 4 + i * (PIP + 1), ty, i < s.phase ? 188 : 196, v + H, PIP, PIP, 256, 256);
        }
        g.setColor(1, 1, 1, 1);
        if (alpha > 0.1F) g.drawString(font, name, tx, ty, (int) (alpha * 255) << 24 | 0xFFFFFF);
        RenderSystem.disableBlend();
    }
}
