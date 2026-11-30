package com.moonDark.entity;

import com.moonDark.entity.shadowType.ShadowMageEntity;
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
}
