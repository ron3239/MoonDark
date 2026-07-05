package com.moonDark.item.MoonDark;

import com.moonDark.MoonDark;
import com.moonDark.ability.ShadowAbilitiesSword;
import com.moonDark.item.ModTiers;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ShadowStats;
import com.moonDark.utils.XPCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.RenderUtil;

import java.util.List;
import java.util.function.Consumer;

public class MoonDarkSword extends SwordItem implements GeoItem {

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    // Базовый урон меча (без бонусов)
    private static final int BASE_DAMAGE = 3;

    public MoonDarkSword() {
        super(
                ModTiers.MOON_TIER,
                new Item.Properties()
                        .stacksTo(1)
                        .rarity(Rarity.EPIC)
                        .fireResistant()
                        .attributes(SwordItem.createAttributes(
                                ModTiers.MOON_TIER,
                                BASE_DAMAGE,
                                -2.4F
                        ))
        );
    }

    @Override
    public int damageItem(ItemStack stack, int damage, ServerLevel level,
                          @Nullable ServerPlayer player, java.util.function.Consumer<Item> onBroken) {
        return super.damageItem(stack, 0, level, player, onBroken);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean result = super.hurtEnemy(stack, target, attacker);

        if (!attacker.level().isClientSide && attacker instanceof Player player) {
            Level level = attacker.level();

            // Получаем бонус от уровня Монарха
            float monarchBonus = XPCalculator.getBonusSword(player);

            // Увеличиваем урон
            float totalDamage = BASE_DAMAGE + monarchBonus;

            // Наносим дополнительный урон
            target.hurt(target.damageSources().playerAttack(player), totalDamage);

            // Ночной бонус
            if (level.isNight()) {
                target.hurt(target.damageSources().magic(), 15F);
            }

            if (target.getHealth() <= 0) {
                ShadowStats.addShadowKill(player);
                ShadowAbilitiesSword.onKill(player, target);
            }

            ShadowAbilitiesSword.orderShadowsToAttack(player, target);
        }

        return result;
    }

    // ===== ТУЛТИП (ОПИСАНИЕ) =====
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltipComponents,
                                TooltipFlag isAdvanced) {

        Player player = Minecraft.getInstance().player;
        int monarchLevel = 0;
        float monarchBonus = 0;

        if (player != null) {
            MonarchStats stats = MonarchManager.get(player);
            if (stats != null) {
                monarchLevel = stats.getLevel();
                monarchBonus = (float) (monarchLevel * 2.5);
            }
        }

        float baseDamage = 16.0f;
        float totalDamage = baseDamage + monarchBonus;
        // ХАРАКТЕРИСТИКИ
        tooltipComponents.add(Component.literal(" §7При атаке:"));
        tooltipComponents.add(Component.literal("  §c" + String.format("%.1f", totalDamage) + " §7Урона"));

        if (monarchBonus > 0) {
            tooltipComponents.add(Component.literal("   §8(§f" + baseDamage + " §8+ §5" +
                    String.format("%.1f", monarchBonus) + " §5Монарх§8)"));
        }

        tooltipComponents.add(Component.literal("  §f1.6 §7Скорость атаки"));
        tooltipComponents.add(Component.literal(""));

        // ЭФФЕКТЫ
        tooltipComponents.add(Component.literal(" §d§l⚔ ЭФФЕКТЫ"));
        if (monarchLevel > 0) {
            tooltipComponents.add(Component.literal("  §5● §eБонус Монарха §8[§6LVL " + monarchLevel + "§8]"));
        }
        tooltipComponents.add(Component.literal("  §c● §e+30 урона в ночное время"));


    }

    // Вспомогательный метод для прогресс-бара
    private String createProgressBar(float value, float max, char filled, char empty, String filledColor, String emptyColor) {
        int barLength = 20;
        int filledBars = (int) ((value / max) * barLength);

        StringBuilder bar = new StringBuilder(filledColor);
        for (int i = 0; i < barLength; i++) {
            if (i < filledBars) {
                bar.append(filled);
            } else {
                bar.append(emptyColor).append(empty);
            }
        }
        return bar.toString();
    }



    // ===== GECKOLIB =====

    private PlayState predicate(software.bernie.geckolib.animation.AnimationState animationState) {
        return PlayState.STOP;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllerRegistrar) {
        controllerRegistrar.add(
                new AnimationController<>(this, "controller", 0, this::predicate)
        );
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private MoonDarkSwordRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    renderer = new MoonDarkSwordRenderer();
                }
                return this.renderer;
            }
        });
    }
}