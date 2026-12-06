package com.moonDark.client.gui;

import com.moonDark.army.tree.TreeNode;
import com.moonDark.army.tree.WarriorTree;
import com.moonDark.network.ServerboundCollectionEditPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import com.moonDark.utils.XPCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Развитие теневого воина: слева — воин, уровень, очки и итоговые характеристики,
 * справа — дерево из трёх ветвей. Узел: доступен (яркая рамка), куплен до конца (золотая),
 * открыт, но очков нет (тусклая), закрыт (серый с замком). ЛКМ — вложить очко, Shift+ЛКМ — пять.
 * Вложение проверяет сервер; окно показывает синхронизированную копию записи.
 */
public class WarriorTreeScreen extends Screen {

    private static final int W = 240;
    private static final int H = 132;

    private static final float INFO_X = 6, INFO_W = 76;
    private static final float TREE_X = 88, COL_W = 50;
    private static final float BRANCH_Y = 18, NODE_TOP = 28, NODE_STEP = 30, NODE = 18;
    private static final float BTN_Y = 119, BTN_H = 10;

    private static final float TITLE_TEXT = 0.5F;
    private static final float BODY_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.36F;

    private static final int COLOR_MAXED = 0xFFE0B040;
    private static final int COLOR_AVAILABLE = 0xFFC080FF;
    private static final int COLOR_OPEN = 0xFF7A5A92;
    private static final int COLOR_LOCKED = 0xFF4A4450;

    private final String recordId;
    private final WarriorPreview previews = new WarriorPreview();
    private PixelLayout layout;
    @Nullable
    private ShadowRecord record;
    private CompoundTag loadedArmy;
    private int resetArmedUntil = -1;
    private int ticks;

    public WarriorTreeScreen(String recordId) {
        super(Component.translatable("gui.moon_dark.tree.title"));
        this.recordId = recordId;
    }

    @Override
    protected void init() {
        super.init();
        layout = PixelLayout.fit(W, H, 8);
        reload();
    }

