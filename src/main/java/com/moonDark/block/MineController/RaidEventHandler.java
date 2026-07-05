package com.moonDark.block.MineController;

import com.moonDark.MoonDark;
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
        if (!data.contains("RaidId")) return;

        int raidId = data.getInt("RaidId");
        BlockPos raidPos = BlockPos.of(data.getLong("RaidPos"));

        Level level = mob.level();
        BlockEntity be = level.getBlockEntity(raidPos);

        if (be instanceof MineControllerBlockEntity controller) {
            if (controller.getRaidId() == raidId) {
                controller.onMobKilled(mob);
            }
        }
    }
}