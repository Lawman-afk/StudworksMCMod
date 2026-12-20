package dev.studworks.brick;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;

import dev.studworks.Studworks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Builds held by Build Lifters, kept with the world by id (a whole model can be thousands of pieces: the tool holds only
 * the id and the count, so nothing big travels with the item; clients ask for a build when they need its ghost).
 */
public final class LiftedBuilds extends SavedData {
    public static final Codec<LiftedBuilds> CODEC = Codec.unboundedMap(Codec.STRING, Assembly.CODEC).xmap(LiftedBuilds::new, l -> l.builds);
    public static final SavedDataType<LiftedBuilds> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Studworks.MODID, "lifted_builds"),
            LiftedBuilds::new, CODEC);

    private final Map<String, Assembly> builds;

    public LiftedBuilds() {
        this(Map.of());
    }

    private LiftedBuilds(Map<String, Assembly> builds) {
        this.builds = new HashMap<>(builds);
    }

    public static LiftedBuilds of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public @Nullable Assembly get(String id) {
        return builds.get(id);
    }

    /** Keeps a build; returns its new id. */
    public String add(Assembly build) {
        String id = UUID.randomUUID().toString();
        builds.put(id, build);
        setDirty();
        return id;
    }

    public void remove(String id) {
        if (builds.remove(id) != null) {
            setDirty();
        }
    }
}
