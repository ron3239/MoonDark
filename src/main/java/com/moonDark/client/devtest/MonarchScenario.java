package com.moonDark.client.devtest;

import com.moonDark.army.ArmyOrder;
import com.moonDark.army.ArmyOrders;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.player.MonarchDefense;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;

/** Сценарий «Монарх»: аура, броня, HUD, приказы армии, пробитие ауры. */
final class MonarchScenario {

    private MonarchScenario() {
    }

    private static ShadowEntity warrior;

    private static String state(ServerPlayer p) {
        return "уровень=" + MonarchManager.get(p).getLevel() + " аура=" + p.getAbsorptionAmount() + "/" + p.getMaxAbsorption()
                + " броня=" + p.getAttributeValue(Attributes.ARMOR) + " здоровье=" + p.getMaxHealth()
                + " КД ауры=" + MonarchDefense.isAuraOnCooldown(p)
                + (warrior == null ? "" : " воин: приказ=" + warrior.getOrder() + " до игрока=" + String.format("%.1f", warrior.distanceTo(p))
                + " точка=" + warrior.getHoldPos() + " жив=" + warrior.isAlive());
    }

    static void build(ScenarioRunner r) {
        r.server("стать Монархом 60 уровня", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 60);
            com.moonDark.player.tree.PlayerTree.grant(p, com.moonDark.player.tree.PlayerTreeNode.AURA);
            p.setGameMode(GameType.SURVIVAL);
            // Воины — Monster: на «Мирной» сложности игра их удаляет
            p.server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            p.teleportTo(0.5, -60, 0.5);
        });
        r.expect("аура набирается до 10", 500, p -> p.getAbsorptionAmount() > 9.99F && p.getMaxAbsorption() == 10, MonarchScenario::state);
        r.expect("броня и здоровье от уровня", 40, p -> p.getAttributeValue(Attributes.ARMOR) >= 11.9
                && p.getMaxHealth() >= 31.9, MonarchScenario::state);
        r.client("вид от третьего лица", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        r.waitTicks(30);
        r.shot("aura_hud");
        r.client("вид от первого лица", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        r.server("временный воин", p -> {
            warrior = ModEntities.SHADOW_WARRIOR.get().create(p.serverLevel());
            warrior.setOwner(p);
            warrior.moveTo(p.getX() + 2, p.getY(), p.getZ());
            p.serverLevel().addFreshEntity(warrior);
            ArmyManager.getArmy(p).addTemporaryWarrior(warrior);
        });
        r.waitTicks(10);
        r.server("приказ: держать позицию", p -> ArmyOrders.apply(p, ArmyOrder.HOLD, null));
        r.server("уйти на 16 блоков", p -> p.teleportTo(p.getX() + 16, p.getY(), p.getZ()));
        r.waitTicks(80);
        r.expect("воин держит позицию", 5, p -> warrior.getHoldPos() != null
                && warrior.blockPosition().distManhattan(warrior.getHoldPos()) <= 2 && warrior.distanceTo(p) > 10,
                MonarchScenario::state);
        r.server("приказ: следовать", p -> ArmyOrders.apply(p, ArmyOrder.FOLLOW, null));
        r.expect("воин пришёл", 200, p -> warrior.distanceTo(p) < 6, MonarchScenario::state);

        r.server("сильный удар", p -> p.hurt(p.damageSources().generic(), 30));
        r.expect("пробитая аура в КД", 40, MonarchDefense::isAuraOnCooldown, MonarchScenario::state);
        r.expect("игрок жив", 5, p -> p.isAlive(), MonarchScenario::state);
        r.server("убрать воина", p -> warrior.discard());
    }
}
