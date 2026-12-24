package com.moonDark.client.devtest;

import com.moonDark.MoonDark;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;

/**
 * Сценарий {@code mobs}: мобы Аскадара и Малхора и шаблоны теневых воинов в студии (покой, удар),
 * затем каждый моб разлома сражается с мишенью: доходит, бьёт и наносит урон.
 */
final class MobsScenario {

    private static final double CX = 400.5, CZ = 400.5;
    private static final int FLOOR = -61;
    private static final String[] RIFT = {"drake_ohotnik", "drakon_strazh", "zvezdny_zmey", "zvezdny_starejshina", "oskolok_peshka", "slepoy_slon", "pustaya_ladya", "bezymyanny_ferz"};
    private static final String[] WARRIORS = {"shadow_warrior", "shadow_mage", "shadow_healer", "shadow_tank", "shadow_artisan"};

    private static Mob model, target;

    private MobsScenario() {
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static void studio(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int x0 = (int) CX - 12, z0 = (int) CZ - 12;
        level.getEntitiesOfClass(Entity.class, new AABB(x0 - 5, FLOOR - 5, z0 - 5, x0 + 30, FLOOR + 20, z0 + 30), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(x0, FLOOR, z0, x0 + 24, FLOOR + 14, z0 + 24)) {
            boolean wall = pos.getX() == x0 || pos.getX() == x0 + 24 || pos.getZ() == z0 || pos.getZ() == z0 + 24;
            level.setBlock(pos, (pos.getY() == FLOOR || wall ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static Mob spawn(ServerPlayer p, EntityType<?> type, double x, double z, float yaw, boolean ai) {
        Mob mob = (Mob) type.create(p.serverLevel());
        mob.moveTo(x, FLOOR + 1, z, yaw, 0);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setNoAi(!ai);
        mob.setPersistenceRequired();
        p.serverLevel().addFreshEntity(mob);
        return mob;
    }

    private static EntityType<?> type(String id) {
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, id));
    }

    private static void camera(ServerPlayer p, double x, double h, double z, double tx, double th, double tz) {
        double dx = tx - x, dy = th - h - p.getEyeHeight(), dz = tz - z;
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.connection.teleport(x, FLOOR + 1 + h, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    static void build(ScenarioRunner r) {
        r.server("к студии", p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.connection.teleport(CX, FLOOR + 3, CZ + 8, 180, 10);
        });
        r.waitTicks(60);
        r.server("студия", p -> {
            for (String c : new String[]{"gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon", "weather clear", "difficulty normal"}) command(p, c);
            p.getInventory().clearContent();
            studio(p);
        });
        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        r.waitTicks(20);
        for (String[] group : new String[][]{WARRIORS, RIFT}) {
            for (String id : group) {
                r.server("показать " + id, p -> {
                    if (model != null) model.discard();
                    model = spawn(p, type(id), CX, CZ, 0, false);
                    double d = 2.2 + model.getBbHeight() * 1.15 + model.getBbWidth() * 0.6;
                    camera(p, CX + d * 0.6, Math.max(0, model.getBbHeight() * 0.7 - 1.2), CZ + d * 0.8, CX, model.getBbHeight() * 0.55, CZ);
                });
                r.waitTicks(16);
                r.shot(id);
                r.server("удар " + id, p -> ((GeoEntity) model).triggerAnim("action", id.equals("shadow_healer") ? "heal" : id.equals("shadow_mage") ? "attack_fire" : "attack"));
                r.waitTicks(5);
                r.shot(id + "_attack");
            }
        }
        for (String id : RIFT) {
            r.server("бой " + id, p -> {
                studio(p);
                target = spawn(p, type("shadow_tank"), CX - 5, CZ, 0, false);
                // Дикие мобы разлома бьют по площади только игроков и воинов Монарха
                ((com.moonDark.entity.ShadowEntity) target).setOwner(p);
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                target.setHealth(1000);
                model = spawn(p, type(id), CX + 5, CZ, 90, true);
                model.setTarget(target);
                camera(p, CX, 5, CZ + 11, CX, 1, CZ);
            });
            r.expect(id + " наносит урон", 500, p -> {
                if (model.getTarget() == null) model.setTarget(target);
                return target.getHealth() < 1000;
            }, p -> "здоровье мишени " + target.getHealth() + ", расстояние " + model.distanceTo(target) + ", жив " + model.isAlive());
            r.shot(id + "_fight");
            r.waitTicks(80);
            r.shot(id + "_fight2");
        }
        r.server("убрать", MobsScenario::studio);
        r.client("интерфейс обратно", mc -> mc.options.hideGui = false);
    }
}
