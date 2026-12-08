package com.moonDark.client.gui;

import com.moonDark.network.ServerboundPlayerTreePacket;
import com.moonDark.player.MonarchStats;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Развитие Монарха (правки 8: дерево с ветвями и развилками).
 * Слева — игрок (смотрит на курсор), уровень, очки и текущие характеристики: подпись слева, значение
 * справа, прибавка дерева — в подсказке строки. Справа — дерево: узлы-значки на сетке, ветви соединены
 * линиями «коленом» цветом ствола; под узлом — вложено/всего. Названия, описания и условия — во
 * всплывающей подсказке, поэтому текст не выходит за границы узлов на любом масштабе интерфейса.
 * ЛКМ — вложить ранг, Shift+ЛКМ — до пяти. Вложение проверяет сервер.
 */
public class PlayerTreeScreen extends Screen {

    private static final int W = 288;
    private static final int H = 150;
    /** Окно шире прочих: та же крупность пикселя на 1920 и 2560, что у окна коллекции. */
    private static final double WIDTH_SHARE = 0.6;

    private static final float INFO_X = 6, INFO_W = 76;
    private static final float TREE_X = 90, TREE_Y = 20, COL_STEP = 24, ROW_STEP = 16, NODE = 12;
    private static final float BTN_Y = H - 14, BTN_H = 10;

    private static final float TITLE_TEXT = 0.5F;
    private static final float BODY_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.33F;
    private static final float INFO_TEXT = 0.42F;

    private static final int COLOR_MAXED = 0xFFE0B040;
    private static final int COLOR_AVAILABLE = 0xFFC080FF;
    private static final int COLOR_OPEN = 0xFF7A5A92;
    private static final int COLOR_LOCKED = 0xFF4A4450;

    private PixelLayout layout;
    private MonarchStats stats = new MonarchStats();
    private CompoundTag loaded;
    private int resetArmedUntil = -1;
    private int ticks;

    public PlayerTreeScreen() {
        super(Component.translatable("gui.moon_dark.tree.title"));
    }

    @Override
    protected void init() {
        super.init();
        layout = PixelLayout.fit(W, H, 8, WIDTH_SHARE);
        reload();
    }

