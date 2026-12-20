package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;

import dev.studworks.Studworks;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The client's side of the mod: the cell's model, the colours, placing by hand. */
@Mod(value = Studworks.MODID, dist = Dist.CLIENT)
public class StudworksClient {
    public StudworksClient(IEventBus modBus) {
        DevRuns.register();                                     // the dev test runs leave the user's mouse and windows alone
        modBus.addListener((RegisterBlockStateModels e) -> e.registerModel(BrickCellModel.TYPE, BrickCellModel.Unbaked.CODEC));
        // The cell's tint list is the palette: a quad's tint index is its piece's colour.
        modBus.addListener((RegisterColorHandlersEvent.BlockTintSources e) -> {
            List<BlockTintSource> palette = new ArrayList<>();
            for (Palette.Colour c : Palette.ALL) {
                palette.add(BlockTintSources.constant(0xFF000000 | c.rgb()));
            }
            // Then every colour at each seam shade (PieceMesher.SHADES, one palette's length apart).
            for (float k : PieceMesher.SHADES) {
                for (Palette.Colour c : Palette.ALL) {
                    int r = Math.min(255, (int) (((c.rgb() >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((c.rgb() >> 8) & 0xFF) * k)),
                            b = Math.min(255, (int) ((c.rgb() & 0xFF) * k));
                    palette.add(BlockTintSources.constant(0xFF000000 | r << 16 | g << 8 | b));
                }
            }
            e.register(palette, SWRegistry.CELL.get());
        });
        modBus.addListener((RegisterColorHandlersEvent.ItemTintSources e) ->
                e.register(Identifier.fromNamespaceAndPath(Studworks.MODID, "piece_colour"), PieceColour.CODEC));
        // Pieces' items are drawn from the same mesh as placed pieces (PieceItemRenderer).
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent e) ->
                e.register(Identifier.fromNamespaceAndPath(Studworks.MODID, "piece"), PieceItemRenderer.Unbaked.MAP_CODEC));
        Placing.register(modBus);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) -> {
            e.register(SWRegistry.PRESS_MENU.get(), BrickPressScreen::new);
            e.register(SWRegistry.BIN_MENU.get(), BrickBinScreen::new);
        });
        BookClient.register(modBus);
    }

    /** An item model's tint: the piece's colour. */
    /** The piece's colour; {@code dark} below 1 darkens it (the insides of holes in icons). */
    public record PieceColour(float dark) implements ItemTintSource {
        public static final MapCodec<PieceColour> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(
                i -> i.group(com.mojang.serialization.Codec.FLOAT.optionalFieldOf("dark", 1f).forGetter(PieceColour::dark)).apply(i, PieceColour::new));

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            int rgb = Palette.get(PieceItem.colour(stack)).rgb();
            if (dark >= 1) {
                return 0xFF000000 | rgb;
            }
            int r = (int) (((rgb >> 16) & 0xFF) * dark), g = (int) (((rgb >> 8) & 0xFF) * dark), b = (int) ((rgb & 0xFF) * dark);
            return 0xFF000000 | r << 16 | g << 8 | b;
        }

        @Override
        public MapCodec<? extends ItemTintSource> type() {
            return CODEC;
        }
    }
}
