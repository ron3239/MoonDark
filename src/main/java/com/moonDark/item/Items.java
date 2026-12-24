package com.moonDark.item;

import com.moonDark.MoonDark;
import com.moonDark.entity.ModEntities;
import com.moonDark.item.MoonDark.MoonDarkSword;
import com.moonDark.item.ShacklesOfHumilityItem.ShacklesOfHumilityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class Items {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MoonDark.MOD_ID);

    public static final DeferredItem<MoonDarkSword> MOONDARK_SWORD = ITEMS.register("moondark_sword",
            MoonDarkSword::new);

    public static final DeferredItem<ShacklesOfHumilityItem> SHACKLES_OF_HUMILITY = ITEMS.register("shackles_of_humility",
            ShacklesOfHumilityItem::new);

    public static final DeferredItem<SpawnEggItem> REAPER_KNIGHT_SPAWN_EGG = ITEMS.register("reaper_knight_spawn_egg",
            () -> new SpawnEggItem(ModEntities.REAPER_KNIGHT.get(), 0x232833, 0x391019, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> KLINKOVIK_SPAWN_EGG = ITEMS.register("klinkovik_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.KLINKOVIK, 0xE8E6E0, 0x5AD8F0, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> TOPORNIK_SPAWN_EGG = ITEMS.register("topornik_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.TOPORNIK, 0xE8E6E0, 0xD4A840, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SNAYPER_SPAWN_EGG = ITEMS.register("snayper_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.SNAYPER, 0xF0EEE8, 0x3A8FE0, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> REMONTNY_AVTOMAT_SPAWN_EGG = ITEMS.register("remontny_avtomat_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.REMONTNY_AVTOMAT, 0xD4A840, 0x5AD8F0, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> PORSHNEVOY_TARAN_SPAWN_EGG = ITEMS.register("porshnevoy_taran_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.PORSHNEVOY_TARAN, 0xC8C4BC, 0xD4A840, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> KOMANDOR_AVTOMAT_SPAWN_EGG = ITEMS.register("komandor_avtomat_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.KOMANDOR_AVTOMAT, 0xF2F0EA, 0xB83A2E, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> STRAZH_CITADELI_SPAWN_EGG = ITEMS.register("strazh_citadeli_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.STRAZH_CITADELI, 0xF2F0EA, 0x4FD8FF, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> DRAKE_OHOTNIK_SPAWN_EGG = ITEMS.register("drake_ohotnik_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.DRAKE_OHOTNIK, 0x262C52, 0xD6A03E, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> DRAKON_STRAZH_SPAWN_EGG = ITEMS.register("drakon_strazh_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.DRAKON_STRAZH, 0x262C52, 0xFF7A18, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> ZVEZDNY_ZMEY_SPAWN_EGG = ITEMS.register("zvezdny_zmey_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.ZVEZDNY_ZMEY, 0x262C52, 0xA0CCF4, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> ZVEZDNY_STAREJSHINA_SPAWN_EGG = ITEMS.register("zvezdny_starejshina_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.ZVEZDNY_STAREJSHINA, 0x16203F, 0xFFE692, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OSKOLOK_PESHKA_SPAWN_EGG = ITEMS.register("oskolok_peshka_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.OSKOLOK_PESHKA, 0x2C2638, 0x8C3EF0, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SLEPOY_SLON_SPAWN_EGG = ITEMS.register("slepoy_slon_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.SLEPOY_SLON, 0x2C2638, 0xCEC8D6, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> PUSTAYA_LADYA_SPAWN_EGG = ITEMS.register("pustaya_ladya_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.PUSTAYA_LADYA, 0x2C2638, 0x5A1E9E, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> BEZYMYANNY_FERZ_SPAWN_EGG = ITEMS.register("bezymyanny_ferz_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.BEZYMYANNY_FERZ, 0x1A1424, 0xE8C8FF, new Item.Properties()));

    /** Пыль Малхора: вход в данж 20-го дня через сон. */
    public static final DeferredItem<MalhorDustItem> MALHOR_DUST = ITEMS.register("malhor_dust",
            MalhorDustItem::new);

    /** Ядро ауры: пробуждает «Ауру» — центр дерева развития. */
    public static final DeferredItem<AuraCoreItem> AURA_CORE = ITEMS.register("aura_core", AuraCoreItem::new);

    /** Тёмная материя: ресурс владений, добывает Шахта (в мире — только иконка склада). */
    public static final DeferredItem<Item> DARK_MATTER = ITEMS.register("dark_matter",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    /** Жемчужина Пустоты: награда разлома только Монарху; тратится в Скриптории на навыки (этап 5а). */
    // ===== Повышение (этап 4.4) =====

    public static final DeferredItem<SealShardItem> SEAL_SHARD_CASTELLAN = ITEMS.register("seal_shard_castellan",
            () -> new SealShardItem(com.moonDark.rift.RiftTheme.CASTELLAN));
    public static final DeferredItem<SealShardItem> SEAL_SHARD_ASKADAR = ITEMS.register("seal_shard_askadar",
            () -> new SealShardItem(com.moonDark.rift.RiftTheme.ASKADAR));
    public static final DeferredItem<SealShardItem> SEAL_SHARD_MALKHOR = ITEMS.register("seal_shard_malkhor",
            () -> new SealShardItem(com.moonDark.rift.RiftTheme.MALKHOR));
    public static final DeferredItem<PromotionSealItem> PROMOTION_SEAL = ITEMS.register("promotion_seal",
            PromotionSealItem::new);

    /** Осколок Печати темы. */
    public static SealShardItem sealShard(com.moonDark.rift.RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> SEAL_SHARD_CASTELLAN.get();
            case ASKADAR -> SEAL_SHARD_ASKADAR.get();
            case MALKHOR -> SEAL_SHARD_MALKHOR.get();
        };
    }

    public static final DeferredItem<Item> VOID_PEARL = ITEMS.register("void_pearl",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)) {
                @Override
                public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
                                            java.util.List<net.minecraft.network.chat.Component> tooltip,
                                            net.minecraft.world.item.TooltipFlag flag) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("item.moon_dark.void_pearl.desc")
                            .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
                }
            });

    // ===== НОВЫЕ МАТЕРИАЛЫ =====
    public static final DeferredItem<VoidShardBlackItem> BLACK_SHARD = ITEMS.register("void_shard_black",
            VoidShardBlackItem::new);


    public static final DeferredItem<VoidBlockBlackItem> BLACK_PLANKS = ITEMS.register("void_block_black",
            VoidBlockBlackItem::new);

    public static final DeferredItem<VoidShardWhiteItem> WHITE_SHARD = ITEMS.register("void_shard_white",
            VoidShardWhiteItem::new);


    public static final DeferredItem<VoidBlockWhiteItem> WHITE_PLANKS = ITEMS.register("void_block_white",
            VoidBlockWhiteItem::new);


}