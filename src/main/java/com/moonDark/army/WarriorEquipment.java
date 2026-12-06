package com.moonDark.army;

import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Снаряжение воина коллекции: хранится в записи, надевается при каждом призыве,
 * меняется в окне снаряжения. Воин его не роняет; при «Отпустить» оно возвращается игроку.
 */
public final class WarriorEquipment {

    /** Слоты окна снаряжения по порядку. */
    public static final List<EquipmentSlot> SLOTS = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);

    private WarriorEquipment() {
    }

    public static ItemStack get(ShadowRecord record, EquipmentSlot slot, HolderLookup.Provider registries) {
        CompoundTag tag = record.getEquipmentTag(slot.getName());
        return tag.isEmpty() ? ItemStack.EMPTY : ItemStack.parseOptional(registries, tag);
    }

    public static void set(ShadowRecord record, EquipmentSlot slot, ItemStack stack, HolderLookup.Provider registries) {
        Tag saved = stack.isEmpty() ? null : stack.save(registries);
        record.setEquipmentTag(slot.getName(), saved instanceof CompoundTag compound ? compound : null);
    }

    /** Надеть снаряжение записи на воина (при призыве и после правки в окне). */
    public static void applyTo(Mob warrior, ShadowRecord record) {
        HolderLookup.Provider registries = warrior.registryAccess();
        for (EquipmentSlot slot : SLOTS) {
            warrior.setItemSlot(slot, get(record, slot, registries));
            warrior.setDropChance(slot, 0);
        }
    }

    /** Всё снаряжение — игроку (в инвентарь, лишнее падает у ног), запись остаётся пустой. */
    public static void giveBack(ShadowRecord record, Player player) {
        HolderLookup.Provider registries = player.registryAccess();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = get(record, slot, registries);
            if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
            record.setEquipmentTag(slot.getName(), null);
        }
    }

    /**
     * Прибавка снаряжения к атрибуту (сумма модификаторов «+N» предметов в своих слотах):
     * меч добавляет урон, броня — броню. Нужна окну коллекции: призванный воин получает её
     * от надетых вещей сам, а запись хранит только исходные числа моба.
     */
    public static double bonus(ShadowRecord record, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                               HolderLookup.Provider registries) {
        double[] sum = {0};
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = get(record, slot, registries);
            if (stack.isEmpty()) continue;
            stack.forEachModifier(slot, (attr, modifier) -> {
                if (attr.equals(attribute) && modifier.operation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE) {
                    sum[0] += modifier.amount();
                }
            });
        }
        return sum[0];
    }

    /** Воин этой записи на поле, если он сейчас призван. */
    @Nullable
    public static Mob liveWarrior(Player owner, String recordId) {
        for (Mob mob : ArmyManager.getArmy(owner).getAllActiveWarriors()) {
            if (mob.isAlive() && recordId.equals(Warriors.recordId(mob))) return mob;
        }
        return null;
    }

    /** Можно ли положить предмет в слот: броня — только в свой слот, в руки — что угодно. */
    public static boolean fits(EquipmentSlot slot, ItemStack stack, LivingEntity wearer) {
        if (slot.getType() == EquipmentSlot.Type.HAND) return true;
        return wearer.getEquipmentSlotForItem(stack) == slot;
    }
}
