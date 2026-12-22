package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;

import dev.studworks.Studworks;
import dev.studworks.brick.Palette;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The client's side of the mod: the cell's model, the colours, placing by hand. */
@Mod(value = Studworks.MODID, dist = Dist.CLIENT)
public class StudworksClient {
    public StudworksClient(IEventBus modBus) {
        DevRuns.register();                                     // the dev test runs leave the user's mouse and windows alone
        modBus.addListener((ModelEvent.ModifyBakingResult e) -> {
            BrickCellModel.Baked model = BrickCellModel.bake(e.getTextureGetter());
            SWRegistry.CELL.get().getStateDefinition().getPossibleStates().forEach(s -> e.getModels().put(BlockModelShaper.stateToModelLocation(s), model));
        });
        // The cell's tint list is the palette: a quad's tint index is its piece's colour.
        modBus.addListener((RegisterColorHandlersEvent.Block e) -> {
            List<Integer> list = new ArrayList<>();
            for (Palette.Colour c : Palette.ALL) {
                list.add(0xFF000000 | c.rgb());                 // (how see-through is the texture's)
            }
            // Then every colour at each seam shade (PieceMesher.SHADES, one palette's length apart).
            for (float k : PieceMesher.SHADES) {
                for (Palette.Colour c : Palette.ALL) {
                    int r = Math.min(255, (int) (((c.rgb() >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((c.rgb() >> 8) & 0xFF) * k)),
                            b = Math.min(255, (int) ((c.rgb() & 0xFF) * k));
                    list.add(0xFF000000 | r << 16 | g << 8 | b);
                }
            }
            int[] palette = list.stream().mapToInt(Integer::intValue).toArray();
            e.register((state, level, pos, tint) -> tint >= 0 && tint < palette.length ? palette[tint] : -1, SWRegistry.CELL.get());
        });
        // Pieces' items are drawn from the same mesh as placed pieces (PieceItemRenderer).
        modBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent e) ->
                e.registerItem(PieceItemRenderer.ITEMS, SWRegistry.PIECES.stream().map(p -> p.get()).toArray(Item[]::new)));
        Placing.register(modBus);
        // Each piece drawn from its LDraw geometry is read, boxed and meshed once while the game loads, off the main
        // thread, so the first one put down doesn't stall the game (after the user's look: a banana, a frog).
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> {
            Thread t = new Thread(StudworksClient::warmUp, "Studworks mesh warm-up");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) -> {
            e.register(SWRegistry.PRESS_MENU.get(), BrickPressScreen::new);
            e.register(SWRegistry.BIN_MENU.get(), BrickBinScreen::new);
        });
        BookClient.register(modBus);
    }

    /** An item model's tint: the piece's colour. */
    private static void warmUp() {
        try {
            for (int m = 0; m < dev.studworks.brick.Moulds.ALL.size(); m++) {
                dev.studworks.brick.Mould mould = dev.studworks.brick.Moulds.get(m);
                mould.boxes();
                if (dev.studworks.brick.Meshes.of(mould.key()) == null) {
                    continue;
                }
                dev.studworks.brick.Piece p = dev.studworks.brick.Piece.of(m, 0, 0, 0, 0, 0, dev.studworks.brick.Piece.DEFAULT_SCALE);
                for (int i = 0; i < 3; i++) {
                    PieceMesher.piece(p, java.util.List.of(), (a, b, c, d, n, facing, colour) -> {});
                    PieceMesher.piece(p, java.util.List.of(), PieceMesher.GHOST_INSET, (a, b, c, d, n, facing, colour) -> {});
                }
                PieceItemRenderer.mesh(m);
            }
        } catch (RuntimeException e) {
            Studworks.LOGGER.warn("Studworks: piece warm-up stopped", e);
        }
    }
}
