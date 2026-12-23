package com.moonDark.structure;

import net.minecraft.core.Vec3i;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.io.BufferedInputStream;
import java.io.InputStream;

/** Размер структуры без загрузки самих блоков: читается только поле {@code size}. */
final class StructureHeader {

    private StructureHeader() {
    }

    static Vec3i size(MinecraftServer server, ResourceLocation id) {
        try (InputStream in = StructureJobs.open(server, id)) {
            if (in == null) return Vec3i.ZERO;
            CollectFields visitor = new CollectFields(new FieldSelector(ListTag.TYPE, "size"));
            net.minecraft.nbt.NbtIo.parseCompressed(new BufferedInputStream(in), (StreamTagVisitor) visitor, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            if (!(visitor.getResult() instanceof net.minecraft.nbt.CompoundTag tag)) return Vec3i.ZERO;
            ListTag size = tag.getList("size", Tag.TAG_INT);
            return size.size() == 3 ? new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2)) : Vec3i.ZERO;
        } catch (Exception e) {
            return Vec3i.ZERO;
        }
    }
}
