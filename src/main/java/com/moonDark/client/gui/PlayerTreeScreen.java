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
 * Слева — игрок (смотрит на курсор), уровень, очки и текущие характеристики с прибавкой дерева;
 * справа — пять ветвей строками, узлы ветви слева направо.
 * Узел: доступен (яркая рамка), вложен до конца (золотая), открыт, но очков нет (тусклая),
 * закрыт (затемнён). ЛКМ — вложить очко, Shift+ЛКМ — пять. Вложение проверяет сервер.
 */
public class PlayerTreeScreen extends Screen {

    private static final int W = 288;
    private static final int H = 132;
    /** Окно шире прочих: та же крупность пикселя на 1920 и 2560, что у окна коллекции. */
    private static final double WIDTH_SHARE = 0.6;

    private static final float INFO_X = 6, INFO_W = 76;
    private static final float TREE_X = 88, LABEL_W = 30, TIER_W = 54.5F;
    private static final float ROW_TOP = 19, ROW_STEP = 19, NODE = 14, LINK_W = 6;
    private static final float BTN_Y = 117, BTN_H = 11;

    private static final float TITLE_TEXT = 0.5F;
    private static final float BODY_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.36F;
    private static final float INFO_TEXT = 0.5F;
    private static final float NODE_TEXT = 0.42F;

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
        y += line;
        stat(graphics, "xp", "§a" + effect(PlayerTreeNode.HARVEST, stats.getTreeRank(PlayerTreeNode.HARVEST)), null, y);
        y += line;
        stat(graphics, "execution", "§a" + effect(PlayerTreeNode.EXECUTION, stats.getTreeRank(PlayerTreeNode.EXECUTION)), null, y);
        y += line;
        stat(graphics, "hack", "§d" + String.format("%.1f%%", stats.getHackChance() * 100), PlayerTreeNode.INSTINCT, y);
        y += line;
        stat(graphics, "warriors", "§c❤ +" + Math.round(stats.getHealthBonus() * 100) + "% §6⚔ +"
                + Math.round(stats.getDamageBonus() * 100) + "%", null, y);
        y += line;
        stat(graphics, "collection", "§f" + stats.getArmyLimit(), PlayerTreeNode.LEGION_SIZE, y);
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
        layout.text(graphics, font, text, INFO_X, y, INFO_TEXT, INFO_W, 0xFFFFFFFF);
    }

    /** @return узел под мышью */
    @Nullable
    private PlayerTreeNode renderTree(GuiGraphics graphics, int mouseX, int mouseY) {
        PlayerTreeNode hovered = null;
        // Ветвь — строка: название слева, узлы слева направо
        for (PlayerTreeNode.Branch branch : PlayerTreeNode.Branch.values()) {
            float y = ROW_TOP + branch.ordinal() * ROW_STEP;
            if (branch.ordinal() > 0) layout.fill(graphics, TREE_X, y - 2.5F, W - 6, y - 2, 0xFF3A2A48);
            layout.text(graphics, font, "§l" + Component.translatable("tree.moon_dark.branch." + branch.id()).getString(),
                    TREE_X, y + (NODE - layout.textHeight(BODY_TEXT)) / 2, BODY_TEXT, LABEL_W - 1, 0xFFB8A8D0);
        }
        // Связь с предыдущим узлом: стрелка и сколько очков в нём нужно
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            if (node.parent() == null) continue;
            boolean open = PlayerTree.unlocked(stats, node);
            float x = boxX(node);
            float my = boxY(node) + NODE / 2;
            layout.fill(graphics, x - LINK_W + 0.5F, my - 0.5F, x, my + 0.5F, open ? COLOR_AVAILABLE : COLOR_LOCKED);
            layout.text(graphics, font, (open ? "§d" : "§8") + node.parentRank(), x - LINK_W + 1, my - 1.5F - layout.textHeight(SMALL_TEXT),
                    SMALL_TEXT, LINK_W, 0xFFFFFFFF);
        }
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            PlayerTree.State state = PlayerTree.state(stats, node);
            boolean hover = layout.inside(mouseX, mouseY, x, y, x + TIER_W - LINK_W - 1, y + NODE);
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
            float tw = TIER_W - LINK_W - NODE - 2.5F;
            float line = layout.textHeight(NODE_TEXT) + 0.8F;
            int rank = stats.getTreeRank(node);
            String nameColor = state == PlayerTree.State.LOCKED ? "§8" : state == PlayerTree.State.MAXED ? "§6" : "§f";
            layout.text(graphics, font, nameColor + Component.translatable(node.translationKey()).getString(), tx, y + 1.5F, NODE_TEXT,
                    tw + LINK_W - 1, 0xFFFFFFFF); // название может заходить на место стрелки следующего узла
            layout.text(graphics, font, (rank > 0 ? "§d" : "§7") + rank + "§7/" + node.maxRank()
                    + (rank > 0 ? "  §a" + effect(node, rank) : ""), tx, y + 1.5F + line, NODE_TEXT, tw, 0xFFFFFFFF);
        }
        return hovered;
    }

    private static float boxX(PlayerTreeNode node) {
        return TREE_X + LABEL_W + node.tier() * TIER_W + LINK_W;
    }

    private static float boxY(PlayerTreeNode node) {
        return ROW_TOP + node.branch().ordinal() * ROW_STEP;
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
            case LEGION_SIZE -> "+" + (long) value;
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
            if (layout.inside(mouseX, mouseY, x, y, x + TIER_W - LINK_W - 1, y + NODE)) {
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
