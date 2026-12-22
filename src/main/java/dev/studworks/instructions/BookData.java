package dev.studworks.instructions;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import dev.studworks.legacy.net.ByteBufCodecs;
import dev.studworks.legacy.net.StreamCodec;

/**
 * What an Instruction Book holds (DESIGN §6): the set (by its id in the world's library, and its name), the step being
 * built (0-based), and where the model stands once its base is placed: the block whose lowest corner is the model's
 * origin, its quarter turns, and its size (studs to a block, DESIGN §3).
 */
public record BookData(String set, String name, int step, Optional<BlockPos> base, int turns, int scale) {
    public static final BookData EMPTY = new BookData("", "", 0, Optional.empty(), 0, dev.studworks.brick.Piece.DEFAULT_SCALE);

    public static final Codec<BookData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("set").forGetter(BookData::set),
            Codec.STRING.fieldOf("name").forGetter(BookData::name),
            Codec.INT.fieldOf("step").forGetter(BookData::step),
            BlockPos.CODEC.optionalFieldOf("base").forGetter(BookData::base),
            Codec.INT.optionalFieldOf("turns", 0).forGetter(BookData::turns),
            Codec.INT.optionalFieldOf("scale", dev.studworks.brick.Piece.DEFAULT_SCALE).forGetter(BookData::scale)).apply(i, BookData::new));

    public static final StreamCodec<ByteBuf, BookData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, BookData::set, ByteBufCodecs.STRING_UTF8, BookData::name, ByteBufCodecs.VAR_INT, BookData::step,
            ByteBufCodecs.optional(dev.studworks.legacy.net.Codecs.BLOCK_POS), BookData::base, ByteBufCodecs.VAR_INT, BookData::turns, ByteBufCodecs.VAR_INT, BookData::scale, BookData::new);

    public boolean hasSet() {
        return !set.isEmpty();
    }

    public BookData withStep(int s) {
        return new BookData(set, name, s, base, turns, scale);
    }

    public BookData withBase(Optional<BlockPos> b, int t, int size) {
        return new BookData(set, name, step, b, t, size);
    }
}
