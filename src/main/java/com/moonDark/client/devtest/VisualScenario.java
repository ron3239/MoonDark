package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.client.gui.ArmyRadialScreen;
import com.moonDark.client.gui.CollectionScreen;
import com.moonDark.client.gui.PlayerTreeScreen;
import com.moonDark.client.gui.WarriorEquipmentScreen;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.menu.WarriorEquipmentMenu;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftEntity;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Сценарий {@code visual}: витрина визуального аудита — одни и те же снимки окон, HUD, мобов Цитадели и
 * табличек разлома на любой ветке, чтобы сравнивать варианты оформления. Проверок почти нет.
 */
final class VisualScenario {

    private static final int Y = -60;
    private static final String[] ARMY = {"minecraft:zombie", "minecraft:husk", "minecraft:vindicator", "minecraft:skeleton", "minecraft:evoker",
            "minecraft:iron_golem", "minecraft:witch", "moon_dark:klinkovik", "moon_dark:snayper", "moon_dark:porshnevoy_taran", "moon_dark:remontny_avtomat"};
    private static final String[] MOBS = {"klinkovik", "topornik", "snayper", "remontny_avtomat", "porshnevoy_taran", "komandor_avtomat", "strazh_citadeli"};

    private VisualScenario() {
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static void fly(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.connection.teleport(x, y, z, yaw, pitch);
    }

    private static Mob mob(ServerPlayer p, String id, double x, double z, float yaw) {
        Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).create(p.serverLevel());
        mob.moveTo(x, Y, z, yaw, 0);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        return mob;
    }

