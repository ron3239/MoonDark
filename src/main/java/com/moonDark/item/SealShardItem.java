package com.moonDark.item;

import com.moonDark.rift.RiftTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Осколок Печати (геймкарта, «Повышение»): по одному с босса разлома, лично каждому участнику;
 * у каждой темы свой осколок. Разные осколки складываются в Печать Повышения.
 */
public class SealShardItem extends Item {

    private final RiftTheme theme;

    public SealShardItem(RiftTheme theme) {
        super(new Properties().rarity(Rarity.EPIC).stacksTo(16));
        this.theme = theme;
    }

    public RiftTheme theme() {
        return theme;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.moon_dark.seal_shard.tooltip",
                Component.translatable("rift.moon_dark.theme." + theme.id())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.moon_dark.seal_shard.tooltip2", PromotionSealItem.shardsNeeded())
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
