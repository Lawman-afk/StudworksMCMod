package dev.studworks.instructions;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What an Instruction Book holds (DESIGN §6): the set (by its id in the world's library, and its name), the step being
 * built (0-based), and where the model stands once its base is placed: the block whose lowest corner is the model's
 * origin, and its quarter turns.
 */
public record BookData(String set, String name, int step, Optional<BlockPos> base, int turns) {
    public static final BookData EMPTY = new BookData("", "", 0, Optional.empty(), 0);

    public static final Codec<BookData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("set").forGetter(BookData::set),
            Codec.STRING.fieldOf("name").forGetter(BookData::name),
            Codec.INT.fieldOf("step").forGetter(BookData::step),
            BlockPos.CODEC.optionalFieldOf("base").forGetter(BookData::base),
            Codec.INT.optionalFieldOf("turns", 0).forGetter(BookData::turns)).apply(i, BookData::new));

    public static final StreamCodec<ByteBuf, BookData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, BookData::set, ByteBufCodecs.STRING_UTF8, BookData::name, ByteBufCodecs.VAR_INT, BookData::step,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), BookData::base, ByteBufCodecs.VAR_INT, BookData::turns, BookData::new);

    public boolean hasSet() {
        return !set.isEmpty();
    }

    public BookData withStep(int s) {
        return new BookData(set, name, s, base, turns);
    }

    public BookData withBase(Optional<BlockPos> b, int t) {
        return new BookData(set, name, step, b, t);
    }
}
