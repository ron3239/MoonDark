package com.moonDark.stats;

import com.moonDark.attachment.ModAttachments;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.network.SyncFullArmyPacket;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class ArmyManager {

    public static ShadowArmy getArmy(Player player) {
        ShadowArmy army = player.getData(ModAttachments.SHADOW_ARMY);
        army.setLevelCollectionLimit(com.moonDark.player.MonarchManager.get(player).getArmyLimit());
        army.setLevelBossLimit(com.moonDark.player.MonarchManager.get(player).getBossLimit());
        return army;
    }

    public static ShadowArmy getClientArmy(Player player) {
        ShadowArmy army = new ShadowArmy();
        army.load(player.getPersistentData().getCompound("ShadowArmy"));
        army.setLevelCollectionLimit(com.moonDark.player.MonarchManager.getClientStats(player).getArmyLimit());
        army.setLevelBossLimit(com.moonDark.player.MonarchManager.getClientStats(player).getBossLimit());
        return army;
    }

    public static void syncToClient(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            ShadowArmy army = getArmy(serverPlayer);
            SyncFullArmyPacket packet = new SyncFullArmyPacket(army.save());
            PacketDistributor.sendToPlayer(serverPlayer, packet);
        }
    }

    public static void refreshArmy(Player player) {
        ShadowArmy army = getArmy(player);

        army.clearAllArmy();

        AABB area = player.getBoundingBox().inflate(100);
        List<ShadowEntity> warriors = player.level().getEntitiesOfClass(ShadowEntity.class, area);

        for (ShadowEntity warrior : warriors) {
            if (warrior.getOwnerUUID() == null) {
                warrior.setOwner(player);
            }

            if (warrior.getOwnerUUID() != null && warrior.getOwnerUUID().equals(player.getUUID())) {
                StatsCalculator.applyStats(warrior);

                if (warrior.getRecordId() != null) {
                    army.addEliteWarrior(warrior);
                } else {
                    army.addTemporaryWarrior(warrior);
                }
            }
        }

        // Взломанные настоящие мобы этого игрока
        for (net.minecraft.world.entity.Mob mob : player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, area,
                m -> !(m instanceof ShadowEntity) && player.getUUID().equals(com.moonDark.army.Warriors.owner(m)))) {
            if (com.moonDark.army.Warriors.recordId(mob) != null) {
                army.addEliteWarrior(mob);
            } else {
                army.addTemporaryWarrior(mob);
            }
        }
    }
}
