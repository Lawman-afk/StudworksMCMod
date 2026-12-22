package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * A piece's item (in the inventory, in the hand, dropped): drawn from the same mesh as the piece placed in the world
 * (PieceMesher), so the two never differ (after the user's look: hand-built icons kept drifting from the real shape).
 * Fitted into the item's block, turned so its front faces the viewer; its colour from the stack. 1.21.1's own: the
 * items' models are builtin/entity, and this is what draws them.
 */
public final class PieceItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation TEXTURE = new ResourceLocation(Studworks.MODID, "textures/block/plastic.png");
    /** Each mould's quads, fitted into the unit block: 4 corners (x, y, z) then the normal, per quad. */
    private static final Map<Integer, float[]> MESHES = new ConcurrentHashMap<>();
    private static @Nullable PieceItemRenderer instance;

    /** What the pieces' items are registered with. */
    static final IClientItemExtensions ITEMS = new IClientItemExtensions() {
        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (instance == null) {
                instance = new PieceItemRenderer();
            }
            return instance;
        }
    };

    private PieceItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(((Object) stack.getItem()) instanceof PieceItem item) || !Moulds.valid(item.mould())) {
            return;
        }
        Palette.Colour c = Palette.get(PieceItem.colour(stack));
        int argb = 0xFF000000 | c.rgb();
        VertexConsumer buffer = buffers.getBuffer(c.transparent() ? RenderType.entityTranslucent(
                BrickCellModel.trans(c.opacity()).withPath(s -> "textures/" + s + ".png")) : RenderType.entitySolid(TEXTURE));
        float[] q = mesh(item.mould());
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < q.length; i += 15) {
            for (int k = 0; k < 4; k++) {
                buffer.vertex(dev.studworks.legacy.Verts.matrix(pose), q[i + 3 * k], q[i + 3 * k + 1], q[i + 3 * k + 2]).color(argb).uv(0.5f, 0.5f)
                        .overlayCoords(overlay).uv2(light).normal(dev.studworks.legacy.Verts.normal(pose), q[i + 12], q[i + 13], q[i + 14]).endVertex();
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
}
