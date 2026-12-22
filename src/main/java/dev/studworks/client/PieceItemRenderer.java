package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceItem;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * A piece's item (in the inventory, in the hand, dropped): drawn from the same mesh as the piece placed in the world
 * (PieceMesher), so the two never differ (after the user's look: hand-built icons kept drifting from the real shape).
 * Fitted into the item's block, turned so its front faces the viewer; its colour from the stack.
 */
public final class PieceItemRenderer implements SpecialModelRenderer<Integer> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Studworks.MODID, "textures/block/plastic.png");
    /** Each mould's quads, fitted into the unit block: 4 corners (x, y, z) then the normal, per quad. */
    private static final Map<Integer, float[]> MESHES = new ConcurrentHashMap<>();

    private final int mould;

    public PieceItemRenderer(int mould) {
        this.mould = mould;
    }

    @Override
    public @Nullable Integer extractArgument(ItemStack stack) {
        return PieceItem.colour(stack);
    }

    @Override
    public void submit(@Nullable Integer colour, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
        if (!Moulds.valid(mould)) {
            return;
        }
        Palette.Colour c = Palette.get(colour == null ? 0 : colour);
        int argb = 0xFF000000 | c.rgb();
        RenderType type = c.transparent() ? RenderTypes.entityTranslucent(
                BrickCellModel.trans(c.opacity()).withPath(s -> "textures/" + s + ".png")) : RenderTypes.entitySolid(TEXTURE);
        float[] q = mesh(mould);
        collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            for (int i = 0; i < q.length; i += 15) {
                for (int k = 0; k < 4; k++) {
                    buffer.addVertex(pose, q[i + 3 * k], q[i + 3 * k + 1], q[i + 3 * k + 2]).setColor(argb).setUv(0.5f, 0.5f)
                            .setOverlay(overlay).setLight(light).setNormal(pose, q[i + 12], q[i + 13], q[i + 14]);
                }
            }
        });
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        float[] q = mesh(mould);
        for (int i = 0; i < q.length; i += 15) {
            for (int k = 0; k < 4; k++) {
                output.accept(new Vector3f(q[i + 3 * k], q[i + 3 * k + 1], q[i + 3 * k + 2]));
            }
        }
    }

    /** The mould's mesh as the world draws it, turned to face the viewer and fitted into the block (cached). */
    static float[] mesh(int mould) {
        return MESHES.computeIfAbsent(mould, m -> {
            Piece p = Piece.of(m, 0, 0, 0, 0, 2, Piece.DEFAULT_SCALE);     // (two quarter turns: its front toward the viewer)
            List<float[]> quads = new ArrayList<>();
            PieceMesher.piece(p, List.of(), (a, b, cc, d, n, facing, colour) ->
                    quads.add(new float[] {a.x, a.y, a.z, b.x, b.y, b.z, cc.x, cc.y, cc.z, d.x, d.y, d.z, n.x, n.y, n.z}));
            float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (float[] f : quads) {
                for (int k = 0; k < 4; k++) {
                    for (int a = 0; a < 3; a++) {
                        lo[a] = Math.min(lo[a], f[3 * k + a]);
                        hi[a] = Math.max(hi[a], f[3 * k + a]);
                    }
                }
            }
            float size = Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2]));
            float s = size <= 0 ? 1 : 0.875f / size;
            float[] mid = {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2};
            float[] out = new float[quads.size() * 15];
            int o = 0;
            for (float[] f : quads) {
                for (int k = 0; k < 4; k++) {
                    for (int a = 0; a < 3; a++) {
                        out[o++] = 0.5f + (f[3 * k + a] - mid[a]) * s;
                    }
                }
                out[o++] = f[12];
                out[o++] = f[13];
                out[o++] = f[14];
            }
            return out;
        });
    }

    /** The item model's "model": which mould to draw. */
    public record Unbaked(String mould) implements SpecialModelRenderer.Unbaked<Integer> {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(
                i -> i.group(Codec.STRING.fieldOf("mould").forGetter(Unbaked::mould)).apply(i, Unbaked::new));

        @Override
        public @Nullable SpecialModelRenderer<Integer> bake(SpecialModelRenderer.BakingContext context) {
            int m = Moulds.byKey(mould);
            return m < 0 ? null : new PieceItemRenderer(m);
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }
}
