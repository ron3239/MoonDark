package com.moonDark.item;

import com.moonDark.player.MonarchLeveling;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftTheme;
import com.moonDark.config.MoonDarkConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Печать Повышения (геймкарта): собирается из разных Осколков Печати, привязана к игроку, который
 * её собрал. ПКМ на 49 уровне с полной шкалой — уровень 50, печать расходуется.
 */
public class PromotionSealItem extends Item {

    private static final String OWNER = "SealOwner", OWNER_NAME = "SealOwnerName";

    public PromotionSealItem() {
        super(new Properties().rarity(Rarity.EPIC).stacksTo(1));
    }

    /** Сколько разных осколков нужно: из конфига или min(3, наполненных тем) — В15. */
    public static int shardsNeeded() {
        int configured = MoonDarkConfig.SEAL_SHARDS.get();
        if (configured > 0) return configured;
        int natural = 0;
        for (RiftTheme theme : RiftTheme.values()) if (theme.natural()) natural++;
        return Math.max(1, Math.min(3, natural));
    }

    /** Привязать к игроку (при сборке; ничья печать — при первом ПКМ). */
    public static void bind(ItemStack stack, Player player) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putUUID(OWNER, player.getUUID());
        tag.putString(OWNER_NAME, player.getGameProfile().getName());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Nullable
    public static UUID owner(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID(OWNER) ? tag.getUUID(OWNER) : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.success(stack);
        UUID owner = owner(stack);
        if (owner == null) {
            bind(stack, player);
        } else if (!owner.equals(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.moon_dark.promotion.not_yours"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!PlayerClasses.hasClass(player)) {
            player.displayClientMessage(Component.translatable("message.moon_dark.promotion.no_class"), true);
            return InteractionResultHolder.fail(stack);
        }
        MonarchStats stats = MonarchManager.get(player);
        if (!stats.promotionReady()) {
            player.displayClientMessage(stats.getLevel() > MonarchLeveling.PROMOTION_LEVEL
                    ? Component.translatable("message.moon_dark.promotion.done")
                    : Component.translatable("message.moon_dark.promotion.not_ready", MonarchLeveling.PROMOTION_LEVEL), true);
            return InteractionResultHolder.fail(stack);
        }
        stats.promote();
        MonarchManager.syncToClient(server);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        ServerLevel world = server.serverLevel();
        world.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        world.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.7F);
        world.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 80, 0.6, 1.0, 0.6, 0.15);
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 60, 0.6, 1.0, 0.6, 0.4);
        player.sendSystemMessage(Component.translatable("message.moon_dark.promotion.success", stats.getLevel()));
        if (PlayerClasses.isMonarch(player)) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.promotion.kings_order",
                    Component.keybind("key.moon_dark.kings_order")));
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.moon_dark.promotion_seal.tooltip", MonarchLeveling.PROMOTION_LEVEL)
                .withStyle(ChatFormatting.GRAY));
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.contains(OWNER_NAME)) {
            tooltip.add(Component.translatable("item.moon_dark.promotion_seal.owner", tag.getString(OWNER_NAME))
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
    }
}
