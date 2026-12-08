package com.moonDark.client.devtest;

import com.moonDark.ability.ShadowAbilitiesSword;
import com.moonDark.army.ShadowConversion;
import com.moonDark.army.Warriors;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowRole;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.item.Items;
import com.moonDark.item.PromotionSealItem;
import com.moonDark.player.KingsOrder;
import com.moonDark.player.MonarchLeveling;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.castellan.CastellanBoss;
import com.moonDark.rift.castellan.CastellanConstruct;
import com.moonDark.rift.castellan.KomandorAvtomat;
import com.moonDark.rift.castellan.StrazhCitadeli;
import com.moonDark.stats.ArmyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Сценарий {@code boss} (этап 4.4): боссы Кастелана — знамя, отряды, щит и серии Командора;
 * Эгида, таран в стену, линии и перегрузка пола Стража; взлом один раз; порог 49 → 50, Печать
 * Повышения из осколков; «Приказ Короля».
 */
final class BossScenario {

    private static final int Z = 40, FLOOR = -61;
    /** Арена: светлый пол y = −61, стены по краю. */
    private static final BoundingBox ARENA = new BoundingBox(59, FLOOR, Z - 1, 85, -54, Z + 25);
    private static final List<Entity> SPAWNED = new ArrayList<>();
    private static KomandorAvtomat komandor;
    private static StrazhCitadeli strazh;
    private static Mob ally, dummy;
    private static float a, b;
    private static boolean sawCharge;
    private static UUID hackedId;

