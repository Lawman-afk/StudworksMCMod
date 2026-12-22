package dev.studworks.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/**
 * The brick cell's model (DESIGN §8): its pieces drawn into the chunk's mesh like any block, so thousands of pieces
 * cost what blocks cost and shader packs see them as blocks. Each quad carries its piece's colour as its tint index
 * (the palette is the block's tint list, StudworksClient), on the plain plastic texture. 1.21.1's own: put in place of
 * the blockstate file's model once the models are baked.
 */
public final class BrickCellModel {
    public static final ResourceLocation PLASTIC = new ResourceLocation(Studworks.MODID, "block/plastic");
    /** The cell's finished faces, found with the model data (the model isn't told the place when asked for its quads). */
    private static final ModelProperty<Part> PART = new ModelProperty<>();

    /** The texture of a see-through amount (Palette.OPACITIES). It is in the texture: Complementary and other shader packs leave out a tint's alpha. */
    static ResourceLocation trans(int opacity) {
        return new ResourceLocation(Studworks.MODID, "block/plastic_trans_" + opacity);
    }

    private BrickCellModel() {}

    static Baked bake(Function<Material, TextureAtlasSprite> textures) {
        return new Baked(textures);
    }

    public static final class Baked implements IDynamicBakedModel {
        private final Function<Material, TextureAtlasSprite> textures;
        private volatile @Nullable TextureAtlasSprite plastic;
        private volatile @Nullable Map<Integer, TextureAtlasSprite> clear;

        Baked(Function<Material, TextureAtlasSprite> textures) {
            this.textures = textures;
        }

        /** The plain plastic, looked up the first time it's needed (the atlas is made after the models). */
        private TextureAtlasSprite plastic() {
            TextureAtlasSprite p = plastic;
            if (p == null) {
                plastic = p = textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS, PLASTIC));
            }
            return p;
        }

        private Map<Integer, TextureAtlasSprite> clear() {
            Map<Integer, TextureAtlasSprite> c = clear;
            if (c == null) {
                Map<Integer, TextureAtlasSprite> made = new HashMap<>();
                for (int o : Palette.OPACITIES) {
                    made.put(o, textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS, trans(o))));
                }
                clear = c = Map.copyOf(made);
            }
            return c;
        }

        private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.solid()), CLEAR = ChunkRenderTypeSet.of(RenderType.translucent()),
                BOTH = ChunkRenderTypeSet.of(RenderType.solid(), RenderType.translucent());

        private static boolean empty(ModelData data) {
            List<Piece> pieces = data.get(BrickCellBlockEntity.PIECES);
            List<BrickCellBlockEntity.BigPart> big = data.get(BrickCellBlockEntity.BIG);
            return pieces == null || pieces.isEmpty() && (big == null || big.isEmpty());
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            return empty(data) ? data : data.derive().with(PART, KeptFaces.of(this, pos, data)).build();
        }

        /** The faces found with the model data; made here for whoever asks with the block's own data (the cracks of breaking). */
        private @Nullable Part part(ModelData data) {
            Part p = data.get(PART);
            return p != null || empty(data) ? p : KeptFaces.of(this, null, data);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            Part p = part(data);
            return p == null ? ChunkRenderTypeSet.none() : p.clear.isEmpty() ? SOLID : p.solid.isEmpty() ? CLEAR : BOTH;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
            Part p = side != null ? null : part(data);           // (all unculled: pieces rarely fill a block face)
            return p == null ? List.of() : type == null ? p.quads() : type == RenderType.translucent() ? p.clear : type == RenderType.solid() ? p.solid : List.of();
        }

        /** A cell's faces, worked out from its model data. */
        Part make(ModelData data) {
            List<Piece> pieces = data.get(BrickCellBlockEntity.PIECES);
            List<BrickCellBlockEntity.BigPart> big = data.get(BrickCellBlockEntity.BIG);
            List<AABB> covers = data.get(BrickCellBlockEntity.COVERS);
            return faces(pieces == null ? List.of() : pieces, covers == null ? List.of() : covers, big == null ? List.of() : big, plastic(), clear());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean usesBlockLight() {
            return true;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return plastic();
        }

        @Override
        public ItemTransforms getTransforms() {
            return ItemTransforms.NO_TRANSFORMS;
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }
    }

    /** The pieces as baked quads. */
    static Part faces(List<Piece> pieces, List<AABB> covers, List<BrickCellBlockEntity.BigPart> big, TextureAtlasSprite plastic,
            Map<Integer, TextureAtlasSprite> clear) {
        List<BakedQuad> solid = new ArrayList<>(), seeThrough = new ArrayList<>();
        PieceMesher.Sink sink = (a, b, c, d, n, facing, colour) -> {
            Palette.Colour is = Palette.get(colour % PieceMesher.SHADE_OFFSET);
            boolean trans = is.transparent();
            TextureAtlasSprite texture = trans ? clear.get(is.opacity()) : plastic;
            // The middle of the texture for every corner (each is one plain colour).
            int u = Float.floatToRawIntBits((texture.getU0() + texture.getU1()) / 2), v = Float.floatToRawIntBits((texture.getV0() + texture.getV1()) / 2);
            int normal = (Math.round(n.x * 127) & 0xFF) | (Math.round(n.y * 127) & 0xFF) << 8 | (Math.round(n.z * 127) & 0xFF) << 16;
            int[] data = new int[32];
            corner(data, 0, a, u, v, normal);
            corner(data, 1, b, u, v, normal);
            corner(data, 2, c, u, v, normal);
            corner(data, 3, d, u, v, normal);
            (trans ? seeThrough : solid).add(new BakedQuad(data, colour, facing, texture, true, false));
        };
        PieceMesher.mesh(pieces, covers, sink);
        for (BrickCellBlockEntity.BigPart b : big) {
            BigMesher.draw(b.piece(), b.offset(), sink);
        }
        return new Part(List.copyOf(solid), List.copyOf(seeThrough));
    }

    /** One corner in the block format: place, colour, texture, light, normal. */
    private static void corner(int[] data, int i, Vector3f p, int u, int v, int normal) {
        int o = 8 * i;
        data[o] = Float.floatToRawIntBits(p.x);
        data[o + 1] = Float.floatToRawIntBits(p.y);
        data[o + 2] = Float.floatToRawIntBits(p.z);
        data[o + 3] = -1;
        data[o + 4] = u;
        data[o + 5] = v;
        data[o + 7] = normal;
    }

    /** A cell's quads, by the layer they are drawn in. */
    record Part(List<BakedQuad> solid, List<BakedQuad> clear) {
        List<BakedQuad> quads() {
            if (clear.isEmpty()) {
                return solid;
            }
            List<BakedQuad> all = new ArrayList<>(solid);
            all.addAll(clear);
            return all;
        }
    }
}
