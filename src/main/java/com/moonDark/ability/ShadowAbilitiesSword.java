package com.moonDark.ability;

import com.moonDark.effects.AbillitiesEffects;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.player.MonarchLeveling;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowStats;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;


import java.util.List;

public class ShadowAbilitiesSword {


    public static void onKill(Player player, LivingEntity target) {
        // Шанс по уровню Монарха (геймкарта: 0,2% → 97%), без счётчика неудач.
        // Чёрный список moon_dark:hack_blacklist и воины армии не взламываются
        if (!MonarchLeveling.canBeHacked(target)) return;
        if (target instanceof com.moonDark.rift.castellan.CastellanBoss && hasOwnCopy(player, target)) return;
        MonarchStats stats = MonarchManager.get(player);
        if (player.getRandom().nextDouble() < stats.getHackChance()) {
            transformToShadow(target, player);
        }
    }

    /**
     * Босс Цитадели взламывается один раз (геймкарта): у игрока уже есть такой воин — в коллекции
     * или на поле.
     */
    public static boolean hasOwnCopy(Player player, LivingEntity target) {
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        ShadowArmy army = ArmyManager.getArmy(player);
        for (com.moonDark.stats.ShadowRecord record : army.getAllRecords()) {
            if (type.equals(record.getSourceType())) return true;
        }
        for (net.minecraft.world.entity.Mob mob : army.getAllActiveWarriors()) {
            if (!mob.isAlive()) continue;
            if (mob.getType() == target.getType()
                    || mob instanceof com.moonDark.entity.ShadowEntity shadow && type.equals(shadow.sourceId())) return true;
        }
        return false;
    }

    public static void orderShadowsToAttack(Player player, LivingEntity target) {
        ShadowArmy army = ArmyManager.getArmy(player);
        army.orderAllToAttack(target);
    }

    private static void transformToShadow(LivingEntity target, Player player) {
        // Моб возрождается своим же типом (родные атаки и анимации), теневым и верным игроку;
        // если оригинал сохранить нельзя — шаблон MoonDark (ShadowConversion)
        net.minecraft.world.entity.Mob shadow = com.moonDark.army.ShadowConversion.convert(target, player);

        ShadowArmy army = ArmyManager.getArmy(player);
        army.addTemporaryWarrior(shadow);

        // Лут уже выпал при смерти, а опыт ванилла выдаёт только после анимации смерти,
        // которую discard() обрывает: выдаём его сразу
        if (target.level() instanceof ServerLevel serverLevel) {
            ExperienceOrb.award(serverLevel, target.position(), target.getExperienceReward(serverLevel, player));
        }
        target.discard();

        AbillitiesEffects.spawnTransformEffects(target, com.moonDark.army.Warriors.role(shadow),
                com.moonDark.player.MonarchLeveling.isBoss(target));
        boolean boss = com.moonDark.player.MonarchLeveling.isBoss(target);
        com.moonDark.effects.MoonEffects.rise(shadow, !boss); // у босса свой громкий звук
        if (shadow instanceof com.moonDark.rift.castellan.CastellanConstruct) com.moonDark.effects.MoonEffects.circuitWave(shadow);
    }

    // ===== ОБМЕН МЕСТАМИ =====
    public static void swapWithWarrior(Player player, net.minecraft.world.entity.Mob warrior) {
        Level level = player.level();
        if (level.isClientSide) return;

        Vec3 playerPos = player.position();
        Vec3 warriorPos = warrior.position();

        // Телепортируем игрока на место воина
        player.teleportTo(warriorPos.x, warriorPos.y, warriorPos.z);

        // Телепортируем воина на место игрока
        warrior.teleportTo(playerPos.x, playerPos.y, playerPos.z);

        // Эффекты
        spawnSwapEffects(level, playerPos, warriorPos);
        player.playSound(net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, 1.0f, 1.0f);

        player.sendSystemMessage(
                net.minecraft.network.chat.Component.literal("§5✦ Обмен местами с §d" +
                        warrior.getName().getString() + "§5!")
        );
    }

    private static void spawnSwapEffects(Level level, Vec3 pos1, Vec3 pos2) {
        if (!(level instanceof ServerLevel serverLevel)) return;


// ===== ФИОЛЕТОВАЯ ЛИНИЯ МЕЖДУ ТОЧКАМИ =====
        for (int i = 0; i < 30; i++) {
            double progress = (double) i / 30;
            double x = pos1.x + (pos2.x - pos1.x) * progress;
            double y = pos1.y + 1 + (pos2.y - pos1.y) * progress;
            double z = pos1.z + (pos2.z - pos1.z) * progress;

            // Основная линия (фиолетовые искры)
            serverLevel.sendParticles(
                    ParticleTypes.ENCHANT,
                    x, y, z,
                    3,
                    0.03, 0.03, 0.03,
                    0
            );

            // Дымка вокруг линии (фиолетовый туман)
            if (i % 3 == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.DRAGON_BREATH,
                        x + (Math.random() - 0.5) * 0.3,
                        y + (Math.random() - 0.5) * 0.3,
                        z + (Math.random() - 0.5) * 0.3,
                        1,
                        0, 0, 0,
                        0
                );
            }
        }
    }


}

