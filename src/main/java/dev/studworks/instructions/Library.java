package dev.studworks.instructions;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;

import dev.studworks.Studworks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import dev.studworks.port.SavedDataType;

/**
 * The world's imported sets (DESIGN §6): each kept once, by an id made from its contents, so a book holds only the id
 * and nothing big travels with items.
 */
public final class Library extends SavedData {
    public static final Codec<Library> CODEC = Codec.unboundedMap(Codec.STRING, Instructions.CODEC).xmap(Library::new, l -> l.sets);
    public static final SavedDataType<Library> TYPE = new SavedDataType<>(new ResourceLocation(Studworks.MODID, "instructions"),
            Library::new, CODEC);

    private final Map<String, Instructions> sets;

    public Library() {
        this(Map.of());
    }

    private Library(Map<String, Instructions> sets) {
        this.sets = new HashMap<>(sets);
    }

    public static Library of(MinecraftServer server) {
        return TYPE.get(server.overworld());
    }

    public @Nullable Instructions get(String id) {
        return sets.get(id);
    }

    public void put(String id, Instructions set) {
        if (!set.equals(sets.put(id, set))) {
            setDirty();
        }
    }

    @Override
    public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access();
        return TYPE.save(this, tag_);
    }
}