    /** Копия данных Монарха перечитывается, только когда сервер прислал новые. */
    private void reload() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        loaded = player.getPersistentData().getCompound("MonarchStats");
        stats = new MonarchStats();
        stats.load(loaded);
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        Player player = Minecraft.getInstance().player;
        if (player != null && player.getPersistentData().getCompound("MonarchStats") != loaded) reload();
    }

    /** Для сценариев проверки. */
    /** Центр узла в координатах интерфейса (для сценария: навести мышь и снять подсказку). */
    public double[] nodeCenter(PlayerTreeNode node) {
        return new double[]{layout.x(boxX(node) + NODE / 2F), layout.y(boxY(node) + NODE / 2F)};
    }

    public MonarchStats stats() {
        return stats;
    }

    // ===== Отрисовка =====

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        int free = PlayerTree.freePoints(stats);

        layout.panel(graphics, 0, 0, W, H);
        layout.fill(graphics, 2, 15, W - 2, 16, 0xFF7A5A92);
        layout.fill(graphics, 85, 16, 86, H - 2, 0xFF7A5A92);
        layout.text(graphics, font, "§l" + tr("title"), 6, 4.5F, TITLE_TEXT, 150, 0xFFE8D8FF);
        String points = tr("free_points", (free > 0 ? "§a" : "§f") + free + "§7");
        layout.text(graphics, font, "§7" + points, W - 6 - layout.textWidth(font, points, BODY_TEXT), 5, BODY_TEXT, 80, 0xFFFFFFFF);

        // Легенда стволов — цвет ветвей дерева
        float lx = 52;
        for (PlayerTreeNode.Branch branch : PlayerTreeNode.Branch.values()) {
            String name = Component.translatable("tree.moon_dark.branch." + branch.id()).getString();
            layout.fill(graphics, lx, 6, lx + 3, 9, branch.color());
            float tw = Math.min(26, layout.textWidth(font, name, SMALL_TEXT));
            layout.text(graphics, font, "§7" + name, lx + 4, 5.8F, SMALL_TEXT, tw, 0xFFFFFFFF);
            lx += 4 + tw + 4;
        }

        renderInfo(graphics, player, mouseX, mouseY);
        PlayerTreeNode hovered = renderTree(graphics, mouseX, mouseY);

        String reset = resetArmedUntil > ticks ? tr("reset_confirm") : tr("reset");
        layout.button(graphics, font, reset, TREE_X, BTN_Y, TREE_X + 60, BTN_Y + BTN_H, mouseX, mouseY, stats.getTreeSpent() > 0, 0xFFFF8080);
        layout.button(graphics, font, tr("close"), W - 6 - 50, BTN_Y, W - 6, BTN_Y + BTN_H, mouseX, mouseY, true, 0xFFFFFFFF);

        if (hovered != null) graphics.renderTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    private void renderInfo(GuiGraphics graphics, Player player, int mouseX, int mouseY) {
        layout.fill(graphics, INFO_X - 1, 18, INFO_X + INFO_W + 1, 46, 0xFF1C1424);
        // Игрок поворачивает голову и тело к курсору, как в инвентаре
        int scale = Math.max(1, Math.round(24 * layout.scale() / 1.8F));
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(graphics,
                layout.ix(INFO_X - 1), layout.iy(18), layout.ix(INFO_X + INFO_W + 1), layout.iy(46),
                scale, 0.0625F, mouseX, mouseY, player);

        float line = layout.textHeight(INFO_TEXT) + 0.9F;
        float y = 48.5F;
        info(graphics, "§7" + tr("level") + " §5" + stats.getLevel(), y);
        y += line;
        info(graphics, "§7" + tr("spent_line", "§f" + stats.getTreeSpent() + "§7", "§f" + PlayerTree.totalPoints(stats) + "§7"), y);
        y += line + 1.2F;

        // Текущие значения атрибутов: подпись слева, значение справа (с прибавкой дерева в скобках)
        final PlayerTreeNode.Effect E = null;
        stat(graphics, "health", "§c" + fmt(player.getMaxHealth()), PlayerTreeNode.Effect.MAX_HEALTH, y);
        y += line;
        stat(graphics, "damage", "§6" + fmt(player.getAttributeValue(Attributes.ATTACK_DAMAGE)), PlayerTreeNode.Effect.MELEE_DAMAGE, y);
        y += line;
        stat(graphics, "attack_speed", "§e" + fmt(player.getAttributeValue(Attributes.ATTACK_SPEED)), PlayerTreeNode.Effect.ATTACK_SPEED, y);
        y += line;
        stat(graphics, "toughness", "§f" + fmt(player.getAttributeValue(Attributes.ARMOR)) + "/"
                + fmt(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), PlayerTreeNode.Effect.TOUGHNESS, y);
        y += line;
        stat(graphics, "knockback", "§f" + Math.round(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * 100) + "%",
                PlayerTreeNode.Effect.KNOCKBACK, y);
        y += line;
        stat(graphics, "speed", "§b" + String.format("%.3f", player.getAttributeValue(Attributes.MOVEMENT_SPEED)), PlayerTreeNode.Effect.MOVE_SPEED, y);
        y += line;
        stat(graphics, "aura", "§d" + fmt(player.getMaxAbsorption()), PlayerTreeNode.Effect.AURA, y);
        y += line;
        stat(graphics, "lifesteal", "§a" + effectText(PlayerTreeNode.Effect.LIFESTEAL, PlayerTree.sum(stats, PlayerTreeNode.Effect.LIFESTEAL)), E, y);
        y += line;
        stat(graphics, "army_cooldown", "§a" + effectText(PlayerTreeNode.Effect.COOLDOWN, PlayerTree.sum(stats, PlayerTreeNode.Effect.COOLDOWN)), E, y);
        y += line;
        stat(graphics, "xp", "§a" + effectText(PlayerTreeNode.Effect.XP, PlayerTree.sum(stats, PlayerTreeNode.Effect.XP)), E, y);
        y += line;
        stat(graphics, "execution", "§a" + effectText(PlayerTreeNode.Effect.EXECUTION, PlayerTree.sum(stats, PlayerTreeNode.Effect.EXECUTION)), E, y);
        y += line;
        stat(graphics, "hack", "§d" + String.format("%.1f%%", stats.getHackChance() * 100), PlayerTreeNode.Effect.HACK, y);
        y += line;
        stat(graphics, "warriors", "§c❤+" + Math.round(stats.getHealthBonus() * 100) + "% §6⚔+"
                + Math.round(stats.getDamageBonus() * 100) + "%", E, y);
        y += line;
        stat(graphics, "collection", "§f" + stats.getArmyLimit(), PlayerTreeNode.Effect.ARMY_LIMIT, y);
    }

    /** Строка характеристики: подпись слева, значение справа; обе части сжимаются, но не залезают друг на друга. */
    private void stat(GuiGraphics graphics, String key, String value, @Nullable PlayerTreeNode.Effect effect, float y) {
        if (effect != null) {
            double v = PlayerTree.sum(stats, effect);
            if (v > 0) value += " §d(" + effectText(effect, v) + ")";
        }
        String label = "§7" + tr("stat." + key);
        float valueW = Math.min(INFO_W * 0.62F, layout.textWidth(font, value, INFO_TEXT));
        layout.text(graphics, font, label, INFO_X, y, INFO_TEXT, INFO_W - valueW - 2, 0xFFFFFFFF);
        layout.text(graphics, font, value, INFO_X + INFO_W - valueW, y, INFO_TEXT, valueW, 0xFFFFFFFF);
    }

    private static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
    }

    private void info(GuiGraphics graphics, String text, float y) {
        layout.text(graphics, font, text, INFO_X, y, INFO_TEXT, INFO_W, 0xFFFFFFFF);
    }

    /** @return узел под мышью */
    @Nullable
    private PlayerTreeNode renderTree(GuiGraphics graphics, int mouseX, int mouseY) {
        PlayerTreeNode hovered = null;
        // Ветви: от правого края родителя «коленом» к левому краю ребёнка. Цвет ствола — если родитель
        // вложен до конца (путь открыт), иначе серый
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            for (PlayerTreeNode parent : node.parents()) {
                boolean open = stats.getTreeRank(parent) >= parent.maxRank();
                int color = open ? node.branch().color() : COLOR_LOCKED;
                float px = boxX(parent) + NODE, py = boxY(parent) + NODE / 2;
                float cx = boxX(node), cy = boxY(node) + NODE / 2;
                float mid = cx - (COL_STEP - NODE) / 2;
                hLine(graphics, px, mid, py, color);
                vLine(graphics, mid, py, cy, color);
                hLine(graphics, mid, cx, cy, color);
            }
        }
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            PlayerTree.State state = PlayerTree.state(stats, node);
            boolean hover = layout.inside(mouseX, mouseY, x, y, x + NODE, y + NODE);
            if (hover) hovered = node;
            int border = switch (state) {
                case MAXED -> COLOR_MAXED;
                case AVAILABLE -> COLOR_AVAILABLE;
                case NO_POINTS -> COLOR_OPEN;
                case LOCKED -> COLOR_LOCKED;
            };
            boolean key = node.maxRank() == 1 && node.cost() >= 3;
            if (key) layout.fill(graphics, x - 1, y - 1, x + NODE + 1, y + NODE + 1, state == PlayerTree.State.LOCKED ? 0xFF2A2430 : node.branch().color());
            layout.fill(graphics, x, y, x + NODE, y + NODE, 0xFF0A060E);
            layout.fill(graphics, x + 0.5F, y + 0.5F, x + NODE - 0.5F, y + NODE - 0.5F, hover && state == PlayerTree.State.AVAILABLE ? 0xFFFFFFFF : border);
            layout.fill(graphics, x + 1.5F, y + 1.5F, x + NODE - 1.5F, y + NODE - 1.5F, state == PlayerTree.State.LOCKED ? 0xFF16121A : 0xFF2A1E34);
            layout.item(graphics, icon(node), x + 2, y + 2, NODE - 4);
            if (state == PlayerTree.State.LOCKED) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250); // поверх иконки предмета
                layout.fill(graphics, x + 1.5F, y + 1.5F, x + NODE - 1.5F, y + NODE - 1.5F, 0xB0101010);
                graphics.pose().popPose();
            }
            // Под узлом — вложено/всего; цена ранга больше 1 — значком ◆
            int rank = stats.getTreeRank(node);
            String badge = (rank >= node.maxRank() ? "§6" : rank > 0 ? "§d" : "§7") + rank + "/" + node.maxRank()
                    + (node.cost() > 1 ? " §b◆" + node.cost() : "");
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 260);
            layout.centered(graphics, font, badge, x + NODE / 2, y + NODE + 0.4F, SMALL_TEXT, 0xFFFFFFFF);
            graphics.pose().popPose();
        }
        return hovered;
    }

    private void hLine(GuiGraphics graphics, float x0, float x1, float y, int color) {
        layout.fill(graphics, Math.min(x0, x1), y - 0.5F, Math.max(x0, x1) + 0.01F, y + 0.5F, color);
    }

    private void vLine(GuiGraphics graphics, float x, float y0, float y1, int color) {
        layout.fill(graphics, x - 0.5F, Math.min(y0, y1) - 0.5F, x + 0.5F, Math.max(y0, y1) + 0.5F, color);
    }

    private static float boxX(PlayerTreeNode node) {
        return TREE_X + node.col() * COL_STEP + (COL_STEP - NODE) / 2;
    }

    private static float boxY(PlayerTreeNode node) {
        return TREE_Y + node.row() * ROW_STEP;
    }

    private static ItemStack icon(PlayerTreeNode node) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(node.icon())));
    }

    /** Прибавка узла при {@code rank} рангах, коротко: «+6%», «+5», «−24%». */
    static String effect(PlayerTreeNode node, int rank) {
        return effectText(node.effect(), rank * node.perRank());
    }

    static String effectText(PlayerTreeNode.Effect effect, double value) {
        return switch (effect) {
            case MAX_HEALTH, AURA, TOUGHNESS -> "+" + fmt(value);
            case ARMY_LIMIT -> "+" + Math.round(value);
            case COOLDOWN -> "−" + Math.round(Math.min(value, 0.75) * 100) + "%";
            default -> "+" + (Math.abs(value * 100 - Math.round(value * 100)) < 0.05 ? Long.toString(Math.round(value * 100))
                    : String.format("%.1f", value * 100)) + "%";
        };
    }

    private List<FormattedCharSequence> tooltip(PlayerTreeNode node) {
        List<Component> lines = new ArrayList<>();
        int rank = stats.getTreeRank(node);
        PlayerTree.State state = PlayerTree.state(stats, node);
        lines.add(Component.translatable(node.translationKey()).withStyle(state == PlayerTree.State.MAXED
                ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable("tree.moon_dark.branch." + node.branch().id()).withStyle(s -> s.withColor(node.branch().color() & 0xFFFFFF)));
        lines.add(Component.translatable("tree.moon_dark.effect." + node.effect().id(), effect(node, 1)).withStyle(ChatFormatting.GRAY));
        if (node.secondEffect() != null) {
            lines.add(Component.translatable("tree.moon_dark.effect." + node.secondEffect().id(),
                    effectText(node.secondEffect(), node.perRank())).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("gui.moon_dark.tree.rank", rank, node.maxRank()).withStyle(ChatFormatting.WHITE));
        if (node.cost() > 1) lines.add(Component.translatable("gui.moon_dark.tree.cost", node.cost()).withStyle(ChatFormatting.AQUA));
        if (rank > 0) lines.add(Component.translatable("gui.moon_dark.tree.now", effect(node, rank)).withStyle(ChatFormatting.GREEN));
        if (rank < node.maxRank()) {
            lines.add(Component.translatable("gui.moon_dark.tree.next", effect(node, rank + 1)).withStyle(ChatFormatting.AQUA));
        }
        if (state == PlayerTree.State.LOCKED) {
            lines.add(Component.translatable("gui.moon_dark.tree.requires_all").withStyle(ChatFormatting.RED));
            for (PlayerTreeNode parent : node.parents()) {
                boolean done = stats.getTreeRank(parent) >= parent.maxRank();
                lines.add(Component.literal(done ? " ✔ " : " ✘ ").append(Component.translatable(parent.translationKey()))
                        .append(" " + stats.getTreeRank(parent) + "/" + parent.maxRank())
                        .withStyle(done ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
        }
        switch (state) {
            case NO_POINTS -> lines.add(Component.translatable("gui.moon_dark.tree.no_points").withStyle(ChatFormatting.RED));
            case AVAILABLE -> lines.add(Component.translatable("gui.moon_dark.tree.click").withStyle(ChatFormatting.DARK_GRAY));
            case MAXED -> lines.add(Component.translatable("gui.moon_dark.tree.maxed").withStyle(ChatFormatting.GOLD));
            default -> {
            }
        }
        // Ширина подсказки — по экрану: на крупном масштабе интерфейса строки переносятся
        int wrap = Math.max(120, Math.min(220, width / 3));
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component line : lines) out.addAll(font.split(line, wrap));
        return out;
    }

    // ===== Ввод =====

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            if (layout.inside(mouseX, mouseY, x, y, x + NODE, y + NODE)) {
                invest(node, hasShiftDown() ? 5 : 1);
                return true;
            }
        }
        if (layout.inside(mouseX, mouseY, TREE_X, BTN_Y, TREE_X + 60, BTN_Y + BTN_H) && stats.getTreeSpent() > 0) {
            if (resetArmedUntil > ticks) {
                PacketDistributor.sendToServer(ServerboundPlayerTreePacket.reset());
                resetArmedUntil = -1;
            } else {
                resetArmedUntil = ticks + 60;
            }
            return true;
        }
        if (layout.inside(mouseX, mouseY, W - 6 - 50, BTN_Y, W - 6, BTN_Y + BTN_H)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Вложить очки (сервер проверит каждое). Также для сценариев проверки. */
    public void invest(PlayerTreeNode node, int times) {
        PacketDistributor.sendToServer(new ServerboundPlayerTreePacket(node.id(), times));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.moon_dark.tree." + key, args).getString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
