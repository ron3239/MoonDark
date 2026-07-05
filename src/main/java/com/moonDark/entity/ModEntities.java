package com.moonDark.entity;

import com.moonDark.MoonDark;
import com.moonDark.entity.projectile.EnergySphereProjectile;
import com.moonDark.entity.shadowRift.ShadowRiftEntity;
//import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MoonDark.MOD_ID);

    public static final RegistryObject<EntityType<ShadowWarriorEntity>> SHADOW_WARRIOR =
            ENTITIES.register("shadow_warrior",
                    () -> EntityType.Builder.of(ShadowWarriorEntity::new, MobCategory.MONSTER)
                            .sized(0.6f, 1.8f)
                            .build("shadow_warrior"));

    public static final RegistryObject<EntityType<ShadowMageEntity>> SHADOW_MAGE =
            ENTITIES.register("shadow_mage",
                    () -> EntityType.Builder.of(ShadowMageEntity::new, MobCategory.MONSTER)
                            .sized(0.6f, 1.8f)
                            .build("shadow_mage"));
    // Регистрация сущности разлома
    public static final Supplier<EntityType<ShadowRiftEntity>> SHADOW_RIFT =
            ENTITIES.register("shadow_rift",
                    () -> EntityType.Builder.<ShadowRiftEntity>of(ShadowRiftEntity::new, MobCategory.MISC)
                            .sized(1.5f, 2.0f)           // размер: ширина 1.5, высота 2.0 блока
                            .setTrackingRange(64)         // дальность видимости
                            .setUpdateInterval(20)        // как часто обновляется (тики)
                            .setShouldReceiveVelocityUpdates(false)
                            .fireImmune()                 // не горит в лаве
                            .build("shadow_rift")
            );
    public static final RegistryObject<EntityType<EnergySphereProjectile>> ENERGY_SPHERE =
            ENTITIES.register("energy_sphere",
                    () -> EntityType.Builder.<EnergySphereProjectile>of(
                                    EnergySphereProjectile::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .build("energy_sphere")
            );
}