package com.moonDark.domain;

import com.moonDark.army.WarriorSkill;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class Scriptorium {
    private Scriptorium() {}

    @Nullable
    public static Component research(ServerPlayer player, int id, String skillId) {
        if (!Domain.inRts(player) || !PlayerClasses.isMonarch(player))
            return Component.translatable("message.moon_dark.domain.only_monarch");
        var plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(id);
        if (b == null || b.type != BuildingType.SCRIPTORIUM || b.level < 1)
            return Component.translatable("research.moon_dark.invalid");
        var army = ArmyManager.getArmy(player);
        if (b.workers.stream().noneMatch(w -> army.getFromCollection(w.recordId()) != null))
            return Component.translatable("research.moon_dark.worker");
        var stats = MonarchManager.get(player);
        for (WarriorSkill skill : WarriorSkill.values()) {
            if (!skill.id.equals(skillId)) continue;
            if (stats.knows(skill)) return Component.translatable("research.moon_dark.known");
            if (!plot.storage.takeOne(DomainResource.VOID_PEARL, skill.pearls))
                return Component.translatable("research.moon_dark.cost", skill.pearls);
            stats.learn(skill);
            MonarchManager.syncToClient(player);
            DomainLogic.changed(player.server, plot);
            return null;
        }
        return Component.translatable("research.moon_dark.invalid");
    }
}
