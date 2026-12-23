package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.Warriors;
import com.moonDark.item.Items;
import com.moonDark.network.ServerboundCollectionEditPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Сценарий «армия» (правки 2): свои не ранят владельца, мёртвые воины без лута,
 * добивание своим мечом восстанавливает, опыт воинов, взлом босса, отпустить из коллекции.
 */
final class ArmyScenario {

    private ArmyScenario() {
    }

    /** Урон и вредные эффекты, дошедшие до игрока от его воинов. */
    private static final List<String> friendlyHits = new ArrayList<>();
    private static boolean listening;
    private static Mob dummy;
    private static Mob finished;
    private static int warriorsBefore;
    private static String recordId;
    private static int xpBefore;

    private static List<Mob> warriors(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                m -> p.getUUID().equals(Warriors.owner(m)));
    }

    private static String state(ServerPlayer p) {
        StringBuilder sb = new StringBuilder("воинов=").append(warriors(p).size()).append(" урон своих=").append(friendlyHits);
        for (Mob m : warriors(p)) {
            sb.append(' ').append(EntityType.getKey(m.getType()).getPath())
                    .append('(').append(Math.round(m.getHealth())).append('/').append(Math.round(m.getMaxHealth())).append(')')
                    .append("→").append(m.getTarget() == null ? "-" : EntityType.getKey(m.getTarget().getType()).getPath());
        }
        if (dummy != null) sb.append(" манекен=").append(Math.round(dummy.getHealth()));
        return sb.toString();
    }

    private static Mob warrior(ServerPlayer p, EntityType<? extends Mob> type, double x, double z) {
        Mob mob = type.create(p.serverLevel());
        mob.moveTo(x, -60, z, 0, 0);
        if (type == EntityType.STRAY) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.BOW));
        if (type == EntityType.ZOMBIE) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        Mob w = ShadowConversion.convert(mob, p);
        ArmyManager.getArmy(p).addTemporaryWarrior(w);
        mob.discard();
        return w;
    }

    private static int items(ServerPlayer p, Vec3 at) {
        return p.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(6)).size();
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 100 уровня, слушатель урона", p -> {
            p.server.setDifficulty(Difficulty.NORMAL, true);
            p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
            // Без случайных мобов (слизни плоского мира): воины должны реагировать только на заданных
            p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(),
                    "gamerule doMobSpawning false");
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MOONDARK_SWORD.get()));
            p.teleportTo(0.5, -60, 0.5);
            ArmyManager.getArmy(p).clearCollection();
            friendlyHits.clear();
            if (!listening) {
                listening = true;
                // После всех обработчиков: что реально дошло до игрока от его воинов
                NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false,
                        LivingIncomingDamageEvent.class, e -> {
                            if (e.getEntity() instanceof Player pl && e.getSource().getEntity() != null
                                    && pl.getUUID().equals(Warriors.owner(e.getSource().getEntity()))) {
                                friendlyHits.add(EntityType.getKey(e.getSource().getEntity().getType()).getPath()
                                        + ":" + e.getSource().getMsgId());
                            }
                        });
                NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false,
                        MobEffectEvent.Applicable.class, e -> {
                            if (e.getEntity() instanceof Player pl && e.getEffectSource() != null
                                    && e.getResult() != MobEffectEvent.Applicable.Result.DO_NOT_APPLY
                                    && e.getEffectInstance().getEffect().value().getCategory() == MobEffectCategory.HARMFUL
                                    && pl.getUUID().equals(Warriors.owner(e.getEffectSource()))) {
                                friendlyHits.add("эффект:" + e.getEffectInstance().getEffect().getRegisteredName());
                            }
                        });
            }
        });
        // Игрок между стрелками и врагом: стрелы и зелья летят сквозь него
        r.server("лучник, ведьма, крипер и враг за спиной игрока", p -> {
            warrior(p, EntityType.STRAY, 0.5, -7.5);
            warrior(p, EntityType.STRAY, 2.5, -7.5);
            warrior(p, EntityType.WITCH, -1.5, -6.5);
            warrior(p, EntityType.CREEPER, -3.5, -3.5);
            dummy = EntityType.HUSK.create(p.serverLevel());
            dummy.moveTo(0.5, -60, 3.5, 180, 0);
            dummy.setNoAi(true);
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
            dummy.setHealth(400);
            p.serverLevel().addFreshEntity(dummy);
            for (Mob w : warriors(p)) w.setTarget(dummy);
        });
        r.repeat("бой 15 секунд", 320, p -> {
            p.teleportTo(0.5, -60, 0.5); // стоит на линии огня
            for (Mob w : warriors(p)) if (w.getTarget() == null && dummy.isAlive()) w.setTarget(dummy);
            return r.ticks() >= 300 || !dummy.isAlive();
        });
        r.expect("свои не ранят владельца (стрелы, зелья, взрыв)", 5,
                p -> friendlyHits.isEmpty() && dummy.getHealth() < 400, ArmyScenario::state);
        r.server("убрать бой", p -> {
            dummy.discard();
            warriors(p).forEach(Mob::discard);
        });
        r.waitTicks(5);

        // Мёртвый воин не роняет лут и снаряжение
        r.server("воин-зомби с мечом погибает", p -> {
            p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(32)).forEach(ItemEntity::discard);
            Mob z = warrior(p, EntityType.ZOMBIE, 4.5, 4.5);
            z.hurt(p.damageSources().genericKill(), 1000);
        });
        r.waitTicks(30);
        r.expect("без лута после гибели", 5, p -> items(p, new Vec3(4.5, -60, 4.5)) == 0,
                p -> "предметов=" + items(p, new Vec3(4.5, -60, 4.5)));

        // Добить своего воина своим мечом — он восстанавливается, а не взламывается заново
        r.server("воин с 1 HP", p -> {
            finished = warrior(p, EntityType.ZOMBIE, 0.5, 2.5);
            finished.setNoAi(true);
            finished.setHealth(1);
            warriorsBefore = warriors(p).size();
        });
        r.waitTicks(15);
        r.server("удар своим мечом", p -> {
            p.teleportTo(0.5, -60, 0.5);
            p.resetAttackStrengthTicker();
            p.attack(finished);
        });
        r.waitTicks(10);
        r.expect("воин жив и здоров, нового не появилось", 5,
                p -> finished.isAlive() && finished.getHealth() >= finished.getMaxHealth() - 0.01
                        && warriors(p).size() == warriorsBefore,
                p -> state(p) + " было=" + warriorsBefore);

        // Опыт воина из коллекции за урон мобом не-шаблоном
        r.server("зомби в коллекцию и на поле", p -> {
            ShadowArmy army = ArmyManager.getArmy(p);
            army.saveToCollection(finished);
            recordId = army.getRecordsAsList().get(0).getId();
            finished.discard();
            army.summonEliteAtPosition(recordId, p, new Vec3(2.5, -60, 2.5));
            xpBefore = army.getFromCollection(recordId).getCurrentXP();
        });
        r.waitTicks(5);
        r.server("воин бьёт врага", p -> {
            Mob elite = warriors(p).stream().filter(m -> recordId.equals(Warriors.recordId(m))).findFirst().orElseThrow();
            Mob husk = EntityType.HUSK.create(p.serverLevel());
            husk.moveTo(3.5, -60, 3.5, 0, 0);
            husk.setNoAi(true);
            p.serverLevel().addFreshEntity(husk);
            husk.hurt(p.damageSources().mobAttack(elite), 1000);
        });
        r.expect("опыт воина вырос", 20, p -> {
            ShadowRecord rec = ArmyManager.getArmy(p).getFromCollection(recordId);
            return rec != null && rec.getCurrentXP() > xpBefore;
        }, p -> "xp=" + ArmyManager.getArmy(p).getFromCollection(recordId).getCurrentXP() + " было=" + xpBefore);

        // Гибель воина из коллекции — КД виден на клиенте
        r.server("воин из коллекции погибает", p -> warriors(p).stream()
                .filter(m -> recordId.equals(Warriors.recordId(m))).forEach(m -> m.hurt(p.damageSources().genericKill(), 1000)));
        r.waitTicks(10);
        r.client("клиент видит КД", mc -> {
            ShadowRecord rec = ArmyManager.getClientArmy(mc.player).getFromCollection(recordId);
            if (rec != null && rec.isOnCooldown()) r.ok("КД в коллекции на клиенте", rec.getCooldownSeconds() + " с");
            else r.fail("КД в коллекции на клиенте", rec == null ? "записи нет" : "не на КД");
        });

        // Босс (варден) взламывается и занимает слот элиты
        r.server("варден", p -> {
            // Шанс взлома на 100 уровне 97%: проверка не должна падать в 3% случаев
            com.moonDark.config.MoonDarkConfig.HACK_CHANCE_MAX.set(1.0);
            dummy = EntityType.WARDEN.create(p.serverLevel());
            dummy.moveTo(0.5, -60, 4.5, 180, 0);
            dummy.setNoAi(true);
            p.serverLevel().addFreshEntity(dummy);
        });
        r.repeat("добить вардена мечом", 400, p -> {
            if (!dummy.isAlive()) return true;
            if (r.ticks() % 12 == 0) {
                p.teleportTo(0.5, -60, 2.5);
                dummy.setHealth(Math.min(dummy.getHealth(), 2));
                p.resetAttackStrengthTicker();
                p.attack(dummy);
            }
            return false;
        });
        r.expect("варден стал воином", 20, p -> warriors(p).stream().anyMatch(m -> m.getType() == EntityType.WARDEN),
                ArmyScenario::state);
        r.server("шанс взлома обратно", p -> com.moonDark.config.MoonDarkConfig.HACK_CHANCE_MAX.set(0.97));
        r.server("варден в коллекцию напрямую", p -> warriors(p).stream().filter(m -> m.getType() == EntityType.WARDEN)
                .findFirst().ifPresent(w -> ArmyManager.getArmy(p).saveToCollection(w)));
        r.expect("босс в отдельном лимите", 5, p -> {
            ShadowArmy army = ArmyManager.getArmy(p);
            return army.getBossCount() == 1 && army.getNormalCount() == 1 && army.getMaxBossCollectionSize() == 1;
        }, p -> {
            ShadowArmy army = ArmyManager.getArmy(p);
            return "боссов=" + army.getBossCount() + "/" + army.getMaxBossCollectionSize()
                    + " воинов=" + army.getNormalCount() + "/" + army.getMaxCollectionSize();
        });

        // Дракон Ice and Fire, если мод есть: дыхание не ранит владельца, в коллекции помещается в рамку
        ResourceLocation dragonId = ResourceLocation.parse("iceandfire:fire_dragon");
        r.server("дракон Ice and Fire", p -> {
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(dragonId)) {
                r.note("Ice and Fire не установлен — проверка дракона пропущена");
                return;
            }
            Mob dragon = (Mob) BuiltInRegistries.ENTITY_TYPE.get(dragonId).create(p.serverLevel());
            dragon.moveTo(8.5, -60, -6.5, 0, 0);
            var tag = dragon.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.putInt("AgeTicks", 24000 * 60); // взрослый: огромная модель
            dragon.load(tag);
            Mob w = ShadowConversion.convert(dragon, p);
            dragon.discard();
            ArmyManager.getArmy(p).addTemporaryWarrior(w);
            ArmyManager.getArmy(p).saveToCollection(w);
            friendlyHits.clear();
            dummy = EntityType.HUSK.create(p.serverLevel());
            dummy.moveTo(0.5, -60, 5.5, 180, 0);
            dummy.setNoAi(true);
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
            dummy.setHealth(400);
            p.serverLevel().addFreshEntity(dummy);
            w.setTarget(dummy);
        });
        r.repeat("дракон атакует 10 секунд", 220, p -> {
            p.teleportTo(0.5, -60, 0.5);
            return r.ticks() >= 200;
        });
        r.expect("дракон не ранит владельца", 5, p -> friendlyHits.isEmpty(), ArmyScenario::state);
        r.server("синхронизация", ArmyManager::syncToClient);
        r.waitTicks(10);
        r.client("коллекция", mc -> {
            mc.options.guiScale().set(1);
            mc.resizeDisplay();
            var screen = new com.moonDark.client.gui.CollectionScreen();
            mc.setScreen(screen);
            screen.select(screen.recordCount() - 1);
        });
        r.waitTicks(40);
        r.shot("collection_dragon");

        r.client("закрыть окно", mc -> mc.setScreen(null));
        // Туша погибшего дракона-воина: не разделывается и исчезает, лута нет
        r.server("дракон-воин погибает", p -> {
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(dragonId)) return;
            p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(48)).forEach(ItemEntity::discard);
            warriors(p).stream().filter(m -> m.getType() == BuiltInRegistries.ENTITY_TYPE.get(dragonId))
                    .forEach(m -> {
                        dummy = m;
                        m.hurt(p.damageSources().genericKill(), 100000);
                    });
        });
        r.repeat("разделать тушу", 40, p -> {
            if (dummy != null && !dummy.isRemoved()) {
                p.teleportTo(dummy.getX() + 2, dummy.getY(), dummy.getZ());
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.interactOn(dummy, InteractionHand.MAIN_HAND);
            }
            return r.ticks() >= 30;
        });
        r.expect("туша дракона исчезла без лута", 40, p -> !BuiltInRegistries.ENTITY_TYPE.containsKey(dragonId) || dummy.isRemoved()
                        && p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(48)).isEmpty(),
                p -> "туша=" + (dummy != null && !dummy.isRemoved()) + " предметов="
                        + p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(48)).size());
        r.server("меч обратно", p -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MOONDARK_SWORD.get())));

        // «Отпустить» уходит на сервер
        r.client("отпустить первого воина", mc -> PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(
                ServerboundCollectionEditPacket.Action.RELEASE, recordId, "")));
        r.expect("запись удалена на сервере", 20, p -> ArmyManager.getArmy(p).getFromCollection(recordId) == null,
                p -> "записей=" + ArmyManager.getArmy(p).getCollectionSize());
        r.waitTicks(10);
        r.client("и в окне", mc -> {
            if (ArmyManager.getClientArmy(mc.player).getFromCollection(recordId) == null) r.ok("запись удалена в окне", "");
            else r.fail("запись удалена в окне", "осталась");
            mc.setScreen(null);
            mc.options.guiScale().set(0);
            mc.resizeDisplay();
        });
        r.expect("игрок жив", 5, LivingEntity::isAlive, ArmyScenario::state);

        // Строй: воины не толпятся у ног (правки 2, п. 11)
        r.server("10 воинов вокруг", p -> {
            // Убрать всех: воинов, манекены и прочих мобов прошлых шагов, чтобы строю не с кем было драться
            p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(128)).forEach(Mob::discard);
            ArmyManager.getArmy(p).clearAllArmy();
            p.teleportTo(60.5, -60, 0.5);
            p.setYRot(0);
            p.setYBodyRot(0);
            for (int i = 0; i < 10; i++) {
                Mob w = warrior(p, i % 2 == 0 ? EntityType.ZOMBIE : EntityType.SKELETON, 54 + (i % 5) * 3, -12 - (i / 5) * 3);
                w.setNoAi(false);
            }
        });
        r.repeat("воины встают в строй", 220, p -> {
            p.teleportTo(60.5, -60, 0.5);
            p.connection.teleport(60.5, -60, 0.5, 0, 0);
            return r.ticks() >= 200;
        });
        r.expect("строй не тесный", 5, p -> minGap(p) >= 1.0
                        && warriors(p).stream().allMatch(m -> m.distanceTo(p) >= 3.0), p -> "мин. расстояние=" + String.format("%.2f", minGap(p))
                + " до игрока: " + distances(p));
        r.server("камера на строй", p -> p.connection.teleport(60.5, -58, 12.5, 180, 20));
        r.waitTicks(20);
        r.shot("formation");

        // Отставшие воины телепортируются на свои места в строю, а не в игрока, и не разлетаются
        r.server("игрок убегает", p -> {
            maxSpeed = 0;
            p.teleportTo(130.5, -60, 0.5);
            p.connection.teleport(130.5, -60, 0.5, 0, 0);
        });
        r.repeat("воины догоняют телепортом", 80, p -> {
            p.connection.teleport(130.5, -60, 0.5, 0, 0);
            if (r.ticks() > 5) {
                for (Mob m : warriors(p)) maxSpeed = Math.max(maxSpeed, m.getDeltaMovement().horizontalDistance());
            }
            return r.ticks() >= 70;
        });
        r.expect("после телепорта строй, без разлёта", 5, p -> warriors(p).stream().allMatch(m -> m.distanceTo(p) <= 10 && m.distanceTo(p) >= 2)
                        && minGap(p) >= 0.8 && maxSpeed < 0.6,
                p -> String.format("макс. скорость=%.2f мин. расстояние=%.2f ", maxSpeed, minGap(p)) + distances(p));

        // После смены измерения и возрождения клиент знает класс и коллекцию: меню приказов открывается
        r.server("в Незер и обратно", p -> p.teleportTo(p.server.getLevel(net.minecraft.world.level.Level.NETHER), 0.5, 70, 0.5, 0, 0));
        r.waitTicks(40);
        r.server("обратно", p -> p.teleportTo(p.server.overworld(), 130.5, -60, 0.5, 0, 0));
        r.waitTicks(40);
        r.client("класс после смены измерения", mc -> checkClientState(r, mc, "после смены измерения"));
        r.server("смерть", p -> p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE));
        r.waitTicks(30);
        r.client("возрождение", mc -> mc.player.respawn());
        r.waitTicks(40);
        r.client("класс после возрождения", mc -> checkClientState(r, mc, "после возрождения"));
        r.client("меню приказов", mc -> {
            mc.setScreen(null);
            net.minecraft.client.KeyMapping.set(com.moonDark.bind.KeyBindings.ARMY_MENU.getKey(), true);
            com.moonDark.bind.KeyInputHandler.onKeyInput(null);
            net.minecraft.client.KeyMapping.set(com.moonDark.bind.KeyBindings.ARMY_MENU.getKey(), false);
            if (mc.screen instanceof com.moonDark.client.gui.ArmyRadialScreen) r.ok("меню приказов открывается после возрождения", "");
            else r.fail("меню приказов открывается после возрождения", "экран=" + mc.screen);
            mc.setScreen(null);
        });
        roles(r);
    }

    private static Mob healer;
    private static Mob craftsman;
    private static Mob tank;

    private static String roleState(ServerPlayer p) {
        return String.format("целитель %s, ремесленник %s (цель %s, целей ИИ %d), танк %s %.0f/%.0f, отброс %.2f",
                healer == null ? "-" : Warriors.role(healer), craftsman == null ? "-" : Warriors.role(craftsman),
                craftsman == null || craftsman.getTarget() == null ? "-" : craftsman.getTarget().getType().toShortString(),
                craftsman == null ? -1 : craftsman.targetSelector.getAvailableGoals().size(),
                tank == null ? "-" : Warriors.role(tank), tank == null ? 0 : tank.getHealth(), tank == null ? 0 : tank.getMaxHealth(),
                tank == null ? 0 : tank.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
    }

    /** Этап 3: танк держит фронт, целитель лечит с самого начала, ремесленник не воюет. */
    private static Mob roleFixture(ServerPlayer p, EntityType<? extends Mob> type, double x, double z,
                                   com.moonDark.entity.ShadowRole role) {
        Mob mob = ShadowConversion.create(type, ShadowConversion.snapshot(type.create(p.serverLevel())),
                p.serverLevel(), p, null, role);
        if (mob == null) throw new IllegalStateException("Не создан тестовый воин " + type);
        mob.moveTo(x, -60, z, 0, 0);
        ShadowConversion.applyStats(mob, p, null);
        p.serverLevel().addFreshEntity(mob);
        ArmyManager.getArmy(p).addTemporaryWarrior(mob);
        return mob;
    }

    private static void roles(ScenarioRunner r) {
        r.server("роли: ведьма, житель, белый медведь", p -> {
            warriors(p).forEach(Mob::discard);
            p.teleportTo(p.server.overworld(), 200.5, -60, 0.5, 0, 0);
            healer = warrior(p, EntityType.WITCH, 198.5, -2.5);
            craftsman = roleFixture(p, EntityType.VILLAGER, 202.5, -2.5, com.moonDark.entity.ShadowRole.CRAFTSMAN);
            tank = roleFixture(p, EntityType.POLAR_BEAR, 200.5, 3.5, com.moonDark.entity.ShadowRole.TANK);
        });
        r.expect("классы по мобу: целитель, ремесленник, танк", 5, p -> Warriors.role(healer) == com.moonDark.entity.ShadowRole.HEALER
                && Warriors.role(craftsman) == com.moonDark.entity.ShadowRole.CRAFTSMAN
                && Warriors.role(tank) == com.moonDark.entity.ShadowRole.TANK, ArmyScenario::roleState);
        r.expect("танк почти не отлетает", 5, p -> tank.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) >= 0.59,
                ArmyScenario::roleState);
        r.expect("танк в строю перед Монархом, остальные позади", 5, p -> {
            double rad = Math.toRadians(p.yBodyRot);
            double fx = -Math.sin(rad), fz = Math.cos(rad);
            Vec3 t = com.moonDark.army.Formation.slot(tank, p, false), h = com.moonDark.army.Formation.slot(healer, p, false);
            return (t.x - p.getX()) * fx + (t.z - p.getZ()) * fz > 1 && (h.x - p.getX()) * fx + (h.z - p.getZ()) * fz < -1;
        }, ArmyScenario::roleState);
        r.server("ранить танка", p -> tank.setHealth(tank.getMaxHealth() * 0.5F));
        r.expect("целитель лечит раненого танка", 120, p -> tank.getHealth() > tank.getMaxHealth() * 0.5F + 0.5F, ArmyScenario::roleState);
        r.server("зомби рядом с ремесленником", p -> {
            Mob zombie = EntityType.ZOMBIE.create(p.serverLevel());
            zombie.moveTo(204.5, -60, -2.5, 0, 0);
            zombie.setNoAi(true);
            p.serverLevel().addFreshEntity(zombie);
            dummy = zombie;
        });
        r.waitTicks(40);
        r.expect("ремесленник не воюет: целей нет", 5, p -> craftsman.getTarget() == null
                && craftsman.targetSelector.getAvailableGoals().isEmpty(), ArmyScenario::roleState);
        r.server("роли: уборка", p -> {
            if (dummy != null) dummy.discard();
            warriors(p).forEach(Mob::discard);
        });
    }

    private static double maxSpeed;

    private static void checkClientState(ScenarioRunner r, net.minecraft.client.Minecraft mc, String when) {
        var cls = com.moonDark.playerclass.PlayerClasses.getClient(mc.player);
        boolean army = mc.player.getPersistentData().contains("ShadowArmy");
        String name = "клиент знает класс и коллекцию " + when;
        if (cls == com.moonDark.playerclass.PlayerClass.MONARCH && army) r.ok(name, "класс=" + cls);
        else r.fail(name, "класс=" + cls + " коллекция=" + army);
    }

    private static double minGap(ServerPlayer p) {
        List<Mob> w = warriors(p);
        double min = Double.MAX_VALUE;
        for (int i = 0; i < w.size(); i++) {
            for (int j = i + 1; j < w.size(); j++) min = Math.min(min, w.get(i).distanceTo(w.get(j)));
        }
        return min;
    }

    private static String distances(ServerPlayer p) {
        StringBuilder sb = new StringBuilder();
        for (Mob m : warriors(p)) {
            Vec3 slot = com.moonDark.army.Formation.slot(m, p, false);
            sb.append(String.format("%s[игрок %.1f, место %.1f, цель %s, нав %s, приказ %s] ",
                    EntityType.getKey(m.getType()).getPath(), m.distanceTo(p),
                    Math.sqrt(m.distanceToSqr(slot.x, m.getY(), slot.z)),
                    m.getTarget() == null ? "-" : EntityType.getKey(m.getTarget().getType()).getPath(),
                    m.getNavigation().isDone() ? "стоп" : "идёт", Warriors.order(m)));
        }
        return sb.toString();
    }
}
