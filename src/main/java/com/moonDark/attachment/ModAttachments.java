package com.moonDark.attachment;

import com.moonDark.MoonDark;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClassData;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MoonDark.MOD_ID);

    public static final Supplier<AttachmentType<MonarchStats>> MONARCH_STATS = ATTACHMENTS.register(
            "monarch_stats", () -> AttachmentType.builder(() -> new MonarchStats())
                    .serialize(new IAttachmentSerializer<CompoundTag, MonarchStats>() {
                        @Override
                        public MonarchStats read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            MonarchStats stats = new MonarchStats();
                            stats.load(tag);
                            return stats;
                        }

                        @Override
                        public CompoundTag write(MonarchStats stats, HolderLookup.Provider provider) {
                            CompoundTag tag = new CompoundTag();
                            stats.save(tag);
                            return tag;
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<ShadowArmy>> SHADOW_ARMY = ATTACHMENTS.register(
            "shadow_army", () -> AttachmentType.builder(() -> new ShadowArmy())
                    .serialize(new IAttachmentSerializer<CompoundTag, ShadowArmy>() {
                        @Override
                        public ShadowArmy read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            ShadowArmy army = new ShadowArmy();
                            army.load(tag);
                            return army;
                        }

                        @Override
                        public CompoundTag write(ShadowArmy army, HolderLookup.Provider provider) {
                            return army.save();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<DreamData>> DREAM_DATA = ATTACHMENTS.register(
            "dream_data", () -> AttachmentType.builder(DreamData::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, DreamData>() {
                        @Override
                        public DreamData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            return DreamData.deserialize(tag);
                        }

                        @Override
                        public CompoundTag write(DreamData data, HolderLookup.Provider provider) {
                            return data.serialize();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    /** Класс игрока (Монарх, Тинкер и т.д.). */
    public static final Supplier<AttachmentType<PlayerClassData>> PLAYER_CLASS = ATTACHMENTS.register(
            "player_class", () -> AttachmentType.builder(PlayerClassData::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, PlayerClassData>() {
                        @Override
                        public PlayerClassData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            return PlayerClassData.deserialize(tag);
                        }

                        @Override
                        public CompoundTag write(PlayerClassData data, HolderLookup.Provider provider) {
                            return data.serialize();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    /** Прохождение данжа 40-го дня: факелы, испытание, вещи игрока на время сна. */
    public static final Supplier<AttachmentType<DungeonSession>> DUNGEON_SESSION = ATTACHMENTS.register(
            "dungeon_session", () -> AttachmentType.builder(DungeonSession::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, DungeonSession>() {
                        @Override
                        public DungeonSession read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            return DungeonSession.deserialize(tag);
                        }

                        @Override
                        public CompoundTag write(DungeonSession session, HolderLookup.Provider provider) {
                            return session.serialize();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    /** Связь взломанного моба с Монархом (см. army.ShadowBond). */
    public static final Supplier<AttachmentType<com.moonDark.army.ShadowBond>> SHADOW_BOND = ATTACHMENTS.register(
            "shadow_bond", () -> AttachmentType.builder(com.moonDark.army.ShadowBond::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, com.moonDark.army.ShadowBond>() {
                        @Override
                        public com.moonDark.army.ShadowBond read(IAttachmentHolder holder, CompoundTag tag,
                                                                  HolderLookup.Provider provider) {
                            return com.moonDark.army.ShadowBond.load(tag);
                        }

                        @Override
                        public CompoundTag write(com.moonDark.army.ShadowBond bond, HolderLookup.Provider provider) {
                            return bond.save();
                        }
                    })
                    .build()
    );

    /** КД ауры и амулета Монарха (см. MonarchDefense). */
    public static final Supplier<AttachmentType<com.moonDark.player.MonarchDefense.State>> MONARCH_DEFENSE = ATTACHMENTS.register(
            "monarch_defense", () -> AttachmentType.builder(com.moonDark.player.MonarchDefense.State::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, com.moonDark.player.MonarchDefense.State>() {
                        @Override
                        public com.moonDark.player.MonarchDefense.State read(IAttachmentHolder holder, CompoundTag tag,
                                                                             HolderLookup.Provider provider) {
                            return com.moonDark.player.MonarchDefense.State.load(tag);
                        }

                        @Override
                        public CompoundTag write(com.moonDark.player.MonarchDefense.State state, HolderLookup.Provider provider) {
                            return state.save();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );

    public static final Supplier<AttachmentType<KillData>> KILL_DATA = ATTACHMENTS.register(
            "kill_data", () -> AttachmentType.builder(KillData::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, KillData>() {
                        @Override
                        public KillData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            return KillData.deserialize(tag);
                        }

                        @Override
                        public CompoundTag write(KillData data, HolderLookup.Provider provider) {
                            return data.serialize();
                        }
                    })
                    .copyOnDeath()
                    .build()
    );
}
