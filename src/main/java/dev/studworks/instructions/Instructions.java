package dev.studworks.instructions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A set's instructions (DESIGN §6): its name and its steps, each the pieces added in it, in the model's frame (LDU, y
 * up). The model sits with its lowest point at y = 0 and its middle near x = z = 0, on the stud grid.
 */
public record Instructions(String name, List<List<Planned>> steps) {
    public static final Codec<Instructions> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Instructions::name),
            Planned.CODEC.listOf().listOf().fieldOf("steps").forGetter(Instructions::steps)).apply(i, Instructions::new));

    public static final StreamCodec<ByteBuf, Instructions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Instructions::name,
            Planned.STREAM_CODEC.apply(ByteBufCodecs.list()).apply(ByteBufCodecs.list()), Instructions::steps,
            Instructions::new);

    public int pieceCount() {
        int n = 0;
        for (List<Planned> s : steps) {
            n += s.size();
        }
        return n;
    }

    /** Parts the file names that the mod doesn't have yet, with how many of each. */
    public Map<String, Integer> missing() {
        Map<String, Integer> out = new TreeMap<>();
        for (List<Planned> s : steps) {
            for (Planned p : s) {
                if (!p.known()) {
                    out.merge(p.part(), 1, Integer::sum);
                }
            }
        }
        return out;
    }

    /** Every piece up to and including step {@code step} (0-based). */
    public List<Planned> through(int step) {
        List<Planned> out = new ArrayList<>();
        for (int i = 0; i <= step && i < steps.size(); i++) {
            out.addAll(steps.get(i));
        }
        return out;
    }
}
