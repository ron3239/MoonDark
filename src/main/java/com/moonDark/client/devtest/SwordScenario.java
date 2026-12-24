package com.moonDark.client.devtest;

import com.moonDark.client.sword.SwordMotion;
import com.moonDark.item.Items;
import com.moonDark.item.MoonDark.SwordLook;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Сценарий {@code sword}: облики меча Монарха в руке и в окне, фазы каждого взмаха от первого и третьего лица,
 * живой удар по мобу — урон и движение начинаются в одном тике.
 */
final class SwordScenario {

    private static final float[] PHASES = {0.1F, 0.2F, 0.28F, 0.42F, 0.7F};
    private static final String[] MOVES = {"slash", "backhand", "cleave", "chop", "thrust"};
    private static Cow target;
    private static float health;

    private SwordScenario() {
    }

    static void build(ScenarioRunner r) {
        r.server("меч в руке", p -> {
            p.setGameMode(GameType.CREATIVE);
            p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), "time set 5000");
            p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0, 4);
            give(p, SwordLook.ECLIPSE);
            for (SwordLook look : SwordLook.values()) p.getInventory().setItem(1 + look.ordinal(), look.on(new ItemStack(Items.MOONDARK_SWORD.get())));
        });
        r.waitTicks(30);
        for (SwordLook look : SwordLook.values()) {
            r.server("облик " + look, p -> give(p, look));
            r.waitTicks(14);
            r.shot("look_" + look.ordinal() + "_first");
            camera(r, CameraType.THIRD_PERSON_FRONT);
            r.shot("look_" + look.ordinal() + "_third");
            camera(r, CameraType.FIRST_PERSON);
        }
        r.server("облик 0", p -> give(p, SwordLook.ECLIPSE));
        r.waitTicks(14);
        for (int move = 0; move < MOVES.length; move++) {
            for (int i = 0; i < PHASES.length; i++) {
                int m = move;
                float at = PHASES[i];
                String name = "move_" + MOVES[m] + "_" + i;
                r.client("поза " + name, mc -> {
                    SwordMotion.frozenMove = m;
                    SwordMotion.frozen = at;
                });
                r.waitTicks(1);
                r.shot(name + "_first");
                camera(r, CameraType.THIRD_PERSON_FRONT);
                r.shot(name + "_third");
                camera(r, CameraType.THIRD_PERSON_BACK);
                r.shot(name + "_back");
                camera(r, CameraType.FIRST_PERSON);
            }
        }
        r.client("движение снова живое", mc -> SwordMotion.frozen = -1);
        r.server("цель перед игроком", p -> {
            p.setGameMode(GameType.SURVIVAL);
            target = EntityType.COW.create(p.serverLevel());
            target.moveTo(p.getX(), p.getY(), p.getZ() + 2, 180, 0);
            target.setNoAi(true);
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
            target.setHealth(500);
            health = 500;
            p.serverLevel().addFreshEntity(target);
        });
        r.waitTicks(25);
        for (int hit = 0; hit < 3; hit++) {
            r.client("удар " + hit, mc -> {
                mc.gameMode.attack(mc.player, mc.level.getEntity(target.getId()));
                mc.player.swing(InteractionHand.MAIN_HAND);
            });
            r.waitTicks(2);
            r.shot("hit_" + hit);
            r.expect("урон получен к моменту касания клинка", 3, p -> target.getHealth() < health, p -> target.getHealth() + " из " + health);
            r.server("запомнить здоровье", p -> health = target.getHealth());
            r.waitTicks(14);
        }
        r.server("убрать цель", p -> target.discard());
    }

    private static void give(ServerPlayer p, SwordLook look) {
        p.setItemInHand(InteractionHand.MAIN_HAND, look.on(new ItemStack(Items.MOONDARK_SWORD.get())));
    }

    private static void camera(ScenarioRunner r, CameraType type) {
        r.client("камера " + type, mc -> mc.options.setCameraType(type));
        r.waitTicks(1);
    }
}
