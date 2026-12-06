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
 * Развитие игрока (правки 3, п. 4.1–4.3; правки 4: дерево у игрока, а не у воинов).
 * Слева — игрок, уровень, очки и текущие характеристики с прибавкой дерева, справа — три ветви.
 * Узел: доступен (яркая рамка), вложен до конца (золотая), открыт, но очков нет (тусклая),
 * закрыт (затемнён). ЛКМ — вложить очко, Shift+ЛКМ — пять. Вложение проверяет сервер.
 */
public class PlayerTreeScreen extends Screen {

    private static final int W = 240;
    private static final int H = 132;

    private static final float INFO_X = 6, INFO_W = 76;
    private static final float TREE_X = 88, COL_W = 50;
    private static final float BRANCH_Y = 18, NODE_TOP = 28, NODE_STEP = 30, NODE = 18;
    private static final float BTN_Y = 117, BTN_H = 11;

    private static final float TITLE_TEXT = 0.5F;
    private static final float BODY_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.36F;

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
        layout = PixelLayout.fit(W, H, 8);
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

        renderInfo(graphics, player, free);
        PlayerTreeNode hovered = renderTree(graphics, mouseX, mouseY);

        String reset = resetArmedUntil > ticks ? tr("reset_confirm") : tr("reset");
        layout.button(graphics, font, reset, TREE_X, BTN_Y, TREE_X + 60, BTN_Y + BTN_H, mouseX, mouseY, stats.getTreeSpent() > 0, 0xFFFF8080);
        layout.button(graphics, font, tr("close"), W - 6 - 50, BTN_Y, W - 6, BTN_Y + BTN_H, mouseX, mouseY, true, 0xFFFFFFFF);

        if (hovered != null) graphics.renderTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    private void renderInfo(GuiGraphics graphics, Player player, int free) {
        layout.fill(graphics, INFO_X - 1, 18, INFO_X + INFO_W + 1, 52, 0xFF1C1424);
        graphics.enableScissor(layout.ix(INFO_X - 1), layout.iy(18), layout.ix(INFO_X + INFO_W + 1), layout.iy(52));
        WarriorPreview.render(graphics, player, layout.x(INFO_X + INFO_W / 2), layout.y(50), 28 * layout.scale(), 35);
        graphics.disableScissor();

        float line = layout.textHeight(BODY_TEXT) + 0.9F;
        float y = 54;
        info(graphics, "§7" + tr("level") + " §5" + stats.getLevel(), y);
        y += line;
        info(graphics, "§7" + tr("spent_line", "§f" + stats.getTreeSpent() + "§7", "§f" + PlayerTree.totalPoints(stats) + "§7"), y);
        y += line + 1.2F;

        // Текущие значения атрибутов (с прибавкой дерева; в скобках — сколько дало дерево)
        stat(graphics, "health", "§c" + fmt(player.getMaxHealth()), PlayerTreeNode.VITALITY, y);
        y += line;
        stat(graphics, "damage", "§6" + fmt(player.getAttributeValue(Attributes.ATTACK_DAMAGE)), PlayerTreeNode.STRENGTH, y);
        y += line;
        stat(graphics, "attack_speed", "§e" + fmt(player.getAttributeValue(Attributes.ATTACK_SPEED)), PlayerTreeNode.FEROCITY, y);
        y += line;
        stat(graphics, "toughness", "§f" + fmt(player.getAttributeValue(Attributes.ARMOR)) + " / "
                + fmt(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), PlayerTreeNode.TOUGHNESS, y);
        y += line;
        stat(graphics, "knockback", "§f" + Math.round(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * 100) + "%",
                PlayerTreeNode.STEADFAST, y);
        y += line;
        stat(graphics, "speed", "§b" + String.format("%.3f", player.getAttributeValue(Attributes.MOVEMENT_SPEED)), PlayerTreeNode.SWIFTNESS, y);
        y += line;
        stat(graphics, "aura", "§d" + fmt(player.getMaxAbsorption()), PlayerTreeNode.DEEP_AURA, y);
        y += line;
        stat(graphics, "lifesteal", "§a" + effect(PlayerTreeNode.LIFESTEAL, stats.getTreeRank(PlayerTreeNode.LIFESTEAL)), null, y);
        y += line;
        stat(graphics, "army_cooldown", "§a" + effect(PlayerTreeNode.QUICK_RETURN, stats.getTreeRank(PlayerTreeNode.QUICK_RETURN)), null, y);
    }

    private void stat(GuiGraphics graphics, String key, String value, @Nullable PlayerTreeNode node, float y) {
        String bonus = "";
        if (node != null && stats.getTreeRank(node) > 0) bonus = " §d(" + effect(node, stats.getTreeRank(node)) + ")";
        info(graphics, "§7" + tr("stat." + key) + " " + value + bonus, y);
    }

