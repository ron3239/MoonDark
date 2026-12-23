package com.moonDark.structure;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.moonDark.block.ModBlockEntities;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Настройки точки моба: кто появится, сколько и какой блок останется на месте точки. */
public class SpawnPointBlockEntity extends ToolBlockEntity implements StructureMarker {

    public static final int MAX_COUNT = 8;

    public String mob = "minecraft:zombie";
    public int count = 1;
    /** Блок-замена в записи команд: {@code minecraft:oak_stairs[facing=east]}. */
    public String replacement = "minecraft:air";
    /** Клиент: модель моба внутри блока. */
    @Nullable
    public Entity display;
    public String displayFor = "";

    public SpawnPointBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPAWN_POINT.get(), pos, state);
    }

    public void setMob(EntityType<?> type) {
        mob = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        sync();
    }

    public void setReplacement(BlockState state) {
        replacement = BlockStateParser.serialize(state);
        sync();
    }

    @Nullable
    public static EntityType<?> type(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.trim());
        return rl == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
    }

    @Nullable
    public static BlockState parse(String text) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text.trim(), false).blockState();
        } catch (CommandSyntaxException e) {
            return null;
        }
    }

    @Override
    public BlockState result(ServerLevel level) {
        BlockState state = parse(replacement);
        return state == null || state.getBlock() instanceof ToolBlock ? Blocks.AIR.defaultBlockState() : state;
    }

    @Nullable
    @Override
    public CompoundTag resultNbt(ServerLevel level) {
        return null;
    }

    @Override
    public List<CompoundTag> resultEntities(ServerLevel level) {
        List<CompoundTag> out = new ArrayList<>();
        for (Entity e : create(level)) {
            CompoundTag tag = new CompoundTag();
            if (e.save(tag)) {
                tag.remove("UUID");
                out.add(tag);
            }
        }
        return out;
    }

    /** Готовые мобы (со снаряжением по правилам игры), в мир ещё не добавлены. */
    private List<Entity> create(ServerLevel level) {
        List<Entity> out = new ArrayList<>();
        EntityType<?> type = type(mob);
        if (type == null) return out;
        for (int i = 0; i < count; i++) {
            Entity e = type.create(level);
            if (e == null) return out;
            // Полный блок-замена — моб встаёт сверху, а не внутри него
            boolean solid = result(level).isCollisionShapeFullBlock(level, worldPosition);
            e.moveTo(worldPosition.getX() + 0.5, worldPosition.getY() + (solid ? 1 : 0), worldPosition.getZ() + 0.5,
                    getBlockState().getValue(ToolBlock.FACING).toYRot(), 0);
            if (e instanceof Mob m) {
                // Всадник на курице добавил бы курицу прямо в мир — для зомби его отключаем
                SpawnGroupData group = m instanceof Zombie ? new Zombie.ZombieGroupData(false, false) : null;
                m.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPosition), MobSpawnType.STRUCTURE, group);
                m.setPersistenceRequired();
                m.setYHeadRot(m.getYRot());
                m.setYBodyRot(m.getYRot());
            }
            out.add(e);
        }
        return out;
    }

    @Override
    public double mobHeight(ServerLevel level) {
        return result(level).isCollisionShapeFullBlock(level, worldPosition) ? 1 : 0;
    }

    @Override
    public void edit(ServerPlayer player, CompoundTag tag) {
        if (type(tag.getString("Mob")) != null) mob = tag.getString("Mob").trim();
        count = Mth.clamp(tag.getInt("Count"), 1, MAX_COUNT);
        BlockState state = parse(tag.getString("Replacement"));
        if (state != null) replacement = BlockStateParser.serialize(state);
        sync();
        if (tag.getString("Action").equals("convert")) {
            ServerLevel server = (ServerLevel) level;
            List<Entity> mobs = create(server);
            server.setBlock(worldPosition, result(server), Block.UPDATE_ALL);
            mobs.forEach(server::addFreshEntityWithPassengers);
            player.displayClientMessage(Component.translatable("gui.moon_dark.spawn_point.converted", mobs.size()), true);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Mob", mob);
        tag.putInt("Count", count);
        tag.putString("Replacement", replacement);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Mob")) mob = tag.getString("Mob");
        count = Mth.clamp(tag.getInt("Count"), 1, MAX_COUNT);
        if (tag.contains("Replacement")) replacement = tag.getString("Replacement");
    }
}
