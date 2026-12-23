package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.Warriors;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowRole;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftDungeon;
import com.moonDark.rift.RiftTheme;
import com.moonDark.rift.castellan.CastellanConstruct;
import com.moonDark.rift.castellan.Klinkovik;
import com.moonDark.rift.castellan.PorshnevoyTaran;
import com.moonDark.rift.castellan.RemontnyAvtomat;
import com.moonDark.rift.castellan.Snayper;
import com.moonDark.rift.castellan.Topornik;
import com.moonDark.stats.ArmyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Сценарий {@code castellan} (этап 4.3): мобы разлома Кастелана. Витрина обычных и взломанных,
 * строй клинковиков, дуга топорника, выстрел снайпера по линии, волна ремонтного автомата и её
 * прерывание, разгон тарана в стену, классы при взломе, состав отряда в комнате.
 */
final class CastellanScenario {

    private static final int Z = 40;
    private static final List<Entity> SPAWNED = new ArrayList<>();
    private static final List<CastellanConstruct> SHOW = new ArrayList<>();
    private static Klinkovik[] line = new Klinkovik[3];
    private static Topornik axe;
    private static Mob wardA, wardB;
    private static Snayper sniper;
    private static RemontnyAvtomat repair;
    private static Klinkovik patient;
    private static PorshnevoyTaran ram;
    private static float frontLoss, backLoss;

