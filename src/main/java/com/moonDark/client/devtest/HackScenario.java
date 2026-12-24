package com.moonDark.client.devtest;

import com.moonDark.army.Warriors;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.item.Items;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;

/** Сценарий «взлом»: убийство мечом превращает моба в теневого воина — готового по шаблону или его же типа. */
final class HackScenario {

    private HackScenario() {
    }

    private static final List<EntityType<? extends Mob>> TYPES = List.of(EntityType.ZOMBIE, EntityType.SKELETON,
            EntityType.WITCH, EntityType.CREEPER, EntityType.PIGLIN, EntityType.VILLAGER);
    private static final List<Mob> victims = new ArrayList<>();

    /** Каким воином встаёт моб: шаблон из warriors.json или он сам. */
    private static EntityType<?> expected(EntityType<?> type) {
        var template = com.moonDark.entity.ShadowAssignments.template(type);
        return template == null ? type : template.getEntityType();
    }

    private static List<Mob> warriors(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40),
                m -> p.getUUID().equals(Warriors.owner(m)));
    }

    private static String state(ServerPlayer p) {
        StringBuilder sb = new StringBuilder("воинов=").append(warriors(p).size()).append(":");
        for (Mob m : warriors(p)) {
            sb.append(' ').append(EntityType.getKey(m.getType()).getPath()).append(ShadowMark.isMarked(m) ? "[тень]" : "")
                    .append("→").append(m.getTarget() == null ? "-" : EntityType.getKey(m.getTarget().getType()).getPath());
        }
        return sb.toString();
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 100 уровня с мечом", p -> {
            p.server.setDifficulty(Difficulty.NORMAL, true);
            p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(),
                    "time set noon");
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MOONDARK_SWORD.get()));
            p.teleportTo(0.5, -60, 0.5);
        });
        r.server("мобы вокруг", p -> {
            victims.clear();
            int i = 0;
            for (EntityType<? extends Mob> type : TYPES) {
                Mob mob = type.create(p.serverLevel());
                mob.moveTo(-5 + i * 2, -60, 4, 180, 0);
                mob.setNoAi(true);
                if (type == EntityType.SKELETON) mob.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.BOW));
                p.serverLevel().addFreshEntity(mob);
                victims.add(mob);
                i++;
            }
        });
        r.waitTicks(10);
        // Бьём каждого мечом, пока не умрёт (шанс взлома на 100 уровне — 97%)
        r.repeat("убить мечом", 600, p -> {
            for (Mob mob : victims) {
                if (!mob.isAlive()) continue;
                if (p.tickCount % 12 != 0) return false;
                p.teleportTo(mob.getX(), mob.getY(), mob.getZ() - 2);
                p.attack(mob);
                return false;
            }
            return true;
        });
        r.waitTicks(10);
        r.expect("каждый стал воином по шаблону или своего типа", 40, p -> {
            List<Mob> w = warriors(p);
            int matched = 0;
            for (EntityType<? extends Mob> type : TYPES) {
                if (w.stream().anyMatch(m -> m.getType() == expected(type)
                        && (m instanceof com.moonDark.entity.ShadowEntity || ShadowMark.isMarked(m)))) matched++;
            }
            return matched >= TYPES.size() - 1; // 97%: одному может не повезти
        }, HackScenario::state);
        r.client("смотреть на воинов", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        r.server("встать перед воинами", p -> p.teleportTo(0.5, -60, -6));
        r.server("посмотреть на воинов", p -> p.connection.teleport(0.5, -60, -6, 0, 10));
        r.waitTicks(20);
        r.shot("hacked_army");
        r.server("враг", p -> {
            Mob husk = EntityType.HUSK.create(p.serverLevel());
            husk.moveTo(2.5, -60, 10, 0, 0);
            p.serverLevel().addFreshEntity(husk);
            victims.clear();
            victims.add(husk);
        });
        r.expect("воины атакуют врага, а не игрока", 200, p -> {
            boolean anyOnHusk = false;
            for (Mob m : warriors(p)) {
                if (m.getTarget() == p) return false;
                if (m.getTarget() == victims.get(0) || !victims.get(0).isAlive()) anyOnHusk = true;
            }
            return anyOnHusk;
        }, HackScenario::state);
        r.expect("игрок жив", 5, p -> p.isAlive(), HackScenario::state);
        // Коллекция показывает настоящую модель моба, меню приказов не накладывается
        r.server("воины в коллекцию", p -> {
            var army = com.moonDark.stats.ArmyManager.getArmy(p);
            army.clearCollection();
            for (Mob m : warriors(p)) army.saveToCollection(m);
            com.moonDark.stats.ArmyManager.syncToClient(p);
        });
        r.waitTicks(10);
        r.client("открыть коллекцию", mc -> {
            mc.options.guiScale().set(0); // окно подстраивается под масштаб интерфейса
            mc.resizeDisplay();
            var screen = new com.moonDark.client.gui.CollectionScreen();
            mc.setScreen(screen);
            screen.select(1);
        });
        r.waitTicks(40);
        r.shot("collection");
        r.client("коллекция при масштабе 1", mc -> {
            mc.options.guiScale().set(1);
            mc.resizeDisplay();
        });
        r.waitTicks(10);
        r.shot("collection_gui1");
        r.client("открыть меню приказов", mc -> {
            mc.options.guiScale().set(0);
            mc.resizeDisplay();
            mc.setScreen(new com.moonDark.client.gui.ArmyRadialScreen());
        });
        r.waitTicks(10);
        r.shot("radial");
        r.client("закрыть", mc -> mc.setScreen(null));
    }
}
