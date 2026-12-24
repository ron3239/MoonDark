package com.moonDark.client.devtest;

import com.moonDark.ability.slash.SlashEntity;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.StorageGateBlock;
import com.moonDark.block.StorageGateBlockEntity;
import com.moonDark.block.StorageGateStructure;
import com.moonDark.block.ThemeBlocks;
import com.moonDark.compat.jei.JeiBridge;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.item.Items;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.structure.LootCacheBlockEntity;
import com.moonDark.structure.SpawnPointBlockEntity;
import com.moonDark.structure.StructureConstructorBlockEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Сценарий {@code edits}: новое из правок 4 на снимках — блоки тем, Врата Склада, Конструктор, Тайник,
 * Точка моба, рецепты JEI, предметы, «Разрезы» во всех видах и настоящим ударом.
 */
final class EditsScenario {

    private EditsScenario() {
    }

    private static final int Y = -60;
    private static final BlockPos GATE = new BlockPos(140, Y, 0), BUILD = new BlockPos(180, Y, 0);
    private static final List<Mob> targets = new ArrayList<>();

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static void look(ServerPlayer p, double x, double y, double z, Vec3 at) {
        double dx = at.x - x, dy = at.y - (y + p.getEyeHeight()), dz = at.z - z;
        p.connection.teleport(x, y, z, (float) Math.toDegrees(Math.atan2(-dx, dz)),
                (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    /** ПКМ по блоку, как рукой игрока. */
    private static void click(Minecraft mc, BlockPos pos) {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    private static void screen(ScenarioRunner r, String shot, String kind) {
        r.waitTicks(12);
        r.client("окно " + shot, mc -> {
            String got = mc.screen == null ? "нет" : mc.screen.getClass().getSimpleName();
            if (got.equals(kind)) r.ok("окно " + shot, got);
            else r.fail("окно " + shot, "ждали " + kind + ", открыто: " + got);
        });
        r.shot(shot);
    }

    private static void sync(BlockEntity be) {
        be.setChanged();
        be.getLevel().sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_ALL);
    }

    static void build(ScenarioRunner r) {
        r.client("русский язык", mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
        r.server("Монарх 100 уровня в креативе", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            PlayerTree.grant(p, PlayerTreeNode.AURA, PlayerTreeNode.DOMAIN, PlayerTreeNode.SLASHES);
            p.setGameMode(GameType.CREATIVE);
            command(p, "difficulty normal");
            command(p, "gamerule doMobSpawning false");
            command(p, "gamerule doDaylightCycle false");
            command(p, "time set 4000");
            command(p, "weather clear 1000000");
        });

        // ===== Блоки тем: пять рядов по 16 форм, лицом к камере =====
        r.server("витрина блоков", p -> {
            p.teleportTo(100.5, Y, 14.5);
            var level = p.serverLevel();
            int row = 0;
            for (ThemeBlocks.Theme theme : ThemeBlocks.Theme.values()) {
                int col = 0;
                for (ThemeBlocks.Form form : ThemeBlocks.Form.values()) {
                    level.setBlock(new BlockPos(93 + col, Y + row, -row), ThemeBlocks.get(theme, form).defaultBlockState(), Block.UPDATE_CLIENTS);
                    col++;
                }
                for (int i = 0; i < 16; i++) for (int y = 0; y < row; y++) {
                    level.setBlock(new BlockPos(93 + i, Y + y, -row), Blocks.GRAY_CONCRETE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                row++;
            }
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            look(p, 97, Y + 4, 6.5, new Vec3(97, Y + 2.2, -2));
        });
        r.waitTicks(25);
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(2);
        r.shot("blocks_left");
        r.server("правая половина", p -> look(p, 105, Y + 4, 6.5, new Vec3(105, Y + 2.2, -2)));
        r.waitTicks(10);
        r.shot("blocks_right");
        r.server("ночь: светящиеся блоки", p -> {
            command(p, "time set 18000");
            look(p, 101, Y + 5, 9.5, new Vec3(101, Y + 2, -2));
        });
        r.waitTicks(15);
        r.shot("blocks_night");
        r.client("интерфейс", mc -> mc.options.hideGui = false);

        // ===== Врата Склада =====
        r.server("ядро Врат, склад с запасами", p -> {
            command(p, "time set 4000");
            p.serverLevel().setBlock(GATE, ModBlocks.STORAGE_GATE.get().defaultBlockState().setValue(StorageGateBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
            ((StorageGateBlockEntity) p.serverLevel().getBlockEntity(GATE)).setOwner(p);
            DomainManager.Plot plot = DomainManager.get(p.server).plotFor(p.getUUID());
            for (DomainResource res : DomainResource.values()) plot.storage.add(res, 300, Long.MAX_VALUE);
            DomainLogic.changed(p.server, plot);
            look(p, 140.5, Y, 5.5, new Vec3(140.5, Y + 1.8, 0.5));
        });
        r.waitTicks(25);
        r.client("показать схему", mc -> com.moonDark.client.TransmitterGhost.toggle(GATE));
        r.waitTicks(5);
        r.shot("gate_ghost");
        r.client("убрать схему", mc -> com.moonDark.client.TransmitterGhost.toggle(GATE));
        r.client("ПКМ по недостроенным Вратам", mc -> click(mc, GATE));
        screen(r, "gate_assembly", "StorageGateScreen");
        r.server("достроить арку", p -> StorageGateStructure.build(p.level(), GATE, Direction.SOUTH));
        r.client("закрыть окно", mc -> mc.setScreen(null));
        for (float at : new float[]{0.2F, 0.45F, 0.7F}) {
            r.expect("Портал раскрылся на " + at, 60, p -> Minecraft.getInstance().level.getBlockEntity(GATE) instanceof StorageGateBlockEntity be && be.veil >= at, p -> "");
            r.shot("gate_opening_" + (int) (at * 100));
        }
        r.waitTicks(30);
        r.client("ПКМ по собранным Вратам", mc -> click(mc, GATE));
        r.waitTicks(10);
        r.client("выбрать три предмета колёсиком, один снять", mc -> {
            int sx = (mc.screen.width - 194) / 2 + 9 + 11, sy = (mc.screen.height - 204) / 2 + 40 + 11;
            for (int i : new int[]{0, 2, 3, 2, 9}) mc.screen.mouseClicked(sx + i % 8 * 22, sy + i / 8 * 22, 2);
        });
        r.expect("Врата помнят три выбранных", 40, p -> ((StorageGateBlockEntity) p.serverLevel().getBlockEntity(GATE)).exports().size() == 3,
                p -> ((StorageGateBlockEntity) p.serverLevel().getBlockEntity(GATE)).exports().toString());
        screen(r, "gate_storage", "StorageGateScreen");
        r.client("закрыть", mc -> mc.setScreen(null));
        r.waitTicks(15);
        r.shot("gate_formed");

        // ===== Инструменты данжей =====
        r.server("Конструктор, Тайник, Точка моба", p -> {
            var level = p.serverLevel();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 4; y++) {
                boolean wall = x == 0 || z == 0 || x == 4 || y == 0;
                if (wall) level.setBlock(BUILD.offset(2 + x, y, -6 + z), ThemeBlocks.get(ThemeBlocks.Theme.CITADEL, ThemeBlocks.Form.BRICKS).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(BUILD, ModBlocks.STRUCTURE_CONSTRUCTOR.get().defaultBlockState(), Block.UPDATE_ALL);
            StructureConstructorBlockEntity c = (StructureConstructorBlockEntity) level.getBlockEntity(BUILD);
            c.name = "dungeon:crypt/hall";
            c.offset = new BlockPos(2, 0, -6);
            c.size = new Vec3i(5, 4, 5);
            sync(c);
            level.setBlock(BUILD.offset(4, 1, -4), ModBlocks.LOOT_CACHE.get().defaultBlockState(), Block.UPDATE_ALL);
            LootCacheBlockEntity cache = (LootCacheBlockEntity) level.getBlockEntity(BUILD.offset(4, 1, -4));
            cache.table = "dungeon:crypt/chest";
            cache.items().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            cache.items().setItem(1, new ItemStack(Items.VOID_PEARL.get(), 1));
            sync(cache);
            level.setBlock(BUILD.offset(5, 1, -3), ModBlocks.SPAWN_POINT.get().defaultBlockState(), Block.UPDATE_ALL);
            SpawnPointBlockEntity spawn = (SpawnPointBlockEntity) level.getBlockEntity(BUILD.offset(5, 1, -3));
            spawn.setMob(EntityType.WITHER_SKELETON);
            sync(spawn);
            look(p, BUILD.getX() + 3.5, Y + 2, 4.5, new Vec3(BUILD.getX() + 3.5, Y + 1, -3));
        });
        r.waitTicks(30);
        r.shot("tools_world");
        r.server("подойти к инструментам", p -> look(p, BUILD.getX() + 3.5, Y + 2, BUILD.getZ() + 0.5, new Vec3(BUILD.getX() + 3.5, Y + 1, -3)));
        r.waitTicks(10);
        r.client("ПКМ по Конструктору", mc -> click(mc, BUILD));
        screen(r, "tools_constructor", "ConstructorScreen");
        r.client("ПКМ по Тайнику", mc -> {
            mc.setScreen(null);
            click(mc, BUILD.offset(4, 1, -4));
        });
        screen(r, "tools_loot_cache", "LootCacheScreen");
        r.client("ПКМ по Точке моба", mc -> {
            mc.player.closeContainer();
            click(mc, BUILD.offset(5, 1, -3));
        });
        screen(r, "tools_spawn_point", "SpawnPointScreen");
        r.client("закрыть окно", mc -> mc.setScreen(null));

        // ===== JEI =====
        ItemStack[] shown = {new ItemStack(ModBlocks.STORAGE_GATE.get()), new ItemStack(ModBlocks.TRANSMITTER.get()),
                new ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE), new ItemStack(net.minecraft.world.item.Items.DIAMOND)};
        String[] names = {"jei_gate", "jei_altar", "jei_forge", "jei_transmute"};
        for (int i = 0; i < shown.length; i++) {
            int k = i;
            r.client("рецепты " + names[i], mc -> {
                mc.setScreen(null);
                JeiBridge.open(shown[k], false);
            });
            screen(r, names[i], "RecipesGui");
        }
        // Ядро ауры выдают только команда и творческий режим: рецепта нет
        r.client("рецепт Ядра ауры", mc -> {
            mc.setScreen(null);
            JeiBridge.open(new ItemStack(Items.AURA_CORE.get()), false);
        });
        r.waitTicks(10);
        r.client("у Ядра ауры нет рецепта", mc -> {
            if (mc.screen == null) r.ok("у Ядра ауры нет рецепта", "");
            else r.fail("у Ядра ауры нет рецепта", mc.screen.getClass().getSimpleName());
        });
        r.client("применение ядра Врат", mc -> {
            mc.setScreen(null);
            JeiBridge.open(shown[0], true);
        });
        screen(r, "jei_gate_multiblock", "RecipesGui");
        for (String category : new String[]{"forge", "transmute", "multiblock"}) {
            r.client("раздел " + category, mc -> {
                mc.setScreen(null);
                if (!JeiBridge.openCategory(category)) r.fail("раздел " + category, "нет такого раздела");
            });
            screen(r, "jei_category_" + category, "RecipesGui");
        }
        r.client("закрыть JEI", mc -> mc.setScreen(null));

        // ===== Предметы =====
        r.server("предметы в хотбаре", p -> {
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.MOONDARK_SWORD.get()));
            p.getInventory().setItem(1, new ItemStack(Items.MALHOR_DUST.get()));
            p.getInventory().setItem(2, new ItemStack(Items.AURA_CORE.get()));
            p.getInventory().setItem(3, new ItemStack(ModBlocks.STORAGE_GATE.get()));
            p.getInventory().setItem(4, new ItemStack(ModBlocks.STRUCTURE_CONSTRUCTOR.get()));
            p.getInventory().setItem(5, new ItemStack(ModBlocks.LOOT_CACHE.get()));
            p.getInventory().setItem(6, new ItemStack(ModBlocks.SPAWN_POINT.get()));
            p.getInventory().setItem(7, new ItemStack(Items.SHACKLES_OF_HUMILITY.get()));
            p.getInventory().selected = 0;
            p.inventoryMenu.broadcastChanges();
            p.setGameMode(GameType.SURVIVAL);
            look(p, 220.5, Y, 0.5, new Vec3(220.5, Y + 1.6, 6));
        });
        r.client("слот меча", mc -> {
            mc.player.getInventory().selected = 0;
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        });
        r.waitTicks(25);
        r.shot("items_1");
        r.waitTicks(7);
        r.shot("items_2");
        r.client("закрыть инвентарь", mc -> mc.setScreen(null));

        // ===== «Разрезы» =====
        r.server("сумерки для разрезов", p -> command(p, "time set 13000"));
        for (SlashEntity.Variant variant : SlashEntity.Variant.values()) {
            String id = variant.name().toLowerCase(java.util.Locale.ROOT);
            r.server("цель и замедление", p -> {
                command(p, "tick rate 20");
                zombies(p, 1.6, 2.6);
            });
            r.waitTicks(12);
            r.server("разрез " + id, p -> {
                command(p, "tick rate 4");
                SlashEntity.spawn(p, variant);
            });
            r.repeat("разрез виден " + id, 40, p -> !Minecraft.getInstance().level.getEntitiesOfClass(SlashEntity.class,
                    Minecraft.getInstance().player.getBoundingBox().inflate(6), e -> e.tickCount >= 1).isEmpty());
            r.shot("slash_" + id + "_1");
            r.shot("slash_" + id + "_2");
        }
        r.client("вид сбоку", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        r.server("цель и разрез", p -> {
            command(p, "tick rate 20");
            zombies(p, 1.6, 2.6);
        });
        r.waitTicks(12);
        r.server("крест со стороны", p -> {
            command(p, "tick rate 4");
            SlashEntity.spawn(p, SlashEntity.Variant.CROSS);
        });
        r.repeat("крест виден", 40, p -> !Minecraft.getInstance().level.getEntitiesOfClass(SlashEntity.class,
                Minecraft.getInstance().player.getBoundingBox().inflate(6), e -> e.tickCount >= 1).isEmpty());
        r.shot("slash_third_person");
        r.client("вид из глаз", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // Настоящий удар: левая кнопка мыши по мобу и мимо
        r.server("цели для настоящего удара", p -> {
            command(p, "tick rate 20");
            zombies(p, 1.4, 1.9);
            look(p, 220.5, Y, 0.5, targets.get(0).getEyePosition().subtract(0, 0.4, 0)); // прицел — точно в ближнего
        });
        r.waitTicks(30);
        r.client("ЛКМ по мобу", EditsScenario::leftClick);
        r.waitTicks(2);
        r.client("после ЛКМ", mc -> r.ok("ЛКМ по мобу, клиент", clicked + " → " + input(mc)));
        // Больше 20: единицу урона второй моб получает и от обычного размаха меча
        r.expect("удар рассёк пространство: досталось обоим", 20, p -> targets.stream().allMatch(m -> !m.isAlive() || m.getMaxHealth() - m.getHealth() > 20),
                EditsScenario::state);
        r.server("убрать цели, смотреть в небо", p -> {
            targets.forEach(Mob::discard);
            targets.clear();
            p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0, -40);
        });
        r.waitTicks(40);
        r.client("ЛКМ мимо", EditsScenario::leftClick);
        r.waitTicks(2);
        r.client("после ЛКМ мимо", mc -> r.ok("ЛКМ мимо, клиент", clicked + " → " + input(mc)));
        r.expect("взмах мимо тоже рассекает", 10, p -> !p.serverLevel().getEntitiesOfClass(SlashEntity.class, p.getBoundingBox().inflate(6)).isEmpty(),
                EditsScenario::state);
        r.waitTicks(3);
        r.client("второй взмах сразу — замах не полный", EditsScenario::leftClick);
        r.waitTicks(4);
        r.expect("неполный взмах не рассекает", 1, p -> p.serverLevel().getEntitiesOfClass(SlashEntity.class, p.getBoundingBox().inflate(6)).size() <= 1,
                EditsScenario::state);
    }

    private static String clicked = "";

    private static void leftClick(Minecraft mc) {
        clicked = input(mc);
        KeyMapping.click(mc.options.keyAttack.getKey());
    }

    /** Что клиент знает в момент щелчка: окно, прицел, замах. */
    private static String input(Minecraft mc) {
        return String.format("окно=%s прицел=%s замах=%.2f взмах=%s занят=%s узел=%s", mc.screen == null ? "нет" : mc.screen.getClass().getSimpleName(),
                mc.hitResult == null ? "нет" : mc.hitResult.getType(), mc.player.getAttackStrengthScale(0.5F), mc.player.swinging,
                mc.player.isUsingItem() || mc.player.isHandsBusy(), MonarchManager.getClientStats(mc.player).hasNode(PlayerTreeNode.SLASHES));
    }

    /** Мишени без ИИ на разном расстоянии перед игроком. */
    private static void zombies(ServerPlayer p, double... distances) {
        targets.forEach(Mob::discard);
        targets.clear();
        look(p, 220.5, Y, 0.5, new Vec3(220.5, Y + 1.3, 6));
        for (double d : distances) {
            Mob husk = EntityType.HUSK.create(p.serverLevel());
            husk.setNoAi(true);
            husk.moveTo(220.5 + (targets.isEmpty() ? -0.4 : 0.5), Y, 0.5 + d, 180, 0);
            husk.setYBodyRot(180);
            husk.setYHeadRot(180);
            husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(2000);
            husk.setHealth(2000);
            p.serverLevel().addFreshEntity(husk);
            targets.add(husk);
        }
    }

    private static String state(ServerPlayer p) {
        StringBuilder sb = new StringBuilder("разрезов=").append(p.serverLevel().getEntitiesOfClass(SlashEntity.class, p.getBoundingBox().inflate(8)).size())
                .append(" рука=").append(BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath());
        for (Mob m : targets) sb.append(String.format(" моб %.0f/%.0f", m.getHealth(), m.getMaxHealth()));
        return sb.toString();
    }
}
