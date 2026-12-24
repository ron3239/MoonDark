package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.WarriorEquipment;
import com.moonDark.army.Warriors;
import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.client.gui.WarriorEquipmentScreen;
import com.moonDark.client.gui.PlayerTreeScreen;
import com.moonDark.network.ServerboundPlayerTreePacket;
import com.moonDark.player.MonarchStats;
import com.moonDark.player.tree.PlayerTreeNode;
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
    private static net.minecraft.world.phys.Vec3 beforeBlast;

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
        MonarchStats stats = MonarchManager.get(p);
        StringBuilder sb = new StringBuilder("уровень=").append(stats.getLevel()).append(" вложено=").append(stats.getTreeSpent());
        for (PlayerTreeNode n : PlayerTreeNode.values()) {
            if (stats.hasNode(n)) sb.append(' ').append(n.id());
        }
        sb.append(String.format(" | урон=%.2f здоровье=%.1f прочность=%.1f скорость=%.3f аура=%.0f",
                p.getAttributeValue(Attributes.ATTACK_DAMAGE), p.getMaxHealth(), p.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                p.getAttributeValue(Attributes.MOVEMENT_SPEED), p.getMaxAbsorption()));
        return sb.toString();
    }

    private static boolean hasModifier(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                       String id, double amount) {
        var m = p.getAttribute(attribute).getModifier(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", id));
        return m != null && Math.abs(m.amount() - amount) < 1e-6;
    }

    /** Сообщение над хотбаром (там пишет призыв). */
    /** Поставить курсор в точку интерфейса (координаты GUI), не двигая системный курсор. */
    static void cursor(Minecraft mc, double guiX, double guiY) {
        try {
            double k = mc.getWindow().getGuiScale();
            java.lang.reflect.Field x = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            java.lang.reflect.Field y = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, guiX * k);
            y.setDouble(mc.mouseHandler, guiY * k);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String actionBar(Minecraft mc) {
        try {
            Field f = net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");
            f.setAccessible(true);
            Object c = f.get(mc.gui);
            if (c != null) return ((net.minecraft.network.chat.Component) c).getString();
        } catch (ReflectiveOperationException ignored) {
        }
        return "";
    }

    private static void expectActionBar(ScenarioRunner r, String name, String key, Object... args) {
        r.client(name, mc -> {
            String want = net.minecraft.network.chat.Component.translatable(key, args).getString();
            String got = actionBar(mc);
            if (got.equals(want)) r.ok(name, got);
            else r.fail(name, "ждали «" + want + "», над хотбаром «" + got + "»");
        });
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

    /** Изучить узлы по очереди, как из окна развития. */
    private static void learn(String... ids) {
        for (String id : ids) PacketDistributor.sendToServer(new ServerboundPlayerTreePacket(id));
    }

    private static PlayerTreeNode node(String id) {
        return java.util.Objects.requireNonNull(PlayerTreeNode.byId(id), id);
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
                    && (rec.getSourceNbt() == null || !rec.getSourceNbt().contains("HandItems"));
        }, GrowthScenario::equipment);
        r.expect("в записи исходный моб, без двойного бонуса", 5,
                p -> Math.abs(record(p).getMaxHealth() - 20) < 0.01 && Math.abs(record(p).getAttackDamage() - 3) < 0.01,
                p -> "здоровье=" + record(p).getMaxHealth() + " урон=" + record(p).getAttackDamage());
        r.server("призвать из коллекции", p -> ArmyManager.getArmy(p).summonEliteAtPlayerId(recordId, p, p.position().add(3, 0, 0)));
        r.expect("призванный воин с мечом из записи", 20, p -> live(p) != null
                && live(p).getMainHandItem().is(Items.IRON_SWORD), GrowthScenario::equipment);

        // Дерево развития: без Ауры открыты обычные ветви, узлы ауры скрыты
        r.client("ветвь до пробуждения Ауры", mc -> learn("aura_capacity_1", "dense_aura", "health_1"));
        r.waitTicks(5);
        r.expect("без Ауры изучается обычный узел, но не узлы ауры", 5, p -> MonarchManager.get(p).getTreeSpent() == 1
                && MonarchManager.get(p).hasNode(node("health_1")), GrowthScenario::tree);
        r.client("окно до пробуждения", mc -> mc.setScreen(new PlayerTreeScreen()));
        r.waitTicks(10);
        r.shot("tree_asleep");
        r.server("Ядро ауры в руке", p -> p.getInventory().setItem(p.getInventory().selected, new ItemStack(com.moonDark.item.Items.AURA_CORE.get())));
        r.waitTicks(5);
        r.client("ПКМ Ядром ауры", mc -> {
            mc.setScreen(null);
            mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        r.expect("Аура пробуждена, ядро израсходовано", 20, p -> MonarchManager.get(p).hasNode(PlayerTreeNode.AURA)
                && p.getMainHandItem().isEmpty(), GrowthScenario::tree);
        // 10 очков на 10 уровне: 9 за уровни и 1 за десятый
        r.client("изучить узлы (часть — запрещённые)", mc -> learn("armor_1", "damage_1", "damage_1", "damage_2", "damage_3", "attack_speed_1", "damage_5",
                "health_1", "health_2", "health_3", "armor_1", "regen_1", "health_4", "health_5"));
        r.expect("дерево: порядок, один узел — одно изучение, лимит очков", 40, p -> {
            MonarchStats st = MonarchManager.get(p);
            return st.getTreeSpent() == 10 && st.hasNode(node("damage_3")) && !st.hasNode(node("damage_5")) && st.hasNode(node("attack_speed_1"))
                    && st.hasNode(node("health_4")) && st.hasNode(node("armor_1")) && st.hasNode(node("regen_1")) && !st.hasNode(node("health_5"));
        }, GrowthScenario::tree);
        r.expect("прибавки дерева на игроке", 30, p -> hasModifier(p, Attributes.ATTACK_DAMAGE, "tree_strength", 0.09)
                && hasModifier(p, Attributes.ATTACK_SPEED, "tree_ferocity", 0.04)
                && hasModifier(p, Attributes.MAX_HEALTH, "tree_vitality", 1.0)
                && hasModifier(p, Attributes.ARMOR_TOUGHNESS, "tree_toughness", 0.5), GrowthScenario::tree);
        r.server("уровень 20 — ещё 11 очков", p -> MonarchManager.setLevel(p, 20));
        r.waitTicks(5);
        r.client("ещё узлы", mc -> learn("move_speed_1", "move_speed_2", "cooldown_1", "aura_capacity_1", "armor_2", "dense_aura",
                "aura_capacity_2", "dense_aura", "domain", "health_5"));
        r.expect("перемычка после обоих родителей, на «Владения» очков не хватило", 40, p -> {
            MonarchStats st = MonarchManager.get(p);
            return st.getTreeSpent() == 19 && st.hasNode(node("dense_aura")) && !st.hasNode(PlayerTreeNode.DOMAIN)
                    && hasModifier(p, Attributes.MAX_ABSORPTION, "tree_deep_aura", 4.0)
                    && hasModifier(p, Attributes.MOVEMENT_SPEED, "tree_swiftness", 0.06)
                    && Math.abs(com.moonDark.player.tree.PlayerTree.cooldownMultiplier(p) - 0.92) < 1e-6;
        }, GrowthScenario::tree);
        r.client("окно развития знает вложения", mc -> {
            PlayerTreeScreen screen = new PlayerTreeScreen();
            mc.setScreen(screen);
            if (screen.stats().getTreeSpent() == 19 && screen.stats().getLevel() == 20) r.ok("окно развития знает вложения", "19 из 21");
            else r.fail("окно развития знает вложения", "вложено=" + screen.stats().getTreeSpent() + " уровень=" + screen.stats().getLevel());
            mc.setScreen(null);
        });
        r.server("смерть сохраняет дерево", p -> p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE));
        r.waitTicks(20);
        r.client("возрождение", mc -> mc.player.respawn());
        r.waitTicks(3);
        r.client("сразу после возрождения клиент знает класс, коллекцию и HUD", mc -> {
            boolean cls = PlayerClasses.getClient(mc.player) == PlayerClass.MONARCH;
            boolean army = ArmyManager.getClientArmy(mc.player).getFromCollection(recordId) != null;
            int field = com.moonDark.client.ClientHooks.hudFieldWarriors();
            String name = "сразу после возрождения клиент знает класс, коллекцию и HUD";
            if (cls && army && field == 0) r.ok(name, "воинов на поле=" + field);
            else r.fail(name, "класс=" + cls + " коллекция=" + army + " на поле=" + field);
        });
        r.expect("после возрождения дерево и прибавки на месте", 40, p -> p.isAlive() && MonarchManager.get(p).getTreeSpent() == 19
                && MonarchManager.get(p).hasNode(PlayerTreeNode.AURA)
                && hasModifier(p, Attributes.ARMOR_TOUGHNESS, "tree_toughness", 1.0), GrowthScenario::tree);
        r.expect("смерть владельца: воин ушёл с поля и восстанавливается", 5, p -> live(p) == null && !record(p).isReady()
                        && record(p).getCooldownTicks() > 20 * 60,
                p -> "на поле=" + (live(p) != null) + " КД=" + record(p).getCooldownTicks() + " тиков");
        r.server("назад на площадку", p -> p.teleportTo(0.5, -60, 0.5));

        // Сообщения призыва: одно на нажатие
        r.server("призыв, пока воин восстанавливается", p -> ArmyManager.getArmy(p).summonAllEliteAtPlayer(p));
        r.waitTicks(2);
        r.client("сообщение: восстанавливаются", mc -> {
            String want = net.minecraft.network.chat.Component.translatable("message.moon_dark.summon.cooldown", " ").getString().split(" ")[0];
            String got = actionBar(mc);
            if (got.startsWith(want)) r.ok("сообщение «воины восстанавливаются»", got);
            else r.fail("сообщение «воины восстанавливаются»", "над хотбаром «" + got + "»");
        });
        r.server("перезарядка снята, призыв", p -> {
            record(p).clearCooldown();
            ArmyManager.getArmy(p).summonAllEliteAtPlayer(p);
        });
        r.waitTicks(2);
        expectActionBar(r, "сообщение «призвано 1»", "message.moon_dark.summon.done", 1);
        r.server("призыв ещё раз", p -> ArmyManager.getArmy(p).summonAllEliteAtPlayer(p));
        r.waitTicks(2);
        expectActionBar(r, "сообщение «все воины на поле»", "message.moon_dark.summon.all_on_field");
        // Снаряжение: меч и нагрудник должны менять урон и броню в окне коллекции (Правки 5)
        r.server("выдать меч и нагрудник", p -> {
            ShadowRecord rec = record(p);
            com.moonDark.army.WarriorEquipment.set(rec, net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD), p.registryAccess());
            com.moonDark.army.WarriorEquipment.set(rec, net.minecraft.world.entity.EquipmentSlot.CHEST,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE), p.registryAccess());
            com.moonDark.army.WarriorEquipment.applyTo(live(p), rec);
            ArmyManager.syncToClient(p);
        });
        r.waitTicks(5);
        r.client("броня в окне = броня призванного", mc -> {
            ShadowRecord rec = com.moonDark.stats.ArmyManager.getClientArmy(mc.player).getFromCollection(recordId);
            double gear = com.moonDark.army.WarriorEquipment.bonus(rec, Attributes.ARMOR, mc.level.registryAccess());
            double client = rec.getArmor() + gear;
            double server = ScenarioRunner.onServer(mc.getSingleplayerServer(), p -> live(p).getAttributeValue(Attributes.ARMOR));
            if (gear >= 6 && Math.abs(client - server) < 0.01) r.ok("нагрудник виден в броне окна", String.format("%.1f (+%.0f)", client, gear));
            else r.fail("нагрудник виден в броне окна", String.format("окно=%.1f (+%.1f) воин=%.1f", client, gear, server));
        });
        r.client("урон в окне = урон призванного", mc -> {
            ShadowRecord rec = com.moonDark.stats.ArmyManager.getClientArmy(mc.player).getFromCollection(recordId);
            // Окно показывает базу + снаряжение, у призванного — итог атрибута (база + оружие)
            double client = com.moonDark.utils.StatsCalculator.calculateDamageForRecord(rec, mc.player)
                    + com.moonDark.army.WarriorEquipment.bonus(rec, Attributes.ATTACK_DAMAGE, mc.level.registryAccess());
            double server = ScenarioRunner.onServer(mc.getSingleplayerServer(), p -> live(p).getAttributeValue(Attributes.ATTACK_DAMAGE));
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
            r.client("развитие, масштаб " + s, mc -> mc.setScreen(new PlayerTreeScreen()));
            r.waitTicks(10);
            r.shot("tree_gui" + s);
        }
        // Русский язык: строки длиннее английских — проверить, что всё влезает
        r.client("русский язык", mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
        r.client("коллекция без выбора, ru", mc -> mc.setScreen(new CollectionScreen()));
        r.waitTicks(10);
        r.shot("collection_ru_empty");
        r.client("коллекция, ru", mc -> mc.setScreen(new CollectionScreen(recordId)));
        r.waitTicks(10);
        r.shot("collection_ru");
        r.client("развитие, ru", mc -> mc.setScreen(new PlayerTreeScreen()));
        r.waitTicks(10);
        r.shot("tree_ru");
        // Подсказки узлов: самая длинная — у запертого узла с требованием
        for (PlayerTreeNode node : new PlayerTreeNode[]{PlayerTreeNode.AURA, PlayerTreeNode.SLASHES, node("health_4"), node("banner"), PlayerTreeNode.DOMAIN}) {
            r.client("подсказка " + node.id(), mc -> {
                if (mc.screen instanceof PlayerTreeScreen screen) {
                    screen.focus(node, 1);
                    double[] c = screen.nodeCenter(node);
                    cursor(mc, c[0], c[1]);
                }
            });
            r.waitTicks(5);
            r.shot("tree_ru_tip_" + node.id());
        }
        // Правки 8: на 100 уровне дерево собирается целиком — снимок заполненного дерева
        r.server("дерево целиком на 100 уровне", p -> {
            MonarchManager.setLevel(p, 100);
            MonarchStats st = MonarchManager.get(p);
            boolean more = true;
            while (more) {
                more = false;
                for (PlayerTreeNode n : PlayerTreeNode.values()) {
                    if (com.moonDark.player.tree.PlayerTree.state(st, n) == com.moonDark.player.tree.PlayerTree.State.AVAILABLE) {
                        st.learnNode(n);
                        more = true;
                    }
                }
            }
            com.moonDark.player.tree.PlayerTree.apply(p);
            if (com.moonDark.player.tree.PlayerTree.freePoints(st) == 0 && st.getTreeSpent() == PlayerTreeNode.fullCost())
                r.ok("всё дерево на 100 уровне", st.getTreeSpent() + " очков");
            else r.fail("всё дерево на 100 уровне", "вложено " + st.getTreeSpent() + ", свободно " + com.moonDark.player.tree.PlayerTree.freePoints(st));
        });
        r.waitTicks(30);
        r.client("развитие, всё дерево", mc -> {
            PlayerTreeScreen screen = new PlayerTreeScreen();
            mc.setScreen(screen);
            screen.overview();
            cursor(mc, 1, 1);
        });
        r.waitTicks(10);
        r.shot("tree_full");
        r.client("развитие, центр крупно", mc -> ((PlayerTreeScreen) mc.screen).focus(PlayerTreeNode.AURA, 1.3F));
        r.waitTicks(4);
        r.shot("tree_full_centre");
        r.client("подсказка вершины", mc -> {
            if (mc.screen instanceof PlayerTreeScreen screen) {
                double[] c = screen.nodeCenter(PlayerTreeNode.AURA);
                cursor(mc, c[0], c[1]);
            }
        });
        r.waitTicks(5);
        r.shot("tree_full_tip_aura");
        r.client("HUD, ru", mc -> {
            mc.setScreen(null);
            cursor(mc, 0, 0);
        });
        r.waitTicks(10);
        r.shot("hud_ru");
        r.client("радиальное меню, ru", mc -> mc.setScreen(new com.moonDark.client.gui.ArmyRadialScreen()));
        r.waitTicks(5);
        r.client("навести на приказ", mc -> cursor(mc, mc.getWindow().getGuiScaledWidth() / 2.0 + 90, mc.getWindow().getGuiScaledHeight() / 2.0));
        r.waitTicks(5);
        r.shot("radial_ru");
        r.client("снаряжение, ru", mc -> {
            CollectionScreen screen = new CollectionScreen(recordId);
            mc.setScreen(screen);
            screen.openEquipment();
        });
        r.waitTicks(20);
        r.shot("equipment_ru");
        r.client("английский язык", mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.getLanguageManager().setSelected("en_us");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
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

        // Сброс дерева игрока и «Отпустить»: вещи возвращаются
        r.client("сбросить дерево", mc -> PacketDistributor.sendToServer(ServerboundPlayerTreePacket.reset()));
        r.expect("сброс дерева снимает прибавки", 20, p -> MonarchManager.get(p).getTreeSpent() == PlayerTreeNode.DOMAIN.cost()
                && p.getAttribute(Attributes.ARMOR_TOUGHNESS).getModifier(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", "tree_toughness")) == null, GrowthScenario::tree);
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
        r.repeat("головы Иссушителя не целятся во владельца", 120, p -> {
            for (int head = 1; head <= 2; head++) {
                if (((net.minecraft.world.entity.boss.wither.WitherBoss) wither).getAlternativeTarget(head) == p.getId()) {
                    r.fail("головы Иссушителя не целятся во владельца", "голова " + head + " на тике " + r.ticks());
                    return true;
                }
            }
            if (r.ticks() >= 110) r.ok("головы Иссушителя не целятся во владельца", "110 тиков");
            return r.ticks() >= 110;
        });
        r.server("череп теневого Иссушителя взрывается у ног владельца", p -> {
            p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            beforeBlast = p.position();
            var skull = new net.minecraft.world.entity.projectile.WitherSkull(p.level(), wither, net.minecraft.world.phys.Vec3.ZERO);
            skull.moveTo(p.getX() + 0.8, p.getY() + 0.5, p.getZ());
            p.level().explode(skull, p.getX() + 0.8, p.getY() + 0.5, p.getZ(), 1.0F, false,
                    net.minecraft.world.level.Level.ExplosionInteraction.NONE);
            skull.discard();
        });
        r.expect("взрыв своего черепа не отбрасывает владельца", 3, p -> p.position().distanceTo(beforeBlast) < 0.05
                        && p.getDeltaMovement().horizontalDistance() < 0.01,
                p -> String.format("сдвиг=%.2f скорость=%.2f", p.position().distanceTo(beforeBlast), p.getDeltaMovement().horizontalDistance()));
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
