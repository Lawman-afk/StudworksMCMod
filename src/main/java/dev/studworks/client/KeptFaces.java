package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;

import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.BrickWorld;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.Util;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.client.model.data.ModelData;

/**
 * The finished faces of the brick cells around the player. Breaking or placing any block draws its 16x16x16 section
 * again, and with the Fancy preset within that very frame: with the faces of every brick in it worked out anew each
 * time, a grass block broken by a miniature of 3,072 bricks held the game up 37 ms (the user, 2026-12-22). So the cells
 * of the sections a player can change from where they stand keep their faces, made off the frame as the player comes
 * near and dropped as they leave; elsewhere faces are made for the chunk's mesh and forgotten (they are large).
 */
final class KeptFaces {
    /** How far from the player's eyes a change can redraw a section: the reach, and the block beside. */
    private static final int REACH = 9;

    /** A cell's faces, and the model (its textures) they were made by. */
    record Faces(BrickCellModel.Baked by, BrickCellModel.Part part) {}

    /** The kept faces, each in the very {@link BrickCellBlockEntity#DRAWN} of its cell's model data, and where that cell is. */
    private static final Map<AtomicReference<Object>, BlockPos> KEPT = new ConcurrentHashMap<>();
    /** The sections kept, lowest and highest corner; none before the first tick in a world. */
    private static volatile int @Nullable [] range;
    private static int changes = -1;

    private KeptFaces() {}

    /** A cell's faces: the kept ones if there are any, else made now, and kept if the player is near. */
    static BrickCellModel.Part of(BrickCellModel.Baked model, @Nullable BlockPos pos, ModelData data) {
        AtomicReference<Object> kept = data.get(BrickCellBlockEntity.DRAWN);
        if (kept != null && ((Object) kept.get()) instanceof Faces f && f.by == model) {
            return f.part;
        }
        BrickCellModel.Part part = model.make(data);
        if (kept != null && pos != null && near(pos)) {
            kept.set(new Faces(model, part));
            KEPT.put(kept, pos.immutable());
        }
        return part;
    }

    private static boolean near(BlockPos pos) {
        int[] r = range;
        int x = SectionPos.blockToSectionCoord(pos.getX()), y = SectionPos.blockToSectionCoord(pos.getY()), z = SectionPos.blockToSectionCoord(pos.getZ());
        return r != null && x >= r[0] && x <= r[3] && y >= r[1] && y <= r[4] && z >= r[2] && z <= r[5];
    }

    /** Each tick: when the player comes to other sections, or bricks changed, makes what is missing and drops the rest. */
    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            clear();
            return;
        }
        BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
        int[] now = new int[6];
        for (int i = 0; i < 2; i++) {
            int d = i == 0 ? -REACH : REACH;
            now[3 * i] = SectionPos.blockToSectionCoord(eye.getX() + d);
            now[3 * i + 1] = SectionPos.blockToSectionCoord(eye.getY() + d);
            now[3 * i + 2] = SectionPos.blockToSectionCoord(eye.getZ() + d);
        }
        if (java.util.Arrays.equals(now, range) && changes == BrickWorld.changes()) {
            return;
        }
        range = now;
        changes = BrickWorld.changes();
        // Out of reach now, or their cell drawn anew or gone.
        KEPT.entrySet().removeIf(e -> {
            boolean stays = near(e.getValue()) && ((Object) mc.level.getBlockEntity(e.getValue())) instanceof BrickCellBlockEntity cell
                    && cell.getModelData().get(BrickCellBlockEntity.DRAWN) == e.getKey();
            if (!stays) {
                e.getKey().set(null);
            }
            return !stays;
        });
        record Todo(BlockPos pos, ModelData data) {}
        List<Todo> todo = new ArrayList<>();
        for (int x = now[0]; x <= now[3]; x++) {
            for (int z = now[2]; z <= now[5]; z++) {
                var chunk = mc.level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (((Object) be) instanceof BrickCellBlockEntity cell && near(cell.getBlockPos())) {
                        ModelData data = cell.getModelData();
                        AtomicReference<Object> kept = data.get(BrickCellBlockEntity.DRAWN);
                        if (kept != null && kept.get() == null) {
                            todo.add(new Todo(cell.getBlockPos(), data));
                        }
                    }
                }
            }
        }
        if (!todo.isEmpty() && ((Object) mc.getBlockRenderer().getBlockModel(SWRegistry.CELL.get().defaultBlockState())) instanceof BrickCellModel.Baked model) {
            Util.backgroundExecutor().execute(() -> todo.forEach(t -> {
                if (near(t.pos)) {
                    of(model, t.pos, t.data);
                }
            }));
        }
    }

    static void clear() {
        range = null;
        changes = -1;
        KEPT.keySet().forEach(k -> k.set(null));
        KEPT.clear();
    }

    /** Dev check (devworld.BreakLag): how many cells and faces are kept. */
    static String state() {
        return KEPT.size() + " cells, " + KEPT.keySet().stream().mapToLong(k -> ((Object) k.get()) instanceof Faces f ? f.part.quads().size() : 0).sum() + " faces kept";
    }
}
