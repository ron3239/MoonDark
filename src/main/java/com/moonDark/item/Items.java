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

    /** Пыль Малхора: вход в данж 40-го дня через сон. */
    public static final DeferredItem<MalhorDustItem> MALHOR_DUST = ITEMS.register("malhor_dust",
            MalhorDustItem::new);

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