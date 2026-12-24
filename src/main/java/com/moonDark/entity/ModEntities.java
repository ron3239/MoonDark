package com.moonDark.entity;

import com.moonDark.MoonDark;
import com.moonDark.entity.figure.ArenaKnightEntity;
import com.moonDark.entity.figure.ArenaPawnEntity;
import com.moonDark.entity.figure.ArenaQueenEntity;
import com.moonDark.entity.figure.ArenaRookEntity;
import com.moonDark.entity.phantom.TrialPhantomEntity;
import com.moonDark.entity.projectile.EnergySphereProjectile;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import com.moonDark.entity.reaperKnight.ReaperKnightEntity;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MoonDark.MOD_ID);

    public static final Supplier<EntityType<ShadowWarriorEntity>> SHADOW_WARRIOR =
            ENTITIES.register("shadow_warrior",
                    () -> EntityType.Builder.of(ShadowWarriorEntity::new, MobCategory.MONSTER)
                            .sized(0.6f, 1.8f)
                            .build("shadow_warrior"));

    public static final Supplier<EntityType<ShadowMageEntity>> SHADOW_MAGE =
            ENTITIES.register("shadow_mage",
                    () -> EntityType.Builder.of(ShadowMageEntity::new, MobCategory.MONSTER)
                            .sized(0.6f, 1.8f)
                            .build("shadow_mage"));

    public static final Supplier<EntityType<com.moonDark.entity.shadowType.ShadowTemplateEntity>> SHADOW_HEALER =
            ENTITIES.register("shadow_healer",
                    () -> EntityType.Builder.<com.moonDark.entity.shadowType.ShadowTemplateEntity>of((t, l) -> new com.moonDark.entity.shadowType.ShadowTemplateEntity(t, l, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.HEALER), MobCategory.MONSTER)
                            .sized(0.6f, 1.95f)
                            .build("shadow_healer"));

    public static final Supplier<EntityType<com.moonDark.entity.shadowType.ShadowTemplateEntity>> SHADOW_TANK =
            ENTITIES.register("shadow_tank",
                    () -> EntityType.Builder.<com.moonDark.entity.shadowType.ShadowTemplateEntity>of((t, l) -> new com.moonDark.entity.shadowType.ShadowTemplateEntity(t, l, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.TANK), MobCategory.MONSTER)
                            .sized(1.0f, 2.2f)
                            .build("shadow_tank"));

    public static final Supplier<EntityType<com.moonDark.entity.shadowType.ShadowTemplateEntity>> SHADOW_ARTISAN =
            ENTITIES.register("shadow_artisan",
                    () -> EntityType.Builder.<com.moonDark.entity.shadowType.ShadowTemplateEntity>of((t, l) -> new com.moonDark.entity.shadowType.ShadowTemplateEntity(t, l, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.ARTISAN), MobCategory.MONSTER)
                            .sized(0.6f, 1.95f)
                            .build("shadow_artisan"));

    public static final Supplier<EntityType<ReaperKnightEntity>> REAPER_KNIGHT =
            ENTITIES.register("reaper_knight",
                    () -> EntityType.Builder.of(ReaperKnightEntity::new, MobCategory.MONSTER)
                            .sized(1.2f, 4.2f)
                            .build("reaper_knight"));

    /** Разлом — трещина в реальности (этап 4). */
    public static final Supplier<EntityType<com.moonDark.rift.RiftEntity>> RIFT =
            ENTITIES.register("rift",
                    () -> EntityType.Builder.<com.moonDark.rift.RiftEntity>of(com.moonDark.rift.RiftEntity::new, MobCategory.MISC)
                            .sized(1.2f, 3.0f)
                            .clientTrackingRange(16)
                            .updateInterval(20)
                            .fireImmune()
                            .build("rift"));

    /** Разрез пространства («Разрезы»): стоит на месте, путь считается от возраста. */
    public static final Supplier<EntityType<com.moonDark.ability.slash.SlashEntity>> SLASH =
            ENTITIES.register("slash",
                    () -> EntityType.Builder.<com.moonDark.ability.slash.SlashEntity>of(com.moonDark.ability.slash.SlashEntity::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(4)
                            .updateInterval(20)
                            .fireImmune()
                            .noSave()
                            .noSummon()
                            .build("slash"));

    public static final Supplier<EntityType<EnergySphereProjectile>> ENERGY_SPHERE =
            ENTITIES.register("energy_sphere",
                    () -> EntityType.Builder.<EnergySphereProjectile>of(
                                    EnergySphereProjectile::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .build("energy_sphere")
            );

    //Снаряды
    public static final Supplier<EntityType<ShadowSkullProjectile>> SHADOW_SKULL =
            ENTITIES.register("shadow_skull",
                    () -> EntityType.Builder.<ShadowSkullProjectile>of(
                                    ShadowSkullProjectile::new,
                                    MobCategory.MISC
                            )
                            .sized(0.5f, 0.5f)
                            .build("shadow_skull")
            );
    // Фигуры
    public static final Supplier<EntityType<ArenaPawnEntity>> ARENA_PAWN =
            ENTITIES.register("arena_pawn",
                    () -> EntityType.Builder.<ArenaPawnEntity>of(
                                    ArenaPawnEntity::new,
                                    MobCategory.MISC
                            )
                            .sized(5.0f, 7.0f) // Базовый размер, хитбокс масштабируется в коде
                            .updateInterval(1) // позиция каждый тик: плавное движение фигур
                            .build("arena_pawn")
            );
    public static final Supplier<EntityType<ArenaKnightEntity>> ARENA_KNIGHT =
            ENTITIES.register("arena_knight",
                    () -> EntityType.Builder.<ArenaKnightEntity>of(
                                    ArenaKnightEntity::new,
                                    MobCategory.MISC
                            )
                            .sized(5.0f, 7.0f)
                            .updateInterval(1) // позиция каждый тик: плавное движение фигур
                            .build("arena_knight")
            );

    public static final Supplier<EntityType<ArenaQueenEntity>> ARENA_QUEEN =
            ENTITIES.register("arena_queen",
                    () -> EntityType.Builder.<ArenaQueenEntity>of(
                                    ArenaQueenEntity::new,
                                    MobCategory.MISC
                            )
                            .sized(5.0f, 7.0f)
                            .updateInterval(1) // позиция каждый тик: плавное движение фигур
                            .build("arena_queen")
            );

    public static final Supplier<EntityType<ArenaRookEntity>> ARENA_ROOK =
            ENTITIES.register("arena_rook",
                    () -> EntityType.Builder.<ArenaRookEntity>of(
                                    ArenaRookEntity::new,
                                    MobCategory.MISC
                            )
                            .sized(5.0f, 7.0f)
                            .updateInterval(1) // позиция каждый тик: плавное движение фигур
                            .build("arena_rook")
            );

    // Фантомы испытаний Чистилища
    public static final Supplier<EntityType<TrialPhantomEntity>> TRIAL_SHADOW =
            ENTITIES.register("trial_shadow",
                    () -> EntityType.Builder.<TrialPhantomEntity>of(TrialPhantomEntity::new, MobCategory.MISC)
                            .sized(0.6f, 1.8f)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .noSummon()
                            .build("trial_shadow"));

    public static final Supplier<EntityType<TrialPhantomEntity>> TRIAL_ECHO =
            ENTITIES.register("trial_echo",
                    () -> EntityType.Builder.<TrialPhantomEntity>of(TrialPhantomEntity::new, MobCategory.MISC)
                            .sized(0.6f, 1.8f)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .noSummon()
                            .build("trial_echo"));

    // Конструкты Цитадели — мобы разлома Кастелана (этап 4.3)
    public static final Supplier<EntityType<com.moonDark.rift.castellan.Klinkovik>> KLINKOVIK =
            ENTITIES.register("klinkovik",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.Klinkovik>of(com.moonDark.rift.castellan.Klinkovik::new, MobCategory.MONSTER)
                            // По модели: шлем на 37 px (2,3 блока), корпус без наплечников ~13 px
                            .sized(0.8f, 2.35f)
                            .clientTrackingRange(10)
                            .build("klinkovik"));

    public static final Supplier<EntityType<com.moonDark.rift.castellan.Topornik>> TOPORNIK =
            ENTITIES.register("topornik",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.Topornik>of(com.moonDark.rift.castellan.Topornik::new, MobCategory.MONSTER)
                            .sized(0.9f, 2.2f)
                            .clientTrackingRange(10)
                            .build("topornik"));

    public static final Supplier<EntityType<com.moonDark.rift.castellan.Snayper>> SNAYPER =
            ENTITIES.register("snayper",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.Snayper>of(com.moonDark.rift.castellan.Snayper::new, MobCategory.MONSTER)
                            .sized(0.6f, 2.25f)
                            .clientTrackingRange(10)
                            .build("snayper"));

    public static final Supplier<EntityType<com.moonDark.rift.castellan.RemontnyAvtomat>> REMONTNY_AVTOMAT =
            ENTITIES.register("remontny_avtomat",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.RemontnyAvtomat>of(com.moonDark.rift.castellan.RemontnyAvtomat::new, MobCategory.MONSTER)
                            .sized(1.4f, 1.85f)
                            .clientTrackingRange(10)
                            .build("remontny_avtomat"));

    public static final Supplier<EntityType<com.moonDark.rift.castellan.PorshnevoyTaran>> PORSHNEVOY_TARAN =
            ENTITIES.register("porshnevoy_taran",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.PorshnevoyTaran>of(com.moonDark.rift.castellan.PorshnevoyTaran::new, MobCategory.MONSTER)
                            .sized(1.5f, 1.45f)
                            .clientTrackingRange(10)
                            .build("porshnevoy_taran"));

    // ===== Боссы разлома Кастелана (этап 4.4) =====

    public static final Supplier<EntityType<com.moonDark.rift.castellan.KomandorAvtomat>> KOMANDOR_AVTOMAT =
            ENTITIES.register("komandor_avtomat",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.KomandorAvtomat>of(com.moonDark.rift.castellan.KomandorAvtomat::new, MobCategory.MONSTER)
                            .sized(1.4f, 3.0f)
                            .clientTrackingRange(12)
                            .fireImmune()
                            .build("komandor_avtomat"));

    public static final Supplier<EntityType<com.moonDark.rift.castellan.StrazhCitadeli>> STRAZH_CITADELI =
            ENTITIES.register("strazh_citadeli",
                    () -> EntityType.Builder.<com.moonDark.rift.castellan.StrazhCitadeli>of(com.moonDark.rift.castellan.StrazhCitadeli::new, MobCategory.MONSTER)
                            .sized(2.2f, 4.0f)
                            .clientTrackingRange(12)
                            .fireImmune()
                            .build("strazh_citadeli"));

    // ===== Мобы Аскадара и фигуры Малхора =====

    public static final Supplier<EntityType<com.moonDark.rift.askadar.DrakeOhotnik>> DRAKE_OHOTNIK =
            ENTITIES.register("drake_ohotnik",
                    () -> EntityType.Builder.<com.moonDark.rift.askadar.DrakeOhotnik>of(com.moonDark.rift.askadar.DrakeOhotnik::new, MobCategory.MONSTER)
                            .sized(0.9f, 1.75f)
                            .clientTrackingRange(10)
                            .build("drake_ohotnik"));

    public static final Supplier<EntityType<com.moonDark.rift.askadar.DrakonStrazh>> DRAKON_STRAZH =
            ENTITIES.register("drakon_strazh",
                    () -> EntityType.Builder.<com.moonDark.rift.askadar.DrakonStrazh>of(com.moonDark.rift.askadar.DrakonStrazh::new, MobCategory.MONSTER)
                            .sized(1.9f, 2.3f)
                            .clientTrackingRange(10)
                            .fireImmune()
                            .build("drakon_strazh"));

    public static final Supplier<EntityType<com.moonDark.rift.askadar.ZvezdnyZmey>> ZVEZDNY_ZMEY =
            ENTITIES.register("zvezdny_zmey",
                    () -> EntityType.Builder.<com.moonDark.rift.askadar.ZvezdnyZmey>of(com.moonDark.rift.askadar.ZvezdnyZmey::new, MobCategory.MONSTER)
                            .sized(1.2f, 1.3f)
                            .clientTrackingRange(12)
                            .build("zvezdny_zmey"));

    public static final Supplier<EntityType<com.moonDark.rift.askadar.ZvezdnyStarejshina>> ZVEZDNY_STAREJSHINA =
            ENTITIES.register("zvezdny_starejshina",
                    () -> EntityType.Builder.<com.moonDark.rift.askadar.ZvezdnyStarejshina>of(com.moonDark.rift.askadar.ZvezdnyStarejshina::new, MobCategory.MONSTER)
                            .sized(3.0f, 6.6f)
                            .clientTrackingRange(14)
                            .fireImmune()
                            .build("zvezdny_starejshina"));

    public static final Supplier<EntityType<com.moonDark.rift.askadar.ZatmennyKristall>> ZATMENNY_KRISTALL =
            ENTITIES.register("zatmenny_kristall",
                    () -> EntityType.Builder.<com.moonDark.rift.askadar.ZatmennyKristall>of(com.moonDark.rift.askadar.ZatmennyKristall::new, MobCategory.MONSTER)
                            .sized(1.0f, 2.0f)
                            .clientTrackingRange(12)
                            .fireImmune()
                            .build("zatmenny_kristall"));

    public static final Supplier<EntityType<com.moonDark.rift.malkhor.Figura>> OSKOLOK_PESHKA =
            ENTITIES.register("oskolok_peshka",
                    () -> EntityType.Builder.<com.moonDark.rift.malkhor.Figura>of((t, l) -> new com.moonDark.rift.malkhor.Figura(t, l, com.moonDark.rift.malkhor.Figura.Kind.PAWN), MobCategory.MONSTER)
                            .sized(0.7f, 1.3f)
                            .clientTrackingRange(10)
                            .build("oskolok_peshka"));

    public static final Supplier<EntityType<com.moonDark.rift.malkhor.Figura>> SLEPOY_SLON =
            ENTITIES.register("slepoy_slon",
                    () -> EntityType.Builder.<com.moonDark.rift.malkhor.Figura>of((t, l) -> new com.moonDark.rift.malkhor.Figura(t, l, com.moonDark.rift.malkhor.Figura.Kind.BISHOP), MobCategory.MONSTER)
                            .sized(0.8f, 2.5f)
                            .clientTrackingRange(10)
                            .build("slepoy_slon"));

    public static final Supplier<EntityType<com.moonDark.rift.malkhor.Figura>> PUSTAYA_LADYA =
            ENTITIES.register("pustaya_ladya",
                    () -> EntityType.Builder.<com.moonDark.rift.malkhor.Figura>of((t, l) -> new com.moonDark.rift.malkhor.Figura(t, l, com.moonDark.rift.malkhor.Figura.Kind.ROOK), MobCategory.MONSTER)
                            .sized(1.6f, 2.4f)
                            .clientTrackingRange(10)
                            .fireImmune()
                            .build("pustaya_ladya"));

    public static final Supplier<EntityType<com.moonDark.rift.malkhor.BezymyannyFerz>> BEZYMYANNY_FERZ =
            ENTITIES.register("bezymyanny_ferz",
                    () -> EntityType.Builder.<com.moonDark.rift.malkhor.BezymyannyFerz>of(com.moonDark.rift.malkhor.BezymyannyFerz::new, MobCategory.MONSTER)
                            .sized(1.6f, 4.4f)
                            .clientTrackingRange(12)
                            .fireImmune()
                            .build("bezymyanny_ferz"));


}
