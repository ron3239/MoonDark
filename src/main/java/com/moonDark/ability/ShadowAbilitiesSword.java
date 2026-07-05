package com.moonDark.ability;

import com.moonDark.effects.AbillitiesEffects;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowStats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;


import java.util.List;

public class ShadowAbilitiesSword {



    public static void onKill(Player player, LivingEntity target) {
        MonarchStats stats = MonarchManager.get(player);
        int level = stats.getLevel();
        int kills = ShadowStats.getShadowKills(player);

        int baseChance = 10;
        int monarchBonus = level;  // 1% за уровень
        int killBonus = kills / 50;

        int chance = baseChance + monarchBonus + killBonus;
        chance = Math.min(chance, 95);

        if (player.getRandom().nextInt(100) < chance) {
            transformToShadow(target, player);
        }
    }

    public static void orderShadowsToAttack(Player player, LivingEntity target) {
        ShadowArmy army = ArmyManager.getArmy(player);
        army.orderAllToAttack(target);
    }

    private static void transformToShadow(LivingEntity target, Player player) {
        ShadowEntity shadow = ShadowEntityFactory.createTemporaryFromMob(target, player);
        target.level().addFreshEntity(shadow);
        shadow.setOwner(player);

        ShadowArmy army = ArmyManager.getArmy(player);
        army.addTemporaryWarrior(shadow);

        // Удаляем оригинального моба
        target.discard();

        // Эффекты
        AbillitiesEffects.spawnTransformEffects(target);

    }


}

