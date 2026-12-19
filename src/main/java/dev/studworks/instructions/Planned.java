package dev.studworks.instructions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import dev.studworks.brick.Piece;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One piece of a set's instructions: which mould (or -1 when the mod doesn't have that part yet: {@code part} names
 * it), which colour, and where it goes in the model, in the mod's frame (LDU, y up, the middle of the piece's
 * underside) with its turn.
 */
public record Planned(int mould, String part, int colour, float x, float y, float z, float qx, float qy, float qz, float qw) {
    public static final Codec<Planned> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("mould").forGetter(Planned::mould),
            Codec.STRING.fieldOf("part").forGetter(Planned::part),
            Codec.INT.fieldOf("colour").forGetter(Planned::colour),
            Codec.FLOAT.fieldOf("x").forGetter(Planned::x),
            Codec.FLOAT.fieldOf("y").forGetter(Planned::y),
            Codec.FLOAT.fieldOf("z").forGetter(Planned::z),
            Codec.FLOAT.fieldOf("qx").forGetter(Planned::qx),
            Codec.FLOAT.fieldOf("qy").forGetter(Planned::qy),
            Codec.FLOAT.fieldOf("qz").forGetter(Planned::qz),
            Codec.FLOAT.fieldOf("qw").forGetter(Planned::qw)).apply(i, Planned::new));

    public static final StreamCodec<ByteBuf, Planned> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeShort(p.mould);
        ByteBufCodecs.STRING_UTF8.encode(buf, p.part);
        buf.writeShort(p.colour);
        buf.writeFloat(p.x);
        buf.writeFloat(p.y);
        buf.writeFloat(p.z);
        buf.writeFloat(p.qx);
        buf.writeFloat(p.qy);
        buf.writeFloat(p.qz);
        buf.writeFloat(p.qw);
    }, buf -> new Planned(buf.readShort(), ByteBufCodecs.STRING_UTF8.decode(buf), buf.readShort(), buf.readFloat(), buf.readFloat(),
            buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

    public boolean known() {
        return mould >= 0;
    }

    /** As a piece in the world: measured from a cell whose lowest corner is {@code (ox, oy, oz)} LDU in the model. */
    public Piece piece(float ox, float oy, float oz, int scale) {
        return new Piece(Math.max(mould, 0), colour, x - ox, y - oy, z - oz, qx, qy, qz, qw, scale);
    }
}
