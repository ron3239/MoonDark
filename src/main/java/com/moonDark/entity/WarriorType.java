package com.moonDark.entity;

import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowTemplateEntity;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public class WarriorType {

    private static final Map<String, WarriorType> REGISTRY = new LinkedHashMap<>();

    private final String name;
    // Supplier: тип сущности берётся из реестра только при обращении, а не при загрузке класса
    private final Supplier<? extends EntityType<? extends ShadowEntity>> entityType;
    private final EliteFactory eliteFactory;
    private final TemporaryFactory temporaryFactory;

    @FunctionalInterface
    public interface EliteFactory {
        ShadowEntity create(ShadowRecord record, Level level, Player owner);
    }

    @FunctionalInterface
    public interface TemporaryFactory {
        ShadowEntity create(LivingEntity original, Player owner);
    }

    public WarriorType(String name, Supplier<? extends EntityType<? extends ShadowEntity>> entityType,
                       EliteFactory eliteFactory, TemporaryFactory temporaryFactory) {
        this.name = name;
        this.entityType = entityType;
        this.eliteFactory = eliteFactory;
        this.temporaryFactory = temporaryFactory;
        REGISTRY.put(name, this);
    }

    public String getName() { return name; }
    public EntityType<? extends ShadowEntity> getEntityType() { return entityType.get(); }

    public ShadowEntity createElite(ShadowRecord record, Level level, Player owner) {
        return eliteFactory.create(record, level, owner);
    }

    public ShadowEntity createTemporary(LivingEntity original, Player owner) {
        return temporaryFactory.create(original, owner);
    }

    public ShadowEntity createPreview(Level level) {
        return entityType.get().create(level);
    }

    public static WarriorType byName(String name) {
        WarriorType type = REGISTRY.get(name);
        return type != null ? type : WARRIOR;
    }

    public static Collection<WarriorType> values() {
        return REGISTRY.values();
    }

    public static final WarriorType WARRIOR = new WarriorType("WARRIOR",
            ModEntities.SHADOW_WARRIOR,
            (record, level, owner) -> ShadowWarriorEntity.createFromRecord(record, level, owner),
            (original, owner) -> ShadowWarriorEntity.createFrom(original, owner)
    );

    public static final WarriorType MAGE = new WarriorType("MAGE",
            ModEntities.SHADOW_MAGE,
            (record, level, owner) -> ShadowMageEntity.createFromRecord(record, level, owner),
            (original, owner) -> ShadowMageEntity.createFromMob(original, owner)
    );

    public static final WarriorType HEALER = new WarriorType("HEALER",
            ModEntities.SHADOW_HEALER,
            (record, level, owner) -> ShadowTemplateEntity.createFromRecord(ShadowTemplateEntity.Kind.HEALER, record, level, owner),
            (original, owner) -> ShadowTemplateEntity.createFromMob(ShadowTemplateEntity.Kind.HEALER, original, owner)
    );

    public static final WarriorType TANK = new WarriorType("TANK",
            ModEntities.SHADOW_TANK,
            (record, level, owner) -> ShadowTemplateEntity.createFromRecord(ShadowTemplateEntity.Kind.TANK, record, level, owner),
            (original, owner) -> ShadowTemplateEntity.createFromMob(ShadowTemplateEntity.Kind.TANK, original, owner)
    );

    public static final WarriorType CRAFTSMAN = new WarriorType("CRAFTSMAN",
            ModEntities.SHADOW_ARTISAN,
            (record, level, owner) -> ShadowTemplateEntity.createFromRecord(ShadowTemplateEntity.Kind.ARTISAN, record, level, owner),
            (original, owner) -> ShadowTemplateEntity.createFromMob(ShadowTemplateEntity.Kind.ARTISAN, original, owner)
    );

    /** Готовое тело класса; у воина без класса — тело мечника. */
    public static WarriorType body(ShadowRole role) {
        return switch (role) {
            case MAGE -> MAGE;
            case HEALER -> HEALER;
            case TANK -> TANK;
            case CRAFTSMAN -> CRAFTSMAN;
            default -> WARRIOR;
        };
    }
}