    private BossScenario() {
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Арена: мраморный пол, низкая стена по краю, без сущностей. */
    private static void arena(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        SPAWNED.forEach(Entity::discard);
        SPAWNED.clear();
        level.getEntitiesOfClass(Entity.class, new AABB(40, -64, Z - 30, 130, -40, Z + 60), e -> !(e instanceof ServerPlayer))
                .forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.minX() - 2, FLOOR + 1, ARENA.minZ() - 2, ARENA.maxX() + 2, -50, ARENA.maxZ() + 2)) set(level, pos, Blocks.AIR);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.minX(), FLOOR, ARENA.minZ(), ARENA.maxX(), FLOOR, ARENA.maxZ())) {
            set(level, pos, ((pos.getX() + pos.getZ()) & 1) == 0 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ);
        }
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.minX(), FLOOR + 1, ARENA.minZ(), ARENA.maxX(), FLOOR + 3, ARENA.maxZ())) {
            boolean edge = pos.getX() == ARENA.minX() || pos.getX() == ARENA.maxX() || pos.getZ() == ARENA.minZ() || pos.getZ() == ARENA.maxZ();
            if (edge) set(level, pos, Blocks.QUARTZ_BRICKS);
        }
    }

    private static <T extends Mob> T spawn(ServerPlayer p, EntityType<T> type, double x, double z, float yaw) {
        T mob = type.create(p.serverLevel());
        mob.moveTo(x, FLOOR + 1, z, yaw, 0);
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

    private static void lookAt(ServerPlayer p, double x, double y, double z, Entity target) {
        double dx = target.getX() - x, dy = target.getY() + target.getBbHeight() / 2 - (y + p.getEyeHeight()), dz = target.getZ() - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        view(p, x, y, z, yaw, pitch);
    }

    private static void stand(ServerPlayer p, double x, double z, float yaw) {
        p.getAbilities().flying = false;
        p.getAbilities().mayfly = false;
        p.onUpdateAbilities();
        p.connection.teleport(x, FLOOR + 1, z, yaw, 0);
        p.setHealth(p.getMaxHealth());
    }

    /** Удар игрока по боссу с точки (x, z); босс замер лицом на юг (+z). */
    private static float hitFrom(ServerPlayer p, Mob boss, double x, double z, float amount) {
        boss.setNoAi(true);
        boss.setYRot(0);
        boss.yBodyRot = 0;
        boss.setYHeadRot(0);
        boss.invulnerableTime = 0;
        p.connection.teleport(x, FLOOR + 1, z, 0, 0);
        p.setPos(x, FLOOR + 1, z);
        float before = boss.getHealth();
        boss.hurt(p.damageSources().playerAttack(p), amount);
        boss.setNoAi(false);
        return before - boss.getHealth();
    }

    private static String hp(LivingEntity m) {
        return m == null ? "-" : String.format("%.1f/%.0f", m.getHealth(), m.getMaxHealth());
    }

    private static int redGlass(ServerPlayer p) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.minX(), FLOOR, ARENA.minZ(), ARENA.maxX(), FLOOR, ARENA.maxZ())) {
            if (p.serverLevel().getBlockState(pos).is(Blocks.RED_STAINED_GLASS)) n++;
        }
        return n;
    }

    private static long minions(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(CastellanConstruct.class, new AABB(40, -64, Z - 30, 130, -40, Z + 60),
                c -> c.isAlive() && !(c instanceof CastellanBoss)).size();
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
            arena(p);
        });

        // ===== Витрина =====
        r.server("витрина: два босса", p -> {
            komandor = spawn(p, ModEntities.KOMANDOR_AVTOMAT.get(), 67.5, Z + 8.5, 0);
            strazh = spawn(p, ModEntities.STRAZH_CITADELI.get(), 75.5, Z + 8.5, 0);
            komandor.setNoAi(true);
            strazh.setNoAi(true);
            view(p, 71.5, -57.5, Z + 18.5, 180, 12);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(60);
        r.shot("bosses");
        r.server("крупно: Командор", p -> lookAt(p, komandor.getX() - 1.8, -58.4, komandor.getZ() + 4.2, komandor));
        r.waitTicks(15);
        r.shot("close_komandor");
        r.server("крупно: Страж", p -> lookAt(p, strazh.getX() + 2.0, -57.6, strazh.getZ() + 5.6, strazh));
        r.waitTicks(15);
        r.shot("close_strazh");
        r.server("Страж сзади: кольца Эгиды", p -> lookAt(p, strazh.getX() + 2.5, -57.4, strazh.getZ() - 5.0, strazh));
        r.waitTicks(15);
        r.shot("strazh_back");
        r.server("взломанный облик", p -> {
            ShadowMark.set(komandor, true);
            ShadowMark.set(strazh, true);
            view(p, 71.5, -57.5, Z + 18.5, 180, 12);
        });
        r.waitTicks(30);
        r.shot("bosses_shadow");
        r.client("интерфейс", mc -> mc.options.hideGui = false);

        // ===== Командор: знамя =====
        r.server("Командор и клинковик под знаменем", p -> {
            arena(p);
            stand(p, 72.5, Z + 18.5, 180);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 600, 4, false, false));
            komandor = spawn(p, ModEntities.KOMANDOR_AVTOMAT.get(), 72.5, Z + 8.5, 0);
            komandor.setArena(ARENA, List.of(new BlockPos(62, FLOOR + 1, Z + 3), new BlockPos(82, FLOOR + 1, Z + 3), new BlockPos(72, FLOOR + 1, Z + 1)));
            ally = spawn(p, ModEntities.KLINKOVIK.get(), 75.5, Z + 6.5, 0);
            ally.setNoAi(true);
        });
        r.expect("знамя усиливает ближайших конструктов", 60, p -> ally.hasEffect(MobEffects.DAMAGE_BOOST) && ally.hasEffect(MobEffects.DAMAGE_RESISTANCE),
                p -> "эффекты " + ally.getActiveEffects().size());
        r.server("удар спереди по щиту", p -> a = hitFrom(p, komandor, 72.5, Z + 11.5, 10));
        r.server("удары сзади — по знамени", p -> {
            b = 0;
            for (int i = 0; i < 4; i++) b += hitFrom(p, komandor, 72.5, Z + 5.5, 10); // знамя — 40 прочности
        });
        r.expect("сзади бьют знамя, а не Командора; знамя сбито", 5, p -> !komandor.bannerUp() && b == 0 && a > 0,
                p -> String.format("знамя %s (%.1f), урон сзади %.1f, спереди %.1f", komandor.bannerUp(), komandor.bannerHp(), b, a));
        r.server("тот же удар сзади без знамени", p -> b = hitFrom(p, komandor, 72.5, Z + 5.5, 10));
        r.expect("щит ослабляет удар спереди", 5, p -> a < b * 0.85F, p -> String.format("спереди %.2f, сзади %.2f", a, b));
        r.server("клинковик без знамени", p -> ally.removeAllEffects());
        r.waitTicks(45);
        r.expect("без знамени ауры нет", 5, p -> !ally.hasEffect(MobEffects.DAMAGE_BOOST), p -> "");

        // ===== Командор: фаза 2 — отряды и рывок =====
        r.server("Командор: две трети здоровья", p -> {
            ally.discard();
            stand(p, 72.5, Z + 20.5, 180);
            komandor.setHealth(komandor.getMaxHealth() * 0.6F);
            komandor.setTarget(p);
            sawCharge = false;
        });
        r.expect("фаза 2: отряд к меткам арены", 40, p -> komandor.phase() == 1 && minions(p) >= 3,
                p -> "фаза " + komandor.phase() + " конструктов " + minions(p));
        r.server("вид на отряд", p -> view(p, 72.5, -56.0, Z + 24.0, 180, 30));
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(10);
        r.shot("komandor_squad");
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.server("убрать отряд, отойти", p -> {
            p.serverLevel().getEntitiesOfClass(CastellanConstruct.class, new AABB(40, -64, Z - 30, 130, -40, Z + 60),
                    c -> !(c instanceof CastellanBoss)).forEach(Entity::discard);
            stand(p, 72.5, Z + 20.5, 180);
            komandor.setTarget(p);
            p.setLastHurtByMob(null);
        });
        r.expect("рывок к цели", 200, p -> {
            if (p.getHealth() < 10) p.setHealth(p.getMaxHealth());
            if (komandor.getTarget() != p) komandor.setTarget(p);
            if (komandor.constructPose() == CastellanConstruct.POSE_CHARGE) sawCharge = true;
            return sawCharge && p.getLastHurtByMob() == komandor;
        }, p -> "поза " + komandor.constructPose() + " до цели " + String.format("%.1f", komandor.distanceTo(p)));

        // ===== Командор: фаза 3 — без щита, серии =====
        r.server("Командор: треть здоровья", p -> komandor.setHealth(komandor.getMaxHealth() * 0.3F));
        r.expect("фаза 3: щит сброшен, ускорение", 20, p -> komandor.phase() == 2 && !komandor.hasShield()
                        && komandor.getAttribute(Attributes.MOVEMENT_SPEED).getValue() > 0.25,
                p -> "фаза " + komandor.phase() + " щит " + komandor.hasShield() + " скорость " + komandor.getAttribute(Attributes.MOVEMENT_SPEED).getValue());
        r.server("вплотную", p -> {
            stand(p, komandor.getX(), komandor.getZ() + 2.4, 180);
            p.setLastHurtByMob(null);
        });
        r.expect("серия ударов достаёт цель", 120, p -> {
            if (p.getHealth() < 10) p.setHealth(p.getMaxHealth());
            return p.getLastHurtByMob() == komandor;
        }, p -> "до цели " + String.format("%.1f", komandor.distanceTo(p)));
        r.server("позвать отряд и убить Командора", p -> {
            komandor.setHealth(komandor.getMaxHealth() * 0.3F);
        });
        r.repeat("Командор снова зовёт отряд", 500, p -> {
            p.setHealth(p.getMaxHealth());
            if (komandor.getTarget() != p) komandor.setTarget(p);
            return minions(p) > 0;
        });
        r.server("убить Командора", p -> komandor.kill());
        r.expect("с Командором уходит его отряд", 20, p -> minions(p) == 0, p -> "конструктов " + minions(p)
                + " командор " + hp(komandor) + " жив " + komandor.isAlive() + " удалён " + komandor.isRemoved() + " список " + komandor.minionCount());

        // ===== Страж: Эгида =====
        r.server("Страж", p -> {
            arena(p);
            stand(p, 72.5, Z + 20.5, 180);
            strazh = spawn(p, ModEntities.STRAZH_CITADELI.get(), 72.5, Z + 8.5, 0);
        });
        r.server("удар спереди в Эгиду", p -> a = hitFrom(p, strazh, 72.5, Z + 12.5, 10));
        r.expect("Эгида держит удар спереди полностью", 5, p -> a == 0 && strazh.aegis() && strazh.phase() == 0,
                p -> String.format("урон %.1f эгида %s фаза %d", a, strazh.aegis(), strazh.phase()));
        r.server("сильный удар сзади", p -> a = hitFrom(p, strazh, 72.5, Z + 4.5, 10));
        r.expect("удар сзади ломает кольцо: фаза 2", 5, p -> a > 0 && !strazh.aegis() && strazh.phase() == 1,
                p -> String.format("урон %.1f эгида %s фаза %d", a, strazh.aegis(), strazh.phase()));

        // ===== Страж: таран щитом в стену =====
        r.server("новый Страж, цель у стены", p -> {
            strazh.discard();
            for (BlockPos pos : BlockPos.betweenClosed(64, FLOOR + 1, Z + 23, 81, FLOOR + 5, Z + 23)) set(p.serverLevel(), pos, Blocks.QUARTZ_BRICKS);
            strazh = spawn(p, ModEntities.STRAZH_CITADELI.get(), 72.5, Z + 6.5, 0);
            strazh.setArena(ARENA, List.of());
            stand(p, 72.5, Z + 18.5, 180);
            p.setLastHurtByMob(null);
            strazh.setTarget(p);
        });
        r.expect("Страж разгоняется щитом и сбивает", 200, p -> {
            if (p.getHealth() < 10) p.setHealth(p.getMaxHealth());
            if (strazh.getTarget() != p && !strazh.stunned()) strazh.setTarget(p);
            return p.getLastHurtByMob() == strazh;
        }, p -> "поза " + strazh.constructPose() + " до цели " + String.format("%.1f", strazh.distanceTo(p)));
        r.expect("врезавшись в стену, оглушён и без Эгиды", 80, p -> strazh.stunned() && !strazh.aegis() && strazh.phase() == 1,
                p -> "поза " + strazh.constructPose() + " эгида " + strazh.aegis() + " z " + String.format("%.1f", strazh.getZ()));
        r.server("вид на оглушённого", p -> view(p, strazh.getX() + 5, -57.5, strazh.getZ() - 5, 45, 18));
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(8);
        r.shot("strazh_stunned");
        r.client("интерфейс", mc -> mc.options.hideGui = false);

        // ===== Страж: линии =====
        r.server("Страж в центре, цель на линии в 7 блоках", p -> {
            strazh.discard();
            arena(p);
            strazh = spawn(p, ModEntities.STRAZH_CITADELI.get(), 72.5, Z + 10.5, 0);
            strazh.setArena(ARENA, List.of());
            strazh.setHealth(strazh.getMaxHealth() * 0.45F);
            stand(p, 72.5, Z + 17.5, 180);
            p.setLastHurtByMob(null);
            strazh.setTarget(p);
        });
        r.expect("Эгида снята по здоровью, фаза 2", 20, p -> strazh.phase() == 1 && !strazh.aegis(), p -> "фаза " + strazh.phase());
        r.server("вид сверху на линии", p -> {
            view(p, 72.5, -51, Z + 19.5, 180, 55);
            strazh.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.expect("линии светятся на полу перед ударом", 200, p -> strazh.lineWarning(), p -> "");
        r.waitTicks(8);
        r.shot("strazh_lines");
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.server("снова на линию", p -> {
            stand(p, 72.5, Z + 17.5, 180);
            p.setLastHurtByMob(null);
        });
        r.expect("удар по линии достаёт издалека", 200, p -> {
            if (p.getHealth() < 10) p.setHealth(p.getMaxHealth());
            if (strazh.getTarget() != p) strazh.setTarget(p);
            p.connection.teleport(72.5, FLOOR + 1, Z + 17.5, 180, 0);
            return p.getLastHurtByMob() == strazh;
        }, p -> "до цели " + String.format("%.1f", strazh.distanceTo(p)) + " " + hp(p));
        r.server("между лучами (22,5°)", p -> {
            double ang = Math.toRadians(22.5);
            double x = strazh.getX() - Math.sin(ang) * 7, z = strazh.getZ() + Math.cos(ang) * 7;
            a = 0;
            stand(p, x, z, 180);
            p.setLastHurtByMob(null);
            b = 0;
        });
        r.repeat("стоять между лучами 6 с", 140, p -> {
            double ang = Math.toRadians(22.5);
            p.connection.teleport(strazh.getX() - Math.sin(ang) * 7, FLOOR + 1, strazh.getZ() + Math.cos(ang) * 7, 180, 0);
            if (p.getLastHurtByMob() == strazh) a++;
            p.setLastHurtByMob(null);
            p.setHealth(p.getMaxHealth());
            return ++b >= 120;
        });
        r.expect("между лучами — без урона", 5, p -> a == 0, p -> "попаданий " + a);

        // ===== Страж: перегрузка пола =====
        r.server("Страж: 40% здоровья", p -> {
            strazh.setHealth(strazh.getMaxHealth() * 0.35F);
            stand(p, 72.5, Z + 17.5, 180);
        });
        r.expect("фаза 3: пол арены краснеет шахматкой", 120, p -> {
            p.setHealth(p.getMaxHealth());
            return strazh.phase() == 2 && redGlass(p) > 50;
        }, p -> "фаза " + strazh.phase() + " красных " + redGlass(p));
        r.server("вид сверху на перегрузку; встать на красное", p -> view(p, 72.5, -40, Z + 12.0, 0, 90));
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(4);
        r.shot("strazh_overload");
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.repeat("встать на красную клетку", 200, p -> {
            if (redGlass(p) == 0) return false;
            for (BlockPos pos : BlockPos.betweenClosed(ARENA.minX() + 2, FLOOR, ARENA.minZ() + 2, ARENA.maxX() - 2, FLOOR, ARENA.maxZ() - 2)) {
                if (p.serverLevel().getBlockState(pos).is(Blocks.RED_STAINED_GLASS) && pos.distSqr(strazh.blockPosition().atY(FLOOR)) > 25) {
                    stand(p, pos.getX() + 0.5, pos.getZ() + 0.5, 180);
                    p.setLastHurtByMob(null);
                    return true;
                }
            }
            return false;
        });
        r.expect("разряд бьёт стоящих на красном, пол возвращается", 60, p -> p.getLastHurtByMob() == strazh && redGlass(p) == 0,
                p -> "красных " + redGlass(p) + " " + hp(p));
        r.repeat("дождаться новой перегрузки", 200, p -> {
            p.setHealth(p.getMaxHealth());
            return redGlass(p) > 0;
        });
        r.server("убить Стража во время перегрузки", p -> strazh.kill());
        r.expect("пол на месте после смерти Стража", 10, p -> redGlass(p) == 0, p -> "красных " + redGlass(p));

        // ===== Взлом один раз =====
        r.server("Монарх взламывает Командора", p -> {
            arena(p);
            stand(p, 72.5, Z + 18.5, 180);
            ArmyManager.getArmy(p).clearAllArmy();
            ArmyManager.getArmy(p).clearCollection();
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            KomandorAvtomat k = spawn(p, ModEntities.KOMANDOR_AVTOMAT.get(), 63.5, Z + 10.5, 0);
            Mob w = ShadowConversion.convert(k, p);
            ArmyManager.getArmy(p).addTemporaryWarrior(w);
            k.discard();
            SPAWNED.add(w);
            hackedId = w.getUUID();
            komandor = spawn(p, ModEntities.KOMANDOR_AVTOMAT.get(), 78.5, Z + 20.5, 0);
            komandor.setNoAi(true);
            strazh = spawn(p, ModEntities.STRAZH_CITADELI.get(), 82.5, Z + 20.5, 0);
            strazh.setNoAi(true);
            ArmyManager.getArmy(p).orderAllToFollow(p);
        });
        r.expect("взломанный Командор — элитный мечник без фаз", 10, p -> p.serverLevel().getEntity(hackedId) instanceof KomandorAvtomat w
                        && Warriors.role(w) == ShadowRole.SWORDSMAN && MonarchLeveling.isBoss(w) && ShadowMark.isMarked(w) && w.owned(),
                p -> p.serverLevel().getEntity(hackedId) + "");
        r.server("взломанный ранен до трети", p -> ((Mob) p.serverLevel().getEntity(hackedId)).setHealth(30));
        r.waitTicks(10);
        r.expect("у взломанного фаз нет", 5, p -> ((CastellanBoss) p.serverLevel().getEntity(hackedId)).phase() == 0, p -> "");
        r.expect("второго Командора не взломать, Стража — можно", 5, p -> ShadowAbilitiesSword.hasOwnCopy(p, komandor)
                && !ShadowAbilitiesSword.hasOwnCopy(p, strazh), p -> "");
        r.server("добивание второго Командора мечом", p -> ShadowAbilitiesSword.onKill(p, komandor));
        r.expect("второй Командор не стал воином", 5, p -> !komandor.isRemoved() && !Warriors.isWarrior(komandor), p -> "");
        r.server("взломанный рядом с воином", p -> {
            Mob z = EntityType.ZOMBIE.create(p.serverLevel());
            Entity w = p.serverLevel().getEntity(hackedId);
            z.moveTo(w.getX() + 2, FLOOR + 1, w.getZ(), 0, 0);
            ally = ShadowConversion.convert(z, p);
            ArmyManager.getArmy(p).addTemporaryWarrior(ally);
            z.discard();
            ally.setNoAi(true);
            SPAWNED.add(ally);
        });
        r.expect("знамя взломанного усиливает воинов Монарха", 60, p -> ally.hasEffect(MobEffects.DAMAGE_BOOST), p -> "");

        // ===== Порог 49 → 50 и Печать =====
        r.server("уровень 49, много опыта", p -> {
            MonarchManager.setLevel(p, MonarchLeveling.PROMOTION_LEVEL);
            MonarchManager.addXp(p, 10_000_000);
        });
        r.expect("уровень остаётся 49, шкала полна", 5, p -> {
            MonarchStats s = MonarchManager.get(p);
            return s.getLevel() == 49 && s.promotionReady() && s.getXp() == MonarchLeveling.xpToNext(49);
        }, p -> "уровень " + MonarchManager.get(p).getLevel() + " опыт " + MonarchManager.get(p).getXp() + "/" + MonarchLeveling.xpToNext(49));
        r.server("ещё опыт", p -> {
            a = MonarchManager.get(p).getTotalXp();
            MonarchManager.addXp(p, 5000);
        });
        r.expect("сверх полной шкалы опыт не начисляется", 5, p -> MonarchManager.get(p).getTotalXp() == a && MonarchManager.get(p).getLevel() == 49,
                p -> "всего " + MonarchManager.get(p).getTotalXp() + " было " + a);
        r.expect("Приказ Короля закрыт до 50 уровня", 5, p -> KingsOrder.activate(p) == KingsOrder.Result.LOW_LEVEL, p -> "");
        r.expect("рецепт: осколок Кастелана → Печать (одна тема — один осколок, В15)", 5, p -> {
            CraftingInput one = CraftingInput.of(2, 2, List.of(new ItemStack(Items.SEAL_SHARD_CASTELLAN.get()), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
            CraftingInput two = CraftingInput.of(2, 2, List.of(new ItemStack(Items.SEAL_SHARD_CASTELLAN.get()), new ItemStack(Items.SEAL_SHARD_CASTELLAN.get()), ItemStack.EMPTY, ItemStack.EMPTY));
            var rm = p.server.getRecipeManager();
            var found = rm.getRecipeFor(RecipeType.CRAFTING, one, p.level());
            return PromotionSealItem.shardsNeeded() == 1 && found.isPresent()
                    && found.get().value().assemble(one, p.registryAccess()).is(Items.PROMOTION_SEAL.get())
                    && rm.getRecipeFor(RecipeType.CRAFTING, two, p.level()).isEmpty();
        }, p -> "нужно осколков " + PromotionSealItem.shardsNeeded());
        r.server("чужая печать", p -> {
            ItemStack seal = new ItemStack(Items.PROMOTION_SEAL.get());
            CompoundTag tag = new CompoundTag();
            tag.putUUID("SealOwner", UUID.randomUUID());
            seal.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            p.setItemInHand(InteractionHand.MAIN_HAND, seal);
            p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        });
        r.expect("чужая печать не действует", 5, p -> MonarchManager.get(p).getLevel() == 49 && !p.getMainHandItem().isEmpty(), p -> "");
        r.server("своя печать: ПКМ", p -> {
            ItemStack seal = new ItemStack(Items.PROMOTION_SEAL.get());
            PromotionSealItem.bind(seal, p);
            p.setItemInHand(InteractionHand.MAIN_HAND, seal);
            p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        });
        r.expect("Печать: уровень 50, печать израсходована", 5, p -> MonarchManager.get(p).getLevel() == 50 && p.getMainHandItem().isEmpty(),
                p -> "уровень " + MonarchManager.get(p).getLevel());

        // ===== Приказ Короля =====
        r.server("воин и манекен", p -> {
            ally.setHealth(ally.getMaxHealth());
            dummy = spawn(p, EntityType.IRON_GOLEM, ally.getX() + 1.2, ally.getZ(), 0);
            dummy.setNoAi(true);
            dummy.invulnerableTime = 0;
            float before = dummy.getHealth();
            ally.doHurtTarget(dummy);
            a = before - dummy.getHealth();
        });
        r.expect("Приказ Короля отдан", 5, p -> KingsOrder.activate(p) == KingsOrder.Result.OK && KingsOrder.active(p), p -> "");
        r.expect("второй раз — перезарядка", 5, p -> KingsOrder.activate(p) == KingsOrder.Result.COOLDOWN, p -> "через " + KingsOrder.cooldownSeconds(p));
        r.server("под приказом: удар по манекену и смертельный урон воину", p -> {
            dummy.invulnerableTime = 0;
            float before = dummy.getHealth();
            ally.doHurtTarget(dummy);
            b = before - dummy.getHealth();
            ally.invulnerableTime = 0;
            ally.hurt(p.damageSources().generic(), 1000);
        });
        r.expect("воин бьёт сильнее", 5, p -> b > a * 1.3F, p -> String.format("до %.2f, под приказом %.2f", a, b));
        r.expect("воин не умирает: 1 здоровья", 5, p -> ally.isAlive() && ally.getHealth() <= 1.01F, p -> hp(ally));
        r.server("вид на воинов под приказом", p -> {
            Mob w = (Mob) p.serverLevel().getEntity(hackedId);
            w.setNoAi(true);
            w.moveTo(ally.getX() - 2.5, FLOOR + 1, ally.getZ(), 0, 0);
            w.yBodyRot = 0;
            w.setYHeadRot(0);
            lookAt(p, ally.getX() - 1.0, -58.0, ally.getZ() + 7, ally);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(10);
        r.shot("kings_order");
        r.client("интерфейс", mc -> mc.options.hideGui = false);
        r.repeat("8 секунд приказа", 200, p -> !KingsOrder.active(p));
        r.server("после приказа — смертельный удар", p -> {
            ally.invulnerableTime = 0;
            ally.hurt(p.damageSources().generic(), 1000);
        });
        r.expect("без приказа воин погибает", 10, p -> !ally.isAlive(), p -> hp(ally));

        r.server("уборка", p -> {
            SPAWNED.forEach(Entity::discard);
            ArmyManager.getArmy(p).clearAllArmy();
            arena(p);
            p.removeAllEffects();
            MonarchManager.setLevel(p, 1);
            PlayerClasses.reset(p);
            stand(p, 0.5, 0.5, 0);
        });
    }
}
