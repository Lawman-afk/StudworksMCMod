package dev.studworks.tool;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What a Build Lifter holds: the id of its build (LiftedBuilds) and how many pieces it has. */
public record LiftRef(String id, int count) {
    public static final Codec<LiftRef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(LiftRef::id),
            Codec.INT.fieldOf("count").forGetter(LiftRef::count)).apply(i, LiftRef::new));
    public static final StreamCodec<ByteBuf, LiftRef> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, LiftRef::id, ByteBufCodecs.VAR_INT, LiftRef::count, LiftRef::new);
}
