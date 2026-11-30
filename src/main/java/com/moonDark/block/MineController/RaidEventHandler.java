package com.moonDark.block.MineController;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class RaidEventHandler {

    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster mob)) return;
        if (mob.level().isClientSide) return;

        CompoundTag data = mob.getPersistentData();
        if (!data.contains("RaidId")) {
            MoonDark.LOGGER.debug("!!! onMobDeath: моб без RaidId !!!");
            return;
        }

        int raidId = data.getInt("RaidId");
        BlockPos raidPos = BlockPos.of(data.getLong("RaidPos"));

        MoonDark.LOGGER.debug("===== MOB DEATH EVENT =====");
        MoonDark.LOGGER.debug("Моб: " + mob.getName().getString());
        MoonDark.LOGGER.debug("RaidId: " + raidId);
        MoonDark.LOGGER.debug("RaidPos: " + raidPos);

        Level level = mob.level();
        BlockEntity be = level.getBlockEntity(raidPos);

        if (be instanceof MineControllerBlockEntity controller) {
            MoonDark.LOGGER.debug("Контроллер найден! controller.getRaidId()=" + controller.getRaidId());
            if (controller.getRaidId() == raidId) {
                MoonDark.LOGGER.debug("RaidId совпадает! Вызываем onMobKilled()");
                controller.onMobKilled(mob);
            } else {
                MoonDark.LOGGER.debug("!!! RaidId НЕ СОВПАДАЕТ: controller=" + controller.getRaidId() + ", mob=" + raidId);
            }
        } else {
            MoonDark.LOGGER.debug("!!! Контроллер НЕ найден на позиции " + raidPos);
        }
        MoonDark.LOGGER.debug("==========================");
    }
}