    private CastellanScenario() {
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Площадка: воздух над светлым полом, без животных. */
    private static void clearArea(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(56, -60, Z - 8), new BlockPos(112, -54, Z + 60))) set(level, pos, Blocks.AIR);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(56, -61, Z - 8), new BlockPos(112, -61, Z + 60))) set(level, pos, Blocks.SMOOTH_STONE);
        level.getEntitiesOfClass(Entity.class, new AABB(40, -64, Z - 30, 130, -40, Z + 90), e -> !(e instanceof ServerPlayer))
                .forEach(Entity::discard);
        SPAWNED.clear();
    }

    private static <T extends Mob> T spawn(ServerPlayer p, EntityType<T> type, double x, double z, float yaw) {
        T mob = type.create(p.serverLevel());
        mob.moveTo(x, -60, z, yaw, 0);
        mob.setYHeadRot(yaw);
        mob.yBodyRot = yaw;
        mob.setPersistenceRequired();
        p.serverLevel().addFreshEntity(mob);
        SPAWNED.add(mob);
        return mob;
    }

    private static void view(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.connection.teleport(x, y, z, yaw, pitch);
    }

    /** Камера из точки прямо на середину сущности. */
    private static void lookAt(ServerPlayer p, double x, double y, double z, Entity target) {
        double dx = target.getX() - x, dy = target.getY() + target.getBbHeight() / 2 - (y + p.getEyeHeight()), dz = target.getZ() - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        view(p, x, y, z, yaw, pitch);
    }

    /** Стоять на полу в точке, живым и здоровым. */
    private static void stand(ServerPlayer p, double x, double z, float yaw) {
        p.getAbilities().flying = false;
        p.getAbilities().mayfly = false;
        p.onUpdateAbilities();
        p.connection.teleport(x, -60, z, yaw, 0);
        p.setHealth(p.getMaxHealth());
    }

    private static String hp(Mob m) {
        return m == null ? "-" : String.format("%.1f/%.0f", m.getHealth(), m.getMaxHealth());
    }

    static void build(ScenarioRunner r) {
        r.server("подготовка", p -> {
            command(p, "gamerule doMobSpawning false");
            command(p, "gamerule doDaylightCycle false");
            command(p, "time set noon");
            command(p, "difficulty normal");
            PlayerClasses.reset(p);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            clearArea(p);
        });

        // ===== Витрина =====
        r.server("витрина: пять конструктов", p -> {
            SHOW.clear();
            double[] xs = {61.5, 65.5, 69.5, 74, 79.5};
            List<EntityType<? extends CastellanConstruct>> types = List.of(ModEntities.KLINKOVIK.get(), ModEntities.TOPORNIK.get(),
                    ModEntities.SNAYPER.get(), ModEntities.REMONTNY_AVTOMAT.get(), ModEntities.PORSHNEVOY_TARAN.get());
            for (int i = 0; i < types.size(); i++) {
                CastellanConstruct c = spawn(p, types.get(i), xs[i], Z + 0.5, 0);
                c.setNoAi(true);
                SHOW.add(c);
            }
            view(p, 70.5, -58.2, Z + 9.5, 180, 8);
        });
        r.client("снимки без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(60);
        r.expect("витрина: все пять на месте", 5, p -> SHOW.stream().allMatch(Entity::isAlive),
                p -> SHOW.stream().map(c -> c.modelName() + " " + hp(c)).toList().toString());
        r.shot("lineup");
        String[] names = {"klinkovik", "topornik", "snayper", "remontny_avtomat", "porshnevoy_taran"};
        double[] dist = {2.4, 2.8, 2.6, 3.4, 3.8};
        for (int i = 0; i < names.length; i++) {
            int k = i;
            r.server("крупно: " + names[k], p -> {
                CastellanConstruct c = SHOW.get(k);
                lookAt(p, c.getX() - 1.0, -60 + c.getBbHeight() * 0.6 - 1.2, c.getZ() + dist[k], c);
            });
            r.waitTicks(15);
            r.shot("close_" + names[k]);
        }
        r.server("взломанный облик", p -> {
            for (CastellanConstruct c : SHOW) ShadowMark.set(c, true);
            view(p, 70.5, -58.2, Z + 9.5, 180, 8);
        });
        r.waitTicks(30);
        r.expect("взломанные: метка у всех", 5, p -> SHOW.stream().allMatch(ShadowMark::isMarked), p -> "");
        r.shot("lineup_shadow");
        r.server("крупно: взломанный клинковик", p -> lookAt(p, SHOW.get(0).getX() - 1.4, -60 + 1.9, SHOW.get(0).getZ() + 3.2, SHOW.get(0)));
        r.waitTicks(15);
        r.shot("close_klinkovik_shadow");
        r.client("интерфейс обратно", mc -> mc.options.hideGui = false);

        // ===== Клинковики: строй =====
        r.server("строй: три клинковика", p -> {
            clearArea(p);
            for (int i = 0; i < 3; i++) {
                line[i] = spawn(p, ModEntities.KLINKOVIK.get(), 64.5 + i, Z + 10.5, 0);
                line[i].getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            }
            stand(p, 65.5, Z + 16.5, 180);
        });
        r.expect("строй: рядом трое — держат строй", 40, p -> line[1].inFormation(),
                p -> "строй " + line[0].inFormation() + "/" + line[1].inFormation() + "/" + line[2].inFormation());
        r.server("строй: удар спереди", p -> {
            line[1].setYRot(0);
            line[1].invulnerableTime = 0;
            p.connection.teleport(65.5, -60, Z + 13.5, 180, 0);
            float before = line[1].getHealth();
            line[1].hurt(p.damageSources().playerAttack(p), 8);
            frontLoss = before - line[1].getHealth();
        });
        r.waitTicks(15);
        r.server("строй: удар сзади", p -> {
            line[1].setYRot(0);
            line[1].invulnerableTime = 0;
            line[1].setHealth(line[1].getMaxHealth());
            p.connection.teleport(65.5, -60, Z + 7.5, 0, 0);
            float before = line[1].getHealth();
            line[1].hurt(p.damageSources().playerAttack(p), 8);
            backLoss = before - line[1].getHealth();
        });
        r.expect("строй: спереди урон меньше, чем сзади", 5, p -> frontLoss > 0 && frontLoss < backLoss * 0.75F,
                p -> String.format("спереди %.2f, сзади %.2f", frontLoss, backLoss));
        r.server("один клинковик — строя нет", p -> {
            line[0].discard();
            line[2].discard();
        });
        r.expect("строй: в одиночку строя нет", 40, p -> !line[1].inFormation(), p -> "строй " + line[1].inFormation());

        // ===== Топорник: дуга, щит =====
        r.server("топорник: двое воинов перед ним", p -> {
            clearArea(p);
            stand(p, 64.5, Z + 30.5, 180);
            axe = spawn(p, ModEntities.TOPORNIK.get(), 70.5, Z + 10.5, 0);
            wardA = warrior(p, 70.0, Z + 12.3);
            wardB = warrior(p, 71.4, Z + 12.0);
            axe.setTarget(wardA);
        });
        r.expect("топорник ломает щиты", 5, p -> axe.canDisableShield(), p -> "");
        r.expect("топорник: замах задел обоих", 200, p -> wardA.getLastHurtByMob() == axe && wardB.getLastHurtByMob() == axe,
                p -> "A " + hp(wardA) + " от " + name(wardA.getLastHurtByMob()) + ", B " + hp(wardB) + " от " + name(wardB.getLastHurtByMob()));

        // ===== Снайпер: линия и выстрел =====
        r.server("снайпер: цель в 12 блоках", p -> {
            clearArea(p);
            sniper = spawn(p, ModEntities.SNAYPER.get(), 70.5, Z + 10.5, 0);
            stand(p, 70.5, Z + 22.5, 180);
            sniper.setTarget(p);
        });
        r.expect("снайпер встаёт на колено и целится", 120, p -> {
            p.setHealth(p.getMaxHealth());
            return sniper.constructPose() == CastellanConstruct.POSE_AIM;
        }, p -> "поза " + sniper.constructPose() + " цель " + name(sniper.getTarget()));
        r.waitTicks(14);
        r.shot("sniper_aim");
        r.expect("выстрел по линии попал", 80, p -> p.getLastHurtByMob() == sniper,
                p -> "поза " + sniper.constructPose() + " здоровье " + p.getHealth());
        r.server("снайпер: отойти за стену", p -> {
            p.setHealth(p.getMaxHealth());
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(68, -60, Z + 19), new BlockPos(73, -57, Z + 19))) set(p.serverLevel(), pos, Blocks.QUARTZ_BRICKS);
            p.setLastHurtByMob(null);
        });
        r.waitTicks(120);
        r.expect("за стеной снайпер не попадает", 5, p -> p.getLastHurtByMob() != sniper, p -> "здоровье " + p.getHealth());

        // ===== Ремонтный автомат: волна и прерывание =====
        r.server("автомат и раненый клинковик", p -> {
            clearArea(p);
            repair = spawn(p, ModEntities.REMONTNY_AVTOMAT.get(), 70.5, Z + 10.5, 0);
            patient = spawn(p, ModEntities.KLINKOVIK.get(), 73.5, Z + 10.5, 0);
            patient.setNoAi(true);
            patient.setHealth(4);
            repair.setHealth(30);
            repair.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            stand(p, 70.5, Z + 18.5, 180);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 120, 4, false, false));
            repair.setTarget(p);
        });
        r.expect("автомат копит шкалу и заряжает волну", 260, p -> {
            p.setHealth(p.getMaxHealth());
            if (repair.getTarget() != p) repair.setTarget(p);
            return repair.charging();
        }, p -> "автомат " + hp(repair) + " поза " + repair.constructPose());
        r.waitTicks(30);
        r.shot("repair_charge");
        r.expect("волна регенерации вылечила своих", 80, p -> patient.getHealth() >= 9 && repair.getHealth() >= 55,
                p -> "клинковик " + hp(patient) + " автомат " + hp(repair));
        r.server("второй заряд — прервать ударом", p -> {
            patient.setHealth(4);
            repair.setHealth(30);
        });
        r.expect("автомат снова заряжает", 260, p -> {
            p.setHealth(p.getMaxHealth());
            if (repair.getTarget() != p) repair.setTarget(p);
            return repair.charging();
        }, p -> "поза " + repair.constructPose());
        r.server("сильный удар", p -> {
            repair.invulnerableTime = 0;
            repair.hurt(p.damageSources().playerAttack(p), 12);
        });
        r.expect("сильный удар прерывает зарядку", 5, p -> !repair.charging() && repair.constructPose() == CastellanConstruct.POSE_NONE,
                p -> "поза " + repair.constructPose());
        r.waitTicks(80);
        r.expect("прерванная волна не лечит", 5, p -> patient.getHealth() < 5, p -> "клинковик " + hp(patient));

        // ===== Таран: разгон в стену =====
        r.server("таран: цель перед стеной", p -> {
            clearArea(p);
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            ram = spawn(p, ModEntities.PORSHNEVOY_TARAN.get(), 70.5, Z + 10.5, 0);
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(64, -60, Z + 27), new BlockPos(77, -57, Z + 27))) set(p.serverLevel(), pos, Blocks.QUARTZ_BRICKS);
            stand(p, 70.5, Z + 21.5, 180);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 60, 3, false, false));
            p.setLastHurtByMob(null);
            ram.setTarget(p);
        });
        r.expect("таран разгоняется и сбивает", 160, p -> {
            if (p.getHealth() < 8) p.setHealth(p.getMaxHealth());
            if (ram.getTarget() != p && !ram.stunned()) ram.setTarget(p);
            return p.getLastHurtByMob() == ram;
        }, p -> "поза " + ram.constructPose() + " до цели " + String.format("%.1f", ram.distanceTo(p)));
        r.expect("врезавшись в стену, оглушён", 60, p -> ram.stunned(),
                p -> "поза " + ram.constructPose() + " z " + String.format("%.1f", ram.getZ()));
        r.server("вид на оглушённого", p -> view(p, ram.getX() + 4, -58.3, ram.getZ() - 4, 45, 15));
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(8);
        r.shot("ram_stunned");
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.server("оглушённый получает больше урона", p -> {
            ram.invulnerableTime = 0;
            float before = ram.getHealth();
            ram.hurt(p.damageSources().playerAttack(p), 10);
            frontLoss = before - ram.getHealth();
        });
        r.expect("оглушение проходит", 120, p -> !ram.stunned(), p -> "поза " + ram.constructPose());
        r.server("тот же удар без оглушения", p -> {
            ram.setTarget(null);
            ram.invulnerableTime = 0;
            float before = ram.getHealth();
            ram.hurt(p.damageSources().playerAttack(p), 10);
            backLoss = before - ram.getHealth();
        });
        r.expect("оглушённый получает больше урона", 5, p -> frontLoss > backLoss * 1.3F,
                p -> String.format("оглушённый %.2f, обычный %.2f", frontLoss, backLoss));

        // ===== Взлом: классы по мобу =====
        r.server("взлом трёх конструктов", p -> {
            clearArea(p);
            stand(p, 70.5, Z + 18.5, 180);
            Mob k = spawn(p, ModEntities.KLINKOVIK.get(), 67.5, Z + 12.5, 0);
            Mob s = spawn(p, ModEntities.SNAYPER.get(), 70.5, Z + 12.5, 0);
            Mob t = spawn(p, ModEntities.PORSHNEVOY_TARAN.get(), 74.0, Z + 12.5, 0);
            HACKED.clear();
            for (Mob m : List.of(k, s, t)) {
                Mob w = ShadowConversion.convert(m, p);
                ArmyManager.getArmy(p).addTemporaryWarrior(w);
                m.discard();
                HACKED.add(w);
                SPAWNED.add(w);
            }
        });
        r.expect("взломанные — свои классы: мечник, маг, танк", 10, p -> HACKED.size() == 3
                        && Warriors.role(HACKED.get(0)) == ShadowRole.SWORDSMAN && Warriors.role(HACKED.get(1)) == ShadowRole.MAGE
                        && Warriors.role(HACKED.get(2)) == ShadowRole.TANK && HACKED.stream().allMatch(ShadowMark::isMarked)
                        && HACKED.get(0) instanceof Klinkovik && HACKED.get(2) instanceof PorshnevoyTaran,
                p -> HACKED.stream().map(m -> EntityType.getKey(m.getType()).getPath() + "=" + Warriors.role(m) + (ShadowMark.isMarked(m) ? "[тень]" : "")).toList().toString());
        r.server("взломанные: встать в ряд для снимка", p -> {
            for (int i = 0; i < HACKED.size(); i++) {
                Mob m = HACKED.get(i);
                m.setNoAi(true);
                m.moveTo(67.5 + i * 3.5, -60, Z + 12.5, 0, 0);
                m.setYHeadRot(0);
                m.yBodyRot = 0;
            }
            view(p, 71.0, -58.0, Z + 19.5, 180, 10);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(30);
        r.shot("hacked_trio");
        r.client("интерфейс", mc -> mc.options.hideGui = false);

        // ===== Клинковик против теневого Клинковика =====
        r.server("дикие Клинковики рядом с теневым", p -> {
            Mob shadow = HACKED.get(0);
            shadow.setNoAi(false);
            shadow.setHealth(shadow.getMaxHealth());
            for (int i = 0; i < 2; i++) {
                line[i] = spawn(p, ModEntities.KLINKOVIK.get(), shadow.getX() - 3 + i * 6, shadow.getZ(), 0);
                line[i].setNoAi(false);
            }
        });
        r.expect("дикий Клинковик бьёт теневого", 200, p -> line[0].getLastHurtMob() == HACKED.get(0) || line[1].getLastHurtMob() == HACKED.get(0),
                p -> "цели диких: " + line[0].getTarget() + ", " + line[1].getTarget() + "; здоровье теневого " + HACKED.get(0).getHealth());
        r.expect("теневой отвечает, дикие друг друга не трогают", 200, p -> HACKED.get(0).getLastHurtMob() instanceof Klinkovik
                        && line[0].getTarget() != line[1] && line[1].getTarget() != line[0],
                p -> "цель теневого " + HACKED.get(0).getTarget() + "; здоровье диких " + line[0].getHealth() + ", " + line[1].getHealth());

        // ===== Отряд комнаты разлома =====
        r.expect("отряд Кастелана: связки и особые", 5, p -> {
            var squad = RiftDungeon.squad(RiftTheme.CASTELLAN, 8, 5, p.getRandom());
            long blades = squad.stream().filter(t -> t == ModEntities.KLINKOVIK.get()).count();
            long axes = squad.stream().filter(t -> t == ModEntities.TOPORNIK.get()).count();
            long snipers = squad.stream().filter(t -> t == ModEntities.SNAYPER.get()).count();
            return squad.size() == 11 && blades >= 4 && axes >= 2 && snipers == 2;
        }, p -> RiftDungeon.squad(RiftTheme.CASTELLAN, 8, 5, p.getRandom()).stream().map(t -> EntityType.getKey(t).getPath()).toList().toString());

        r.server("уборка", p -> {
            SPAWNED.forEach(Entity::discard);
            clearArea(p);
            p.removeAllEffects();
            stand(p, 0.5, 0.5, 0);
        });
    }

    private static final List<Mob> HACKED = new ArrayList<>();

    private static Mob warrior(ServerPlayer p, double x, double z) {
        Mob mob = EntityType.ZOMBIE.create(p.serverLevel());
        mob.moveTo(x, -60, z, 180, 0);
        Mob w = ShadowConversion.convert(mob, p);
        ArmyManager.getArmy(p).addTemporaryWarrior(w);
        mob.discard();
        w.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        w.setHealth(200);
        w.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        SPAWNED.add(w);
        return w;
    }

    private static String name(Entity e) {
        return e == null ? "-" : EntityType.getKey(e.getType()).getPath();
    }
}
