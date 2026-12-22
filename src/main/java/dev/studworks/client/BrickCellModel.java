package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.serialization.MapCodec;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.Piece;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import net.neoforged.neoforge.model.data.ModelData;
import org.joml.Vector3f;

/**
 * The brick cell's model (DESIGN §8): its pieces drawn into the chunk's mesh like any block, so thousands of pieces
 * cost what blocks cost and shader packs see them as blocks. Each quad carries its piece's colour as its tint index
 * (the palette is the block's tint list, StudworksClient), on the plain plastic texture.
 */
public final class BrickCellModel {
    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Studworks.MODID, "brick_cell");
    public static final Identifier PLASTIC = Identifier.fromNamespaceAndPath(Studworks.MODID, "block/plastic");

    /** The texture of a see-through amount (Palette.OPACITIES). It is in the texture: Complementary and other shader packs leave out a tint's alpha. */
    static Identifier trans(int opacity) {
        return Identifier.fromNamespaceAndPath(Studworks.MODID, "block/plastic_trans_" + opacity);
    }

    private BrickCellModel() {}

    /** The blockstate file's {@code "type": "studworks:brick_cell"}. */
    public record Unbaked() implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            java.util.Map<Integer, Material.Baked> clear = new java.util.HashMap<>();
            for (int o : dev.studworks.brick.Palette.OPACITIES) {
                clear.put(o, baker.materials().get(new Material(trans(o), true), () -> TYPE.toString()));
            }
            return new Baked(baker.materials().get(new Material(PLASTIC), () -> TYPE.toString()), java.util.Map.copyOf(clear));
        }
    }

    public record Baked(Material.Baked plastic, java.util.Map<Integer, Material.Baked> clear) implements DynamicBlockStateModel {
        @Override
        public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
            ModelData data = level.getModelData(pos);
            List<Piece> pieces = data.get(BrickCellBlockEntity.PIECES);
            List<BrickCellBlockEntity.BigPart> big = data.get(BrickCellBlockEntity.BIG);
            if (pieces == null || pieces.isEmpty() && (big == null || big.isEmpty())) {
                return;
            }
            parts.add(KeptFaces.of(this, pos, data));
        }

        /** A cell's faces, worked out from its model data. */
        Part make(ModelData data) {
            List<Piece> pieces = data.get(BrickCellBlockEntity.PIECES);
            List<BrickCellBlockEntity.BigPart> big = data.get(BrickCellBlockEntity.BIG);
            List<AABB> covers = data.get(BrickCellBlockEntity.COVERS);
            return new Part(bake(pieces == null ? List.of() : pieces, covers == null ? List.of() : covers, big == null ? List.of() : big, plastic, clear), plastic);
        }

        @Override
        public Material.Baked particleMaterial() {
            return plastic;
        }

        @Override
        public int materialFlags() {
            return BakedQuad.FLAG_TRANSLUCENT;                  // (a cell may hold transparent pieces)
        }
    }

    /** The pieces as baked quads. */
    static List<BakedQuad> bake(List<Piece> pieces, List<AABB> covers, List<BrickCellBlockEntity.BigPart> big, Material.Baked plastic,
            java.util.Map<Integer, Material.Baked> clear) {
        List<BakedQuad> out = new ArrayList<>();
        // (one material a colour and one normal a direction, shared by all their faces)
        java.util.Map<Integer, BakedQuad.MaterialInfo> materials = new java.util.HashMap<>();
        java.util.Map<Integer, BakedNormals> normals = new java.util.HashMap<>();
        PieceMesher.Sink sink = (a, b, c, d, n, facing, colour) -> {
            dev.studworks.brick.Palette.Colour is = dev.studworks.brick.Palette.get(colour % PieceMesher.SHADE_OFFSET);
            boolean trans = is.transparent();
            Material.Baked texture = trans ? clear.get(is.opacity()) : plastic;
            BakedQuad.MaterialInfo m = materials.computeIfAbsent(colour, k -> BakedQuad.MaterialInfo.of(texture,
                    trans ? Transparency.TRANSLUCENT : Transparency.NONE, k, true, 0, false));
            long at = middle(texture);
            out.add(new BakedQuad(new Vector3f(a), new Vector3f(b), new Vector3f(c), new Vector3f(d), at, at, at, at, facing, m,
                    normals.computeIfAbsent(BakedNormals.pack(n), BakedNormals::of), BakedColors.DEFAULT));
        };
        PieceMesher.mesh(pieces, covers, sink);
        for (BrickCellBlockEntity.BigPart b : big) {
            BigMesher.draw(b.piece(), b.offset(), sink);
        }
        return out;
    }

    /** The middle of a texture: every corner samples it (each is one plain colour). */
    private static long middle(Material.Baked m) {
        return UVPair.pack((m.sprite().getU0() + m.sprite().getU1()) / 2, (m.sprite().getV0() + m.sprite().getV1()) / 2);
    }

    /** A cell's quads: all of them unculled (pieces rarely fill a block face). */
    record Part(List<BakedQuad> quads, Material.Baked plastic, int flags) implements BlockStateModelPart {
        Part(List<BakedQuad> quads, Material.Baked plastic) {
            this(quads, plastic, flagsOf(quads));
        }

        private static int flagsOf(List<BakedQuad> quads) {
            int f = 0;
            for (BakedQuad q : quads) {
                f |= q.materialInfo().flags();
            }
            return f;
        }
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return direction == null ? quads : List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public Material.Baked particleMaterial() {
            return plastic;
        }

        @Override
        public int materialFlags() {
            return flags;
        }
    }
}