    static void build(ScenarioRunner r) {
        r.client("русский язык", mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
        r.server("Монарх, войско разных классов", p -> {
            command(p, "difficulty normal");
            command(p, "gamerule doMobSpawning false");
            command(p, "gamerule doDaylightCycle false");
            command(p, "time set 4000");
            command(p, "weather clear 1000000");
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 40);
            PlayerTree.grant(p, PlayerTreeNode.AURA, PlayerTreeNode.byId("health_1"), PlayerTreeNode.byId("health_2"), PlayerTreeNode.byId("damage_1"));
            p.setGameMode(GameType.CREATIVE);
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            p.getInventory().add(new ItemStack(Items.NETHERITE_SWORD));
            p.teleportTo(0.5, Y, 0.5);
            ShadowArmy army = ArmyManager.getArmy(p);
            army.clearCollection();
            for (String id : ARMY) {
                Mob source = mob(p, id, 3, 3, 0);
                if (id.equals("minecraft:zombie")) {
                    source.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    source.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                }
                Mob w = ShadowConversion.convert(source, p);
                source.discard();
                if (w == null) continue;
                army.addTemporaryWarrior(w);
                army.saveToCollection(w);
                w.discard();
            }
            ArmyManager.syncToClient(p);
        });
        r.waitTicks(20);

        // ===== Окна =====
        r.client("коллекция", mc -> {
            CollectionScreen screen = new CollectionScreen();
            mc.setScreen(screen);
            screen.select(0);
        });
        r.waitTicks(10);
        r.shot("collection");
        r.client("коллекция: последний воин", mc -> {
            CollectionScreen screen = (CollectionScreen) mc.screen;
            screen.select(screen.recordCount() - 1);
        });
        r.waitTicks(5);
        r.shot("collection_last");
        r.client("снаряжение", mc -> {
            CollectionScreen screen = (CollectionScreen) mc.screen;
            screen.select(0);
            screen.openEquipment();
        });
        r.waitTicks(20);
        r.client("навести на нагрудник", mc -> {
            if (!(mc.screen instanceof WarriorEquipmentScreen screen)) {
                r.fail("окно снаряжения", String.valueOf(mc.screen));
                return;
            }
            for (Slot slot : screen.getMenu().slots) {
                if (slot.index >= WarriorEquipmentMenu.EQUIP_SLOTS && slot.getItem().is(Items.DIAMOND_CHESTPLATE)) {
                    GrowthScenario.cursor(mc, screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
                }
            }
        });
        r.waitTicks(3);
        r.shot("equipment");
        r.client("дерево", mc -> {
            mc.player.closeContainer();
            GrowthScenario.cursor(mc, 0, 0);
            mc.setScreen(new PlayerTreeScreen());
        });
        r.waitTicks(10);
        r.shot("tree");
        r.client("дерево ближе", mc -> ((PlayerTreeScreen) mc.screen).focus(PlayerTreeNode.byId("health_3"), 1.6F));
        r.waitTicks(3);
        r.shot("tree_close");
        r.client("подсказка узла", mc -> {
            PlayerTreeScreen screen = (PlayerTreeScreen) mc.screen;
            screen.focus(PlayerTreeNode.SLASHES, 1F);
            double[] at = screen.nodeCenter(PlayerTreeNode.SLASHES);
            GrowthScenario.cursor(mc, at[0], at[1]);
        });
        r.waitTicks(3);
        r.shot("tree_tip");
        r.client("HUD", mc -> {
            mc.setScreen(null);
            mc.gui.getChat().clearMessages(false);
        });
        r.server("на светлом фоне", p -> {
            command(p, "fill -20 -61 -20 20 -61 20 snow_block");
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.connection.teleport(0.5, Y, 0.5, 0, 35);
            ArmyManager.getArmy(p).summonAllEliteAtPlayer(p);
        });
        r.waitTicks(100);
        r.shot("hud");
        r.client("колесо приказов", mc -> {
            mc.setScreen(new ArmyRadialScreen());
            GrowthScenario.cursor(mc, mc.getWindow().getGuiScaledWidth() / 2.0 + 60, mc.getWindow().getGuiScaledHeight() / 2.0);
        });
        r.waitTicks(3);
        r.shot("radial");
        r.client("закрыть", mc -> {
            mc.setScreen(null);
            GrowthScenario.cursor(mc, 0, 0);
        });

        // ===== Мобы Цитадели: обычные и взломанные =====
        r.server("строй мобов", p -> {
            ArmyManager.getArmy(p).returnAllEliteToCollection();
            p.setGameMode(GameType.CREATIVE);
            for (int side = 0; side < 2; side++) {
                double x = 60.5 + side * 60;
                command(p, String.format("fill %d -61 -10 %d -61 20 gray_concrete", (int) x - 14, (int) x + 14));
                double at = x - 11;
                for (String id : MOBS) {
                    Mob mob = mob(p, "moon_dark:" + id, 0, 0, 0);
                    at += mob.getBbWidth() / 2 + 0.6;
                    mob.moveTo(at, Y, 0, 0, 0);
                    at += mob.getBbWidth() / 2 + 0.6;
                    if (side == 1) mob.setData(ShadowMark.MARK, true);
                    p.serverLevel().addFreshEntity(mob);
                }
            }
            fly(p, 58, Y + 1.2, 10.5, 180, 3);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        for (int side = 0; side < 2; side++) {
            String name = side == 0 ? "mobs" : "mobs_shadow";
            double x = 60.5 + side * 60;
            r.server("общий вид", p -> fly(p, x - 2, Y + 1.2, 10.5, 180, 3));
            r.waitTicks(25);
            r.shot(name);
            r.server("слева ближе", p -> fly(p, x - 6.5, Y + 0.6, 5.2, 180, 3));
            r.waitTicks(10);
            r.shot(name + "_left");
            r.server("справа ближе", p -> fly(p, x + 1.5, Y + 1.4, 7.5, 180, 0));
            r.waitTicks(10);
            r.shot(name + "_right");
        }

        // ===== Таблички разлома: 40 уровень, стадии ниже, на одну выше и намного выше =====
        r.server("три разлома", p -> {
            String[] stages = {"scratch", "chasm", "abyss"};
            MonarchManager.setLevel(p, 40);
            for (int i = 0; i < 3; i++) {
                fly(p, 200.5 + i * 9, Y, -4, 0, 0);
                command(p, "md rift spawn castellan " + stages[i] + " " + (i * 2 + 1));
            }
            fly(p, 209.5, Y + 1, 20, 180, -8);
        });
        r.waitTicks(30);
        r.shot("rift_far");
        for (int d : new int[]{9, 3}) {
            r.server("ближе: " + d, p -> {
                Entity rift = p.serverLevel().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(60)).stream()
                        .min(java.util.Comparator.comparingDouble(e -> Math.abs(e.getX() - 209.5))).orElseThrow();
                fly(p, rift.getX(), Y + 1, rift.getZ() + d, 180, d < 5 ? -55 : -25);
            });
            r.waitTicks(15);
            r.shot("rift_" + d);
        }
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.client("готово", mc -> r.ok("витрина снята", ""));
    }
}