    private void reload() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        loadedArmy = player.getPersistentData().getCompound("ShadowArmy");
        record = ArmyManager.getClientArmy(player).getFromCollection(recordId);
        previews.retain(id -> false);
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        Player player = Minecraft.getInstance().player;
        if (player != null && player.getPersistentData().getCompound("ShadowArmy") != loadedArmy) reload();
        if (record == null) onClose(); // воина отпустили
    }

    // ===== Отрисовка =====

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        if (record == null) return;
        Player player = Minecraft.getInstance().player;
        int free = WarriorTree.freePoints(record, player);

        layout.panel(graphics, 0, 0, W, H);
        layout.fill(graphics, 2, 15, W - 2, 16, 0xFF7A5A92);
        layout.fill(graphics, 85, 16, 86, H - 2, 0xFF7A5A92);
        layout.text(graphics, font, "§l" + tr("title") + " §r§d" + CollectionScreen.displayName(record), 6, 4.5F, TITLE_TEXT, 150, 0xFFE8D8FF);
        String points = tr("free_points", (free > 0 ? "§a" : "§f") + free + "§7");
        layout.text(graphics, font, "§7" + points, W - 6 - layout.textWidth(font, points, BODY_TEXT), 5, BODY_TEXT, 80, 0xFFFFFFFF);

        renderInfo(graphics, player, free);
        TreeNode hovered = renderTree(graphics, mouseX, mouseY, free);

        String reset = resetArmedUntil > ticks ? tr("reset_confirm") : tr("reset");
        layout.button(graphics, font, reset, TREE_X, BTN_Y, TREE_X + 56, BTN_Y + BTN_H, mouseX, mouseY, record.getTreeSpent() > 0, 0xFFFF8080);
        layout.button(graphics, font, tr("back"), W - 6 - 48, BTN_Y, W - 6, BTN_Y + BTN_H, mouseX, mouseY, true, 0xFFFFFFFF);

        if (hovered != null) graphics.renderTooltip(font, tooltip(hovered, free), mouseX, mouseY);
    }

    private void renderInfo(GuiGraphics graphics, Player player, int free) {
        LivingEntity preview = previews.get(record);
        layout.fill(graphics, INFO_X - 1, 18, INFO_X + INFO_W + 1, 58, 0xFF1C1424);
        if (preview != null) {
            graphics.enableScissor(layout.ix(INFO_X - 1), layout.iy(18), layout.ix(INFO_X + INFO_W + 1), layout.iy(58));
            WarriorPreview.render(graphics, preview, layout.x(INFO_X + INFO_W / 2), layout.y(55), 32 * layout.scale(), 35);
            graphics.disableScissor();
        }
        float line = layout.textHeight(BODY_TEXT) + 1;
        float y = 60;
        info(graphics, "§7" + tr("monarch_level") + " §5" + MonarchManager.getClientStats(player).getLevel(), y);
        y += line;
        info(graphics, "§7" + Component.translatable("gui.moon_dark.collection.rank").getString() + " "
                + XPCalculator.rankComponent(record.getCurrentRank()).getString(), y);
        y += line;
        info(graphics, "§7" + tr("points_line", (free > 0 ? "§a" : "§f") + free + "§7", "§f" + record.getTreeSpent() + "§7",
                "§f" + WarriorTree.totalPoints(player) + "§7"), y);
        y += line + 1.5F;

        double health = StatsCalculator.calculateHealthForRecord(record, player);
        double damage = StatsCalculator.calculateDamageForRecord(record, player);
        info(graphics, "§7" + Component.translatable("gui.moon_dark.collection.health").getString() + " §c❤ "
                + String.format("%.1f", health) + bonus(WarriorTree.healthBonus(record)), y);
        y += line;
        info(graphics, "§7" + Component.translatable("gui.moon_dark.collection.damage").getString() + " §6⚔ "
                + String.format("%.1f", damage) + bonus(WarriorTree.damageBonus(record)), y);
        y += line;
        for (TreeNode node : new TreeNode[]{TreeNode.PLATING, TreeNode.STEADFAST, TreeNode.SWIFTNESS, TreeNode.LIFESTEAL,
                TreeNode.EXECUTE, TreeNode.QUICK_RETURN, TreeNode.TEMPERING}) {
            int rank = record.getTreeRank(node);
            info(graphics, (rank > 0 ? "§7" : "§8") + Component.translatable(node.translationKey()).getString() + ": "
                    + (rank > 0 ? "§d" : "§8") + effect(node, rank), y);
            y += line;
        }
    }

    private static String bonus(double value) {
        return value > 0 ? " §d(+" + Math.round(value * 100) + "%)" : "";
    }

    private void info(GuiGraphics graphics, String text, float y) {
        layout.text(graphics, font, text, INFO_X, y, BODY_TEXT, INFO_W, 0xFFFFFFFF);
    }

    /** @return узел под мышью */
    @Nullable
    private TreeNode renderTree(GuiGraphics graphics, int mouseX, int mouseY, int free) {
        TreeNode hovered = null;
        for (TreeNode.Branch branch : TreeNode.Branch.values()) {
            float colX = TREE_X + branch.ordinal() * COL_W;
            layout.centered(graphics, font, "§l" + Component.translatable("tree.moon_dark.branch." + branch.id()).getString(),
                    colX + COL_W / 2, BRANCH_Y, BODY_TEXT, 0xFFB8A8D0);
        }
        // Связи — под узлами
        for (TreeNode node : TreeNode.values()) {
            if (node.parent() == null) continue;
            float cx = boxX(node) + NODE / 2;
            boolean open = WarriorTree.unlocked(record, node);
            layout.fill(graphics, cx - 0.5F, boxY(node.parent()) + NODE, cx + 0.5F, boxY(node), open ? COLOR_AVAILABLE : COLOR_LOCKED);
            String need = node.parentRank() + "";
            layout.text(graphics, font, (open ? "§d" : "§8") + "▲" + need, cx + 1.5F, boxY(node) - 7.5F, SMALL_TEXT, 12, 0xFFFFFFFF);
        }
        for (TreeNode node : TreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            WarriorTree.State state = WarriorTree.state(record, node, free);
            boolean hover = layout.inside(mouseX, mouseY, x, y, x + COL_W - 2, y + NODE);
            if (hover) hovered = node;
            int border = switch (state) {
                case MAXED -> COLOR_MAXED;
                case AVAILABLE -> COLOR_AVAILABLE;
                case NO_POINTS -> COLOR_OPEN;
                case LOCKED -> COLOR_LOCKED;
            };
            layout.fill(graphics, x, y, x + NODE, y + NODE, 0xFF0A060E);
            layout.fill(graphics, x + 1, y + 1, x + NODE - 1, y + NODE - 1, hover && state == WarriorTree.State.AVAILABLE ? 0xFFFFFFFF : border);
            layout.fill(graphics, x + 2, y + 2, x + NODE - 2, y + NODE - 2, state == WarriorTree.State.LOCKED ? 0xFF16121A : 0xFF2A1E34);
            layout.item(graphics, icon(node), x + 3, y + 3, NODE - 6);
            if (state == WarriorTree.State.LOCKED) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250); // поверх иконки предмета
                layout.fill(graphics, x + 2, y + 2, x + NODE - 2, y + NODE - 2, 0xB0101010); // затемнение: закрыт
                graphics.pose().popPose();
            }
            // Подпись справа от узла: имя, вложено/максимум, текущая прибавка
            float tx = x + NODE + 1.5F;
            float tw = COL_W - NODE - 3.5F;
            float line = layout.textHeight(SMALL_TEXT) + 0.8F;
            int rank = record.getTreeRank(node);
            String nameColor = state == WarriorTree.State.LOCKED ? "§8" : state == WarriorTree.State.MAXED ? "§6" : "§f";
            layout.text(graphics, font, nameColor + Component.translatable(node.translationKey()).getString(), tx, y + 1.5F, SMALL_TEXT, tw, 0xFFFFFFFF);
            layout.text(graphics, font, (rank > 0 ? "§d" : "§7") + rank + "§7/" + node.maxRank(), tx, y + 1.5F + line, SMALL_TEXT, tw, 0xFFFFFFFF);
            if (rank > 0) {
                layout.text(graphics, font, "§a" + effect(node, rank), tx, y + 1.5F + 2 * line, SMALL_TEXT, tw, 0xFFFFFFFF);
            }
        }
        return hovered;
    }

    private static float boxX(TreeNode node) {
        return TREE_X + node.branch().ordinal() * COL_W + 2;
    }

    private static float boxY(TreeNode node) {
        return NODE_TOP + node.tier() * NODE_STEP;
    }

    private static ItemStack icon(TreeNode node) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(node.icon())));
    }

    /** Прибавка узла при {@code rank} очках, коротко: «+9%», «+5», «−20%». */
    static String effect(TreeNode node, int rank) {
        double value = rank * node.perRank();
        if (node == TreeNode.PLATING) return "+" + Math.round(value);
        if (node == TreeNode.QUICK_RETURN) return "−" + Math.round(Math.min(value, 0.75) * 100) + "%";
        return "+" + Math.round(value * 100) + "%";
    }

    private List<FormattedCharSequence> tooltip(TreeNode node, int free) {
        List<Component> lines = new ArrayList<>();
        int rank = record.getTreeRank(node);
        WarriorTree.State state = WarriorTree.state(record, node, free);
        lines.add(Component.translatable(node.translationKey()).withStyle(state == WarriorTree.State.MAXED
                ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable(node.translationKey() + ".desc", effect(node, 1)).withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.translatable("gui.moon_dark.tree.rank", rank, node.maxRank()).withStyle(net.minecraft.ChatFormatting.WHITE));
        if (rank > 0) lines.add(Component.translatable("gui.moon_dark.tree.now", effect(node, rank)).withStyle(net.minecraft.ChatFormatting.GREEN));
        if (rank < node.maxRank()) {
            lines.add(Component.translatable("gui.moon_dark.tree.next", effect(node, rank + 1)).withStyle(net.minecraft.ChatFormatting.AQUA));
        }
        switch (state) {
            case LOCKED -> lines.add(Component.translatable("gui.moon_dark.tree.requires",
                    Component.translatable(node.parent().translationKey()), node.parentRank(),
                    record.getTreeRank(node.parent())).withStyle(net.minecraft.ChatFormatting.RED));
            case NO_POINTS -> lines.add(Component.translatable("gui.moon_dark.tree.no_points").withStyle(net.minecraft.ChatFormatting.RED));
            case AVAILABLE -> lines.add(Component.translatable("gui.moon_dark.tree.click").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            case MAXED -> lines.add(Component.translatable("gui.moon_dark.tree.maxed").withStyle(net.minecraft.ChatFormatting.GOLD));
        }
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component line : lines) out.addAll(font.split(line, 220));
        return out;
    }

    // ===== Ввод =====

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (record == null || button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (TreeNode node : TreeNode.values()) {
            float x = boxX(node);
            float y = boxY(node);
            if (layout.inside(mouseX, mouseY, x, y, x + COL_W - 2, y + NODE)) {
                invest(node, hasShiftDown() ? 5 : 1);
                return true;
            }
        }
        if (layout.inside(mouseX, mouseY, TREE_X, BTN_Y, TREE_X + 56, BTN_Y + BTN_H) && record.getTreeSpent() > 0) {
            if (resetArmedUntil > ticks) {
                PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(
                        ServerboundCollectionEditPacket.Action.TREE_RESET, recordId, ""));
                resetArmedUntil = -1;
            } else {
                resetArmedUntil = ticks + 60;
            }
            return true;
        }
        if (layout.inside(mouseX, mouseY, W - 6 - 48, BTN_Y, W - 6, BTN_Y + BTN_H)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Вложить очки (сервер проверит каждое). Также для сценариев проверки. */
    public void invest(TreeNode node, int times) {
        for (int i = 0; i < times; i++) {
            PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(
                    ServerboundCollectionEditPacket.Action.TREE_INVEST, recordId, node.id()));
        }
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.moon_dark.tree." + key, args).getString();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(new CollectionScreen(recordId));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