    private static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
    }

    private void info(GuiGraphics graphics, String text, float y) {
        layout.text(graphics, font, text, INFO_X, y, BODY_TEXT, INFO_W, 0xFFFFFFFF);
    }

    /** @return узел под мышью */
    @Nullable
    private PlayerTreeNode renderTree(GuiGraphics graphics, int mouseX, int mouseY) {
        PlayerTreeNode hovered = null;
        for (PlayerTreeNode.Branch branch : PlayerTreeNode.Branch.values()) {
            float colX = TREE_X + branch.ordinal() * COL_W;
            layout.centered(graphics, font, "§l" + Component.translatable("tree.moon_dark.branch." + branch.id()).getString(),
                    colX + COL_W / 2, BRANCH_Y, BODY_TEXT, 0xFFB8A8D0);
        }
        // Связи — под узлами
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            if (node.parent() == null) continue;
            float cx = boxX(node) + NODE / 2;
            boolean open = PlayerTree.unlocked(stats, node);
            layout.fill(graphics, cx - 0.5F, boxY(node.parent()) + NODE, cx + 0.5F, boxY(node), open ? COLOR_AVAILABLE : COLOR_LOCKED);
            layout.text(graphics, font, (open ? "§d" : "§8") + "▲" + node.parentRank(), cx + 1.5F, boxY(node) - 7.5F, SMALL_TEXT, 12, 0xFFFFFFFF);
        }
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            PlayerTree.State state = PlayerTree.state(stats, node);
            boolean hover = layout.inside(mouseX, mouseY, x, y, x + COL_W - 2, y + NODE);
            if (hover) hovered = node;
            int border = switch (state) {
                case MAXED -> COLOR_MAXED;
                case AVAILABLE -> COLOR_AVAILABLE;
                case NO_POINTS -> COLOR_OPEN;
                case LOCKED -> COLOR_LOCKED;
            };
            layout.fill(graphics, x, y, x + NODE, y + NODE, 0xFF0A060E);
            layout.fill(graphics, x + 1, y + 1, x + NODE - 1, y + NODE - 1, hover && state == PlayerTree.State.AVAILABLE ? 0xFFFFFFFF : border);
            layout.fill(graphics, x + 2, y + 2, x + NODE - 2, y + NODE - 2, state == PlayerTree.State.LOCKED ? 0xFF16121A : 0xFF2A1E34);
            layout.item(graphics, icon(node), x + 3, y + 3, NODE - 6);
            if (state == PlayerTree.State.LOCKED) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250); // поверх иконки предмета
                layout.fill(graphics, x + 2, y + 2, x + NODE - 2, y + NODE - 2, 0xB0101010);
                graphics.pose().popPose();
            }
            float tx = x + NODE + 1.5F;
            float tw = COL_W - NODE - 3.5F;
            float line = layout.textHeight(SMALL_TEXT) + 0.8F;
            int rank = stats.getTreeRank(node);
            String nameColor = state == PlayerTree.State.LOCKED ? "§8" : state == PlayerTree.State.MAXED ? "§6" : "§f";
            layout.text(graphics, font, nameColor + Component.translatable(node.translationKey()).getString(), tx, y + 1.5F, SMALL_TEXT, tw, 0xFFFFFFFF);
            layout.text(graphics, font, (rank > 0 ? "§d" : "§7") + rank + "§7/" + node.maxRank(), tx, y + 1.5F + line, SMALL_TEXT, tw, 0xFFFFFFFF);
            if (rank > 0) layout.text(graphics, font, "§a" + effect(node, rank), tx, y + 1.5F + 2 * line, SMALL_TEXT, tw, 0xFFFFFFFF);
        }
        return hovered;
    }

    private static float boxX(PlayerTreeNode node) {
        return TREE_X + node.branch().ordinal() * COL_W + 2;
    }

    private static float boxY(PlayerTreeNode node) {
        return NODE_TOP + node.tier() * NODE_STEP;
    }

    private static ItemStack icon(PlayerTreeNode node) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(node.icon())));
    }

    /** Прибавка узла при {@code rank} очках, коротко: «+6%», «+5», «−24%». */
    static String effect(PlayerTreeNode node, int rank) {
        double value = rank * node.perRank();
        return switch (node) {
            case VITALITY, DEEP_AURA -> "+" + fmt(value);
            case TOUGHNESS -> "+" + fmt(value);
            case QUICK_RETURN -> "−" + Math.round(Math.min(value, 0.75) * 100) + "%";
            default -> "+" + Math.round(value * 100) + "%";
        };
    }

    private List<FormattedCharSequence> tooltip(PlayerTreeNode node) {
        List<Component> lines = new ArrayList<>();
        int rank = stats.getTreeRank(node);
        PlayerTree.State state = PlayerTree.state(stats, node);
        lines.add(Component.translatable(node.translationKey()).withStyle(state == PlayerTree.State.MAXED
                ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable(node.translationKey() + ".desc", effect(node, 1)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("gui.moon_dark.tree.rank", rank, node.maxRank()).withStyle(ChatFormatting.WHITE));
        if (rank > 0) lines.add(Component.translatable("gui.moon_dark.tree.now", effect(node, rank)).withStyle(ChatFormatting.GREEN));
        if (rank < node.maxRank()) {
            lines.add(Component.translatable("gui.moon_dark.tree.next", effect(node, rank + 1)).withStyle(ChatFormatting.AQUA));
        }
        switch (state) {
            case LOCKED -> lines.add(Component.translatable("gui.moon_dark.tree.requires",
                    Component.translatable(node.parent().translationKey()), node.parentRank(),
                    stats.getTreeRank(node.parent())).withStyle(ChatFormatting.RED));
            case NO_POINTS -> lines.add(Component.translatable("gui.moon_dark.tree.no_points").withStyle(ChatFormatting.RED));
            case AVAILABLE -> lines.add(Component.translatable("gui.moon_dark.tree.click").withStyle(ChatFormatting.DARK_GRAY));
            case MAXED -> lines.add(Component.translatable("gui.moon_dark.tree.maxed").withStyle(ChatFormatting.GOLD));
        }
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component line : lines) out.addAll(font.split(line, 220));
        return out;
    }

    // ===== Ввод =====

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            if (layout.inside(mouseX, mouseY, x, y, x + COL_W - 2, y + NODE)) {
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
