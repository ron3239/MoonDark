package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.WarriorEquipment;
import com.moonDark.army.Warriors;
import com.moonDark.army.tree.TreeNode;
import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.client.gui.WarriorEquipmentScreen;
import com.moonDark.client.gui.WarriorTreeScreen;
import com.moonDark.menu.WarriorEquipmentMenu;
import com.moonDark.network.ServerboundCollectionEditPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;

import java.lang.reflect.Field;

/**
 * Сценарий «growth»: дерево развития (очки, условия, эффекты на призванном воине, сброс),
 * снаряжение (окно, слоты, воин переодевается, «Отпустить» возвращает вещи), запись без двойного
 * бонуса Монарха, тень-босс без полосы здоровья, окна при масштабах интерфейса 1–4.
 */
final class GrowthScenario {

    private GrowthScenario() {
    }

    private static String recordId;
    private static Mob wither;

    private static ShadowRecord record(ServerPlayer p) {
        return ArmyManager.getArmy(p).getFromCollection(recordId);
    }

    private static Mob live(ServerPlayer p) {
        return WarriorEquipment.liveWarrior(p, recordId);
    }

    private static void send(ServerboundCollectionEditPacket.Action action, String arg) {
        PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(action, recordId, arg));
    }

    private static String tree(ServerPlayer p) {
        ShadowRecord r = record(p);
        if (r == null) return "записи нет";
        StringBuilder sb = new StringBuilder("вложено=").append(r.getTreeSpent());
        for (TreeNode n : TreeNode.values()) {
            if (r.getTreeRank(n) > 0) sb.append(' ').append(n.id()).append('=').append(r.getTreeRank(n));
        }
        Mob m = live(p);
        if (m != null) {
            sb.append(String.format(" | воин: урон=%.2f (по записи %.2f) броня=%.1f скорость=%.3f",
                    m.getAttributeBaseValue(Attributes.ATTACK_DAMAGE),
                    com.moonDark.utils.StatsCalculator.calculateDamageForRecord(r, p),
                    m.getAttributeValue(Attributes.ARMOR), m.getAttributeValue(Attributes.MOVEMENT_SPEED)));
        }
        return sb.toString();
    }

    private static String equipment(ServerPlayer p) {
        ShadowRecord r = record(p);
        StringBuilder sb = new StringBuilder();
        for (EquipmentSlot slot : WarriorEquipment.SLOTS) {
            ItemStack inRecord = r == null ? ItemStack.EMPTY : WarriorEquipment.get(r, slot, p.registryAccess());
            Mob m = live(p);
            sb.append(slot.getName()).append('=').append(inRecord.isEmpty() ? "-" : inRecord.getItem())
                    .append(m == null ? "" : "/" + (m.getItemBySlot(slot).isEmpty() ? "-" : m.getItemBySlot(slot).getItem())).append(' ');
        }
        return sb.toString();
    }

    private static void invest(TreeNode node, int times) {
        for (int i = 0; i < times; i++) send(ServerboundCollectionEditPacket.Action.TREE_INVEST, node.id());
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 10 уровня, зомби с мечом в коллекции", p -> {
            p.server.setDifficulty(Difficulty.NORMAL, true);
            p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(),
                    "gamerule doMobSpawning false");
            p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 10);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.teleportTo(0.5, -60, 0.5);
            ShadowArmy army = ArmyManager.getArmy(p);
            army.clearCollection();
            Mob zombie = EntityType.ZOMBIE.create(p.serverLevel());
            zombie.moveTo(3, -60, 3, 0, 0);
            zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            Mob w = ShadowConversion.convert(zombie, p);
            zombie.discard();
            army.addTemporaryWarrior(w);
            army.saveToCollection(w);
            w.discard();
            recordId = army.getRecordsAsList().get(0).getId();
            ArmyManager.syncToClient(p);
        });
        r.expect("снаряжение перешло в запись, в облике его нет", 5, p -> {
            ShadowRecord rec = record(p);
            return WarriorEquipment.get(rec, EquipmentSlot.MAINHAND, p.registryAccess()).is(Items.IRON_SWORD)
                    && !rec.getSourceNbt().contains("HandItems");
        }, GrowthScenario::equipment);
        r.expect("в записи исходный моб, без двойного бонуса", 5,
                p -> Math.abs(record(p).getMaxHealth() - 20) < 0.01 && Math.abs(record(p).getAttackDamage() - 3) < 0.01,
                p -> "здоровье=" + record(p).getMaxHealth() + " урон=" + record(p).getAttackDamage());
        r.server("призвать из коллекции", p -> ArmyManager.getArmy(p).summonEliteAtPlayerId(recordId, p, p.position().add(3, 0, 0)));
        r.expect("призванный воин с мечом из записи", 20, p -> live(p) != null
                && live(p).getMainHandItem().is(Items.IRON_SWORD), GrowthScenario::equipment);

        // Дерево: 10 очков на 10 уровне, условия узлов проверяет сервер
        r.client("вложить очки (часть — запрещённые)", mc -> {
            invest(TreeNode.STRENGTH, 5);
            invest(TreeNode.LIFESTEAL, 1);
            invest(TreeNode.EXECUTE, 1);    // нужно Вампиризм 2 — отказ
            invest(TreeNode.VITALITY, 3);
            invest(TreeNode.PLATING, 1);    // нужно Живучесть 5 — отказ
            invest(TreeNode.SWIFTNESS, 2);  // второе очко — сверх 10, отказ
        });
        r.expect("дерево: условия и лимит очков", 40, p -> {
            ShadowRecord rec = record(p);
            return rec.getTreeRank(TreeNode.STRENGTH) == 5 && rec.getTreeRank(TreeNode.LIFESTEAL) == 1
                    && rec.getTreeRank(TreeNode.EXECUTE) == 0 && rec.getTreeRank(TreeNode.VITALITY) == 3
                    && rec.getTreeRank(TreeNode.PLATING) == 0 && rec.getTreeRank(TreeNode.SWIFTNESS) == 1
                    && rec.getTreeSpent() == 10;
        }, GrowthScenario::tree);
        r.expect("призванный воин получил прокачку", 10, p -> {
            Mob m = live(p);
            ShadowRecord rec = record(p);
            return m != null && Math.abs(m.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)
                    - com.moonDark.utils.StatsCalculator.calculateDamageForRecord(rec, p)) < 0.01
                    && m.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", "tree_swiftness")) != null;
        }, GrowthScenario::tree);
        r.server("уровень 20 — ещё 10 очков", p -> MonarchManager.setLevel(p, 20));
        r.waitTicks(5);
        r.client("панцирь после живучести 5", mc -> {
            invest(TreeNode.VITALITY, 2);
            invest(TreeNode.PLATING, 3);
            invest(TreeNode.LIFESTEAL, 1);
        });
        r.expect("панцирь даёт броню призванному", 40, p -> record(p).getTreeRank(TreeNode.PLATING) == 3
                && live(p) != null && live(p).getAttributeValue(Attributes.ARMOR) >= 5, GrowthScenario::tree);

        r.client("урон в окне = урон призванного", mc -> {
            ShadowRecord rec = com.moonDark.stats.ArmyManager.getClientArmy(mc.player).getFromCollection(recordId);
            double client = com.moonDark.utils.StatsCalculator.calculateDamageForRecord(rec, mc.player);
            double server = ScenarioRunner.onServer(mc.getSingleplayerServer(), p -> live(p).getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
            if (Math.abs(client - server) < 0.01) r.ok("урон в окне совпадает с призванным", String.format("%.2f", client));
            else r.fail("урон в окне совпадает с призванным", String.format("окно=%.2f воин=%.2f", client, server));
        });

        // Окна при разных масштабах интерфейса (окно 1920×1080)
        r.client("окно 1920×1080", mc -> {
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1920, 1080);
        });
        r.waitTicks(10);
        for (int scale = 1; scale <= 4; scale++) {
            int s = scale;
            r.client("коллекция, масштаб " + s, mc -> {
                mc.options.guiScale().set(s);
                mc.resizeDisplay();
                CollectionScreen screen = new CollectionScreen(recordId);
                mc.setScreen(screen);
            });
            r.waitTicks(15);
            r.shot("collection_gui" + s);
            r.client("развитие, масштаб " + s, mc -> mc.setScreen(new WarriorTreeScreen(recordId)));
            r.waitTicks(10);
            r.shot("tree_gui" + s);
        }
        r.client("масштаб авто", mc -> {
            mc.options.guiScale().set(0);
            mc.resizeDisplay();
        });

        // Снаряжение: окно открывает сервер, правки идут в запись и на призванного воина
        r.client("открыть снаряжение", mc -> {
            CollectionScreen screen = new CollectionScreen(recordId);
            mc.setScreen(screen);
            screen.openEquipment();
        });
        r.waitTicks(20);
        r.client("окно снаряжения открыто", mc -> {
            if (mc.screen instanceof WarriorEquipmentScreen) r.ok("окно снаряжения открывается", "");
            else r.fail("окно снаряжения открывается", "экран=" + mc.screen);
        });
        r.server("надеть нагрудник и шлем через окно", p -> {
            p.getInventory().add(new ItemStack(Items.IRON_CHESTPLATE));
            p.getInventory().add(new ItemStack(Items.DIAMOND_HELMET));
            if (!(p.containerMenu instanceof WarriorEquipmentMenu menu)) return;
            boolean headRejectsChest = !menu.getSlot(0).mayPlace(new ItemStack(Items.IRON_CHESTPLATE));
            if (!headRejectsChest) r.fail("шлем не принимает нагрудник", "");
            for (int i = WarriorEquipmentMenu.EQUIP_SLOTS; i < menu.slots.size(); i++) {
                if (menu.getSlot(i).getItem().is(Items.IRON_CHESTPLATE) || menu.getSlot(i).getItem().is(Items.DIAMOND_HELMET)) {
                    menu.quickMoveStack(p, i);
                }
            }
            menu.broadcastChanges();
        });
        r.waitTicks(10);
        r.shot("equipment");
        r.expect("снаряжение в записи и на воине", 10, p -> {
            ShadowRecord rec = record(p);
            Mob m = live(p);
            return WarriorEquipment.get(rec, EquipmentSlot.CHEST, p.registryAccess()).is(Items.IRON_CHESTPLATE)
                    && WarriorEquipment.get(rec, EquipmentSlot.HEAD, p.registryAccess()).is(Items.DIAMOND_HELMET)
                    && m != null && m.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE)
                    && !p.getInventory().contains(new ItemStack(Items.IRON_CHESTPLATE));
        }, GrowthScenario::equipment);
        r.client("закрыть снаряжение", mc -> {
            if (mc.screen != null) mc.screen.onClose();
        });
        r.waitTicks(10);
        r.client("возврат в коллекцию", mc -> {
            if (mc.screen instanceof CollectionScreen) r.ok("из снаряжения — обратно в коллекцию", "");
            else r.fail("из снаряжения — обратно в коллекцию", "экран=" + mc.screen);
            mc.setScreen(null);
        });

        // Сброс дерева и «Отпустить»: вещи возвращаются
        r.client("сбросить дерево", mc -> send(ServerboundCollectionEditPacket.Action.TREE_RESET, ""));
        r.expect("сброс дерева снимает прокачку", 20, p -> record(p).getTreeSpent() == 0 && live(p) != null
                && live(p).getAttribute(Attributes.ARMOR).getModifier(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", "tree_plating")) == null, GrowthScenario::tree);
        r.client("отпустить", mc -> send(ServerboundCollectionEditPacket.Action.RELEASE, ""));
        r.expect("снаряжение отпущенного вернулось игроку", 20, p -> record(p) == null
                        && p.getInventory().contains(new ItemStack(Items.IRON_SWORD))
                        && p.getInventory().contains(new ItemStack(Items.IRON_CHESTPLATE))
                        && p.getInventory().contains(new ItemStack(Items.DIAMOND_HELMET)),
                p -> "запись=" + (record(p) != null) + " инвентарь=" + p.getInventory().items.stream()
                        .filter(s -> !s.isEmpty()).map(s -> s.getItem().toString()).toList());

        // Тень-босс без полосы здоровья
        r.server("Иссушитель становится тенью", p -> {
            Mob boss = EntityType.WITHER.create(p.serverLevel());
            boss.moveTo(0.5, -55, 12.5, 0, 0);
            wither = ShadowConversion.convert(boss, p);
            boss.discard();
            ArmyManager.getArmy(p).addTemporaryWarrior(wither);
        });
        r.waitTicks(40);
        r.expect("у тени-босса нет полосы здоровья", 5, p -> {
            ServerBossEvent bar = bossBar(wither);
            return bar != null && !bar.isVisible(); // невидимая полоса игрокам не отправляется
        }, p -> {
            ServerBossEvent bar = bossBar(wither);
            return bar == null ? "полоса не найдена" : "видима=" + bar.isVisible() + " игроков=" + bar.getPlayers().size();
        });
        r.client("полоса на клиенте", mc -> {
            int bars = clientBars(mc);
            if (bars == 0) r.ok("на экране нет полосы босса", "");
            else r.fail("на экране нет полосы босса", "полос=" + bars);
        });
        r.server("убрать Иссушителя", p -> wither.discard());
    }

    private static ServerBossEvent bossBar(Mob mob) {
        for (Class<?> c = mob.getClass(); c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (ServerBossEvent.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        return (ServerBossEvent) f.get(mob);
                    } catch (ReflectiveOperationException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private static int clientBars(Minecraft mc) {
        try {
            Field f = net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");
            f.setAccessible(true);
            return ((java.util.Map<?, ?>) f.get(mc.gui.getBossOverlay())).size();
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }
}
