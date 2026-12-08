package com.moonDark.client.devtest;

import com.moonDark.entity.ModEntities;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.rift.castellan.CastellanConstruct;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Сценарий {@code model}: демонстрация контрольной модели (правки мобов). Нейтральная серая
 * студия; Клинковик спереди, сбоку, сзади и в 3/4 — обычный и теневой; рядом с игроком для
 * масштаба; хитбокс; позы и анимации: шаг, строй, удар, получение урона, смерть.
 */
final class ModelScenario {

    private ModelScenario() {
    }

    /** Центр студии. */
    private static final double CX = 300.5, CZ = 300.5;
    private static final int FLOOR = -61;
    private static CastellanConstruct model, second;

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    /** Студия 21 × 21 из светло-серого бетона, стены в 12 блоков: фон без окружения. */
    private static void studio(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int x0 = (int) CX - 10, z0 = (int) CZ - 10;
        for (BlockPos pos : BlockPos.betweenClosed(x0, FLOOR, z0, x0 + 20, FLOOR + 12, z0 + 20)) {
            boolean wall = pos.getX() == x0 || pos.getX() == x0 + 20 || pos.getZ() == z0 || pos.getZ() == z0 + 20;
            Block b = pos.getY() == FLOOR ? Blocks.LIGHT_GRAY_CONCRETE : wall ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.AIR;
            level.setBlock(pos, b.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.getEntitiesOfClass(Entity.class, new AABB(x0 - 5, FLOOR - 5, z0 - 5, x0 + 25, FLOOR + 20, z0 + 25),
                e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
    }

    private static <T extends CastellanConstruct> T spawn(ServerPlayer p, EntityType<T> type, double x, double z, float yaw, boolean ai) {
        T mob = type.create(p.serverLevel());
        mob.moveTo(x, FLOOR + 1, z, yaw, 0);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setNoAi(!ai);
        mob.setPersistenceRequired();
        p.serverLevel().addFreshEntity(mob);
        return mob;
    }

    /** Камера (полёт) из точки на середину сущности; высота — от пола. */
    private static void camera(ServerPlayer p, double x, double h, double z, Entity target) {
        double y = FLOOR + 1 + h;
        double dx = target.getX() - x, dy = target.getY() + target.getBbHeight() * 0.5 - (y + p.getEyeHeight()), dz = target.getZ() - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.connection.teleport(x, y, z, yaw, pitch);
    }

    /** Четыре ракурса модели, смотрящей на юг (+Z). */
    private static void views(ScenarioRunner r, String suffix) {
        double d = 4.2;
        double[][] at = {{0, d}, {d, 0}, {0, -d}, {d * 0.72, d * 0.72}};
        String[] names = {"front", "side", "back", "three_quarter"};
        for (int i = 0; i < 4; i++) {
            int k = i;
            r.server("ракурс " + names[k] + suffix, p -> camera(p, CX + at[k][0], 0.0, CZ + at[k][1], model));
            r.waitTicks(12);
            r.shot("klinkovik_" + names[k] + suffix);
        }
    }

    static void build(ScenarioRunner r) {
        // Сначала игрок у студии: сущность, созданная в незагруженном чанке, уходит на диск вместе с ним
        r.server("к студии", p -> {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.connection.teleport(CX, FLOOR + 3, CZ + 5, 180, 10);
        });
        r.waitTicks(60);
        r.server("студия", p -> {
            command(p, "gamerule doMobSpawning false");
            command(p, "gamerule doDaylightCycle false");
            command(p, "time set noon");
            command(p, "weather clear");
            command(p, "difficulty normal");
            p.setGameMode(GameType.CREATIVE);
            p.getInventory().clearContent();
            studio(p);
            model = spawn(p, ModEntities.KLINKOVIK.get(), CX, CZ, 0, false);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(40);
        r.expect("модель в мире", 5, p -> model.isAlive() && !model.isRemoved(), p -> "removed=" + model.getRemovalReason());
        r.expect("хитбокс по модели: 0,8 × 2,35", 5, p -> Math.abs(model.getBbWidth() - 0.8F) < 1e-3 && Math.abs(model.getBbHeight() - 2.35F) < 1e-3,
                p -> model.getBbWidth() + " × " + model.getBbHeight());
        views(r, "");
        r.client("хитбокс видно", mc -> mc.getEntityRenderDispatcher().setRenderHitBoxes(true));
        r.server("хитбокс спереди", p -> camera(p, CX + 1.6, 0.0, CZ + 3.6, model));
        r.waitTicks(10);
        r.shot("klinkovik_hitbox");
        r.client("хитбокс скрыть", mc -> mc.getEntityRenderDispatcher().setRenderHitBoxes(false));

        r.server("теневой облик", p -> ShadowMark.set(model, true));
        r.waitTicks(10);
        r.expect("теневая метка", 5, p -> ShadowMark.isMarked(model), p -> "");
        views(r, "_shadow");

        // ===== Сравнение с игроком: камера третьего лица спереди, игрок между двумя =====
        r.server("рядом с игроком", p -> {
            ShadowMark.set(model, false);
            model.moveTo(CX - 1.6, FLOOR + 1, CZ, 0, 0);
            second = spawn(p, ModEntities.KLINKOVIK.get(), CX + 1.6, CZ, 0, false);
            ShadowMark.set(second, true);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.connection.teleport(CX, FLOOR + 1, CZ, 0, 0);
        });
        r.client("третье лицо спереди", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        r.waitTicks(30);
        r.shot("klinkovik_vs_player");
        r.client("первое лицо", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // ===== Позы и анимации =====
        r.server("строй", p -> {
            model.setConstructPose(CastellanConstruct.POSE_GUARD);
            camera(p, CX - 1.6 + 2.6, 0.2, CZ + 3.4, model);
        });
        r.waitTicks(20);
        r.shot("klinkovik_guard");
        r.server("удар", p -> {
            model.setConstructPose(CastellanConstruct.POSE_NONE);
            model.triggerAnim("action", "attack");
        });
        r.waitTicks(2);
        r.shot("klinkovik_attack_raise");
        r.waitTicks(1);
        r.shot("klinkovik_attack_strike");
        r.server("получение урона", p -> model.hurt(p.damageSources().generic(), 1));
        r.waitTicks(1);
        r.shot("klinkovik_hurt");
        r.expect("после урона жив", 5, p -> model.isAlive(), p -> String.valueOf(model.getHealth()));
        r.server("шаг: второй идёт на камеру", p -> {
            second.setNoAi(false);
            second.getNavigation().moveTo(CX + 1.6, FLOOR + 1, CZ + 8, 0.8);
            camera(p, CX + 5.5, 0.4, CZ + 5, second);
        });
        r.waitTicks(14);
        r.shot("klinkovik_walk");
        r.server("смерть", p -> {
            second.discard();
            camera(p, CX - 1.6 + 3.0, 0.2, CZ + 3.0, model);
        });
        r.waitTicks(10);
        r.server("убить", p -> model.kill());
        r.waitTicks(6);
        r.shot("klinkovik_death_mid");
        r.waitTicks(8);
        r.shot("klinkovik_death_end");
        r.client("интерфейс обратно", mc -> mc.options.hideGui = false);
    }
}
