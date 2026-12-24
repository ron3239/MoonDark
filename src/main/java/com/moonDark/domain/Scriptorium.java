package com.moonDark.domain;

import com.moonDark.army.WarriorSkill;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Скрипторий (геймкарта, разделы 4 и 8; правки 4): навыки класса воинов за Жемчужины Пустоты.
 * Монарх выбирает навык, жемчужины берутся сразу, дальше над ним работают воины в здании: работа
 * складывается, поэтому вдвоём — вдвое быстрее. Без рабочих изучение стоит, отмена возвращает жемчужины.
 * Изученное действует на всех воинов класса. Скрипторий работает и без владельца в сети: навык
 * ждёт его в данных участка ({@link DomainManager.Plot#researched}).
 */
public final class Scriptorium {

    private Scriptorium() {
    }

    @Nullable
    private static Building find(DomainManager.Plot plot, int id) {
        Building b = plot == null ? null : plot.buildings.get(id);
        return b == null || b.type != BuildingType.SCRIPTORIUM || b.level < 1 ? null : b;
    }

    /** Начать изучение. @return причина отказа или null */
    @Nullable
    public static Component research(ServerPlayer player, int id, String skillId) {
        if (!Domain.inRts(player) || !PlayerClasses.isMonarch(player))
            return Component.translatable("message.moon_dark.domain.only_monarch");
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = find(plot, id);
        WarriorSkill skill = WarriorSkill.byId(skillId);
        if (b == null || skill == null) return Component.translatable("research.moon_dark.invalid");
        if (MonarchManager.get(player).knows(skill) || plot.researched.contains(skill.id))
            return Component.translatable("research.moon_dark.known");
        if (b.level < skill.level) return Component.translatable("research.moon_dark.level", skill.level);
        if (!b.transmuteTarget.isEmpty()) return Component.translatable("research.moon_dark.busy");
        for (Building other : plot.buildings.values()) {
            if (other.type == BuildingType.SCRIPTORIUM && other.transmuteTarget.equals(skill.id))
                return Component.translatable("research.moon_dark.busy");
        }
        if (b.workers.isEmpty()) return Component.translatable("research.moon_dark.worker");
        if (!plot.storage.takeOne(DomainResource.VOID_PEARL, skill.pearls))
            return Component.translatable("research.moon_dark.cost", skill.pearls);
        b.transmuteTarget = skill.id;
        b.paid = skill.pearls;
        b.buffer = 0;
        DomainLogic.changed(player.server, plot);
        return null;
    }

    @Nullable
    public static Component cancel(ServerPlayer player, int id) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = find(plot, id);
        if (b == null || b.transmuteTarget.isEmpty()) return Component.translatable("research.moon_dark.invalid");
        Production.stop(plot, b);
        DomainLogic.changed(player.server, plot);
        return null;
    }

    /** Такт раз в секунду у Скриптория с рабочими. */
    static boolean tick(MinecraftServer server, DomainManager.Plot plot, Building b) {
        if (b.transmuteTarget.isEmpty()) return false;
        WarriorSkill skill = WarriorSkill.byId(b.transmuteTarget);
        if (skill == null) { // навык убран из мода
            Production.stop(plot, b);
            return true;
        }
        b.buffer += b.workSpeed() * DomainLogic.debugSpeed;
        if (b.buffer < skill.work()) return true;
        b.paid = 0; // жемчужины потрачены
        Production.stop(plot, b);
        plot.researched.add(skill.id);
        syncOwner(server, plot);
        return true;
    }

    /** Отдать владельцу изученное и обновить копию навыков Ремесленников. */
    static void syncOwner(MinecraftServer server, DomainManager.Plot plot) {
        ServerPlayer owner = plot.owner() == null ? null : server.getPlayerList().getPlayer(plot.owner());
        if (owner == null) return;
        MonarchStats stats = MonarchManager.get(owner);
        if (!plot.researched.isEmpty()) {
            for (String id : plot.researched) {
                WarriorSkill skill = WarriorSkill.byId(id);
                if (skill == null || stats.knows(skill)) continue;
                stats.learn(skill);
                owner.displayClientMessage(Component.translatable("research.moon_dark.done", skill.title(), skill.role.displayName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE), false);
                owner.playNotifySound(net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.2F);
            }
            plot.researched.clear();
            DomainManager.get(server).setDirty();
            MonarchManager.syncToClient(owner);
        }
        plot.quickHands = stats.knows(WarriorSkill.QUICK_HANDS);
        plot.thrift = stats.knows(WarriorSkill.THRIFT);
    }

    /** Секунд до конца при нынешних рабочих; -1 — рабочих нет. */
    public static int secondsLeft(Building b, WarriorSkill skill) {
        double speed = b.workSpeed();
        double done = skill.id.equals(b.transmuteTarget) ? b.buffer : 0;
        return speed <= 0 ? -1 : (int) Math.ceil((skill.work() - done) / speed);
    }
}
