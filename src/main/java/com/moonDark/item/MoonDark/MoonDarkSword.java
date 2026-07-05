package com.moonDark.item.MoonDark;

import com.moonDark.ability.ShadowAbilitiesSword;
import com.moonDark.client.ClientCastlingHandler;
import com.moonDark.item.ModTiers;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ShadowStats;
import com.moonDark.utils.XPCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;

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
                                18,
                                -2.4F
                        ))
        );
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        return super.damageItem(stack, 0, entity, onBroken);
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
    // ===== АНИМАЦИЯ УДЕРЖАНИЯ (КАК ЛУК) =====
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000; // Бесконечное удержание
    }

    // ===== НАЖАТИЕ ПКМ (НАЧАЛО ПРИЦЕЛИВАНИЯ) =====
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack itemstack = player.getItemInHand(hand);
        player.startUsingItem(hand);

        if (level.isClientSide()) {
            ClientCastlingHandler.isCanceled = false;
            ClientCastlingHandler.clearTarget();
        }

        return InteractionResultHolder.consume(itemstack);
    }

    // ===== ОТПУСКАНИЕ ПКМ =====
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (level.isClientSide() && entity instanceof Player player) {
            ClientCastlingHandler.onRelease(player);
        }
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
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private MoonDarkSwordRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new MoonDarkSwordRenderer();
                }
                return renderer;
            }
        });
    }


}