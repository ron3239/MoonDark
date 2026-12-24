package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.WarriorSkill;
import com.moonDark.client.domain.DomainAppear;
import com.moonDark.client.domain.DomainScreen;
import com.moonDark.domain.*;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import static com.moonDark.domain.DomainResource.VOID_PEARL;

final class SkillsScenario {
    private int id;
    private ShadowMageEntity mage;
    private Mob first, second;

    static void build(ScenarioRunner r) {
        new SkillsScenario().run(r);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    private static DomainManager.Plot plot(ServerPlayer p) {
        return DomainManager.get(p.server).existing(p.getUUID());
    }

    private void run(ScenarioRunner r) {
        r.client("Русский язык", mc -> {
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(60);
        r.server("Монарх с рабочим", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 20);
            var zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(p.position());
            ArmyManager.getArmy(p).saveToCollection(ShadowConversion.convert(zombie, p));
            zombie.discard();
            com.moonDark.player.tree.PlayerTree.grant(p, com.moonDark.player.tree.PlayerTreeNode.DOMAIN);
            Domain.enter(p);
        });
        r.expect("Владения", 200, p -> Domain.inRts(p) && Minecraft.getInstance().screen instanceof DomainScreen
                && !DomainAppear.running(), p -> p.level().dimension().toString());
        r.server("Проверки до покупки", p -> {
            var plot = plot(p);
            id = plot.nextBuildingId();
            Building b = new Building(id, BuildingType.SCRIPTORIUM, -16, 0, 0);
            b.targetLevel = 1;
            plot.buildings.put(id, b);
            DomainLogic.finishAll(p.server, plot);
            plot.storage.add(VOID_PEARL, 3, plot.capacity(false));
            check(Scriptorium.research(p, id, "dash") != null, "Изучение без рабочего");
            String worker = ArmyManager.getArmy(p).getAllRecords().iterator().next().getId();
            check(DomainLogic.assign(p, worker, id) == null, "Назначение рабочего");
            check(Scriptorium.research(p, id, "rain") != null, "Не хватает жемчужин");
            check(Scriptorium.research(p, id, "unknown") != null, "Неизвестный навык");
            check(Scriptorium.research(p, -1, "dash") != null, "Неверное здание");
            check(plot.storage.get(VOID_PEARL) == 3, "Списание при отказе");
            plot.storage.add(VOID_PEARL, 34, plot.capacity(false)); // 37: «Рывок» и ещё 34
            DomainLogic.changed(p.server, plot);
            r.ok("Сервер отклонил 4 неверных запроса", "3/3");
        });
        r.waitTicks(20);
        r.client("Исследования", mc -> ((DomainScreen) mc.screen).debugResearch(id));
        r.waitTicks(10);
        r.shot("research_panel");
        r.client("Начать «Рывок»", mc -> {
            int[] at = ((DomainScreen) mc.screen).debugSkill("dash");
            check(at != null, "Навыка нет в списке");
            mc.screen.mouseClicked(at[0], at[1], 0);
        });
        r.expect("Изучение началось, но не закончилось", 40, p -> plot(p).buildings.get(id).transmuteTarget.equals("dash")
                && !MonarchManager.get(p).knows(WarriorSkill.DASH), p -> plot(p).buildings.get(id).transmuteTarget);
        r.waitTicks(40);
        r.shot("research_progress");
        r.server("Второй навык сразу нельзя", p -> {
            check(Scriptorium.research(p, id, "parry") != null, "Два навыка сразу");
            DomainLogic.debugSpeed = 1000;
        });
        r.expect("Рывок на сервере и клиенте", 50, p -> MonarchManager.get(p).knows(WarriorSkill.DASH)
                && MonarchManager.getClientStats(Minecraft.getInstance().player).knows(WarriorSkill.DASH)
                && plot(p).storage.get(VOID_PEARL) == 34, p -> "Остаток " + plot(p).storage.get(VOID_PEARL));
        r.shot("skills");
        r.server("Все исследования", p -> {
            check(Scriptorium.research(p, id, "dash") != null, "Повторная покупка");
            var plot = plot(p);
            check(Scriptorium.research(p, id, "execute") != null, "Скрипторий 1 уровня открывает только первые навыки");
            plot.buildings.get(id).level = 7;
            int sum = 0;
            for (var skill : WarriorSkill.values()) {
                if (skill == WarriorSkill.DASH) continue;
                sum += skill.pearls;
                plot.storage.add(VOID_PEARL, skill.pearls, 100000);
                check(Scriptorium.research(p, id, skill.id) == null, skill.id);
                for (int i = 0; i < 10 && !plot.buildings.get(id).transmuteTarget.isEmpty(); i++) DomainLogic.tick(p.server);
                DomainLogic.tick(p.server);
                check(MonarchManager.get(p).knows(skill), "Изучен " + skill.id);
            }
            check(plot.storage.get(VOID_PEARL) == 34, "Остаток " + plot.storage.get(VOID_PEARL));
            r.ok("Изучены все навыки", WarriorSkill.values().length + ", жемчужин " + (sum + 3));
            DomainLogic.debugSpeed = 1;
            DomainLogic.changed(p.server, plot);
        });
        r.waitTicks(20);
        r.shot("research_done");
        r.server("Выход", p -> {
            Domain.leave(p);
        });
        r.waitTicks(20);
        r.server("Одна и две цели", p -> {
            p.server.setDifficulty(Difficulty.NORMAL, true);
            mage = ModEntities.SHADOW_MAGE.get().create(p.level());
            mage.setOwner(p);
            position(p, mage, 0);
            first = EntityType.HUSK.create(p.level());
            position(p, first, 4);
            mage.performRangedAttack(first, 1);
        });
        // Черепа вылетают на тике броска, а не сразу: рука успевает выпрямиться
        r.expect("Залп по одной цели", ShadowMageEntity.CAST_TICK + 6, p -> skulls().size() == 3 && !mage.isAueAttacking(),
                p -> "Черепов " + skulls().size());
        r.server("Вторая цель", p -> {
            skulls().forEach(ShadowSkullProjectile::discard);
            second = EntityType.HUSK.create(p.level());
            position(p, second, 5);
            mage.setNoAi(false);
        });
        r.expect("Маг сам начинает ливень по двум целям", 180, p -> mage.isAueAttacking(),
                p -> "Цель " + mage.getTarget());
        r.waitTicks(32);
        r.expect("Обе цели получили урон", 20, p -> first.getHealth() < first.getMaxHealth()
                && second.getHealth() < second.getMaxHealth(), p -> first.getHealth() + "/" + second.getHealth());
        r.waitTicks(100);
        r.server("Атака во время перезарядки", p -> {
            first = EntityType.HUSK.create(p.level());
            position(p, first, 4);
            second = EntityType.HUSK.create(p.level());
            position(p, second, 5);
        });
        r.expect("Автоматический залп при перезарядке ливня", 130,
                p -> !mage.isAueAttacking() && mage.level().getEntitiesOfClass(ShadowSkullProjectile.class,
                        mage.getBoundingBox().inflate(9), s -> s.getOwner() == mage).size() == 3,
                p -> "Цель " + mage.getTarget());
        r.expect("Череп ослабил врага", 15,
                p -> first.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                        || second.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS),
                p -> first.getHealth() + "/" + second.getHealth());
    }

    private java.util.List<ShadowSkullProjectile> skulls() {
        return mage.level().getEntitiesOfClass(ShadowSkullProjectile.class,
                mage.getBoundingBox().inflate(6), s -> s.getOwner() == mage);
    }

    private static void position(ServerPlayer p, Mob mob, int dx) {
        mob.moveTo(p.position().add(dx, 4, 0));
        mob.setNoGravity(true);
        mob.setNoAi(true);
        p.level().addFreshEntity(mob);
    }
}
