package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceItem;
import dev.studworks.brick.PieceRay;
import dev.studworks.network.SWNetwork;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Placing pieces by hand (DESIGN §5): while a piece is held, a see-through ghost shows where it goes, snapped to the
 * studs of what is aimed at (a piece's top, underside or side; a block's face). Right-click places it, left-click on a
 * piece takes that piece, R turns the held piece a quarter turn. The server checks each ask (SWNetwork).
 */
public final class Placing {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(Studworks.MODID, "studworks"));
    public static final KeyMapping TURN = new KeyMapping("key.studworks.turn", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
            InputConstants.KEY_R, CATEGORY);

    /** Ticks before the next piece may be taken (or a block broken) after taking one: creative's pause between blocks. */
    private static final int TAKE_PAUSE = 5;
    private static int takeDelay;
    /** Quarter turns of the held piece. */
    private static int turns;
    /** Where the held piece would go this frame, and whether it fits. */
    private static BrickWorld.@Nullable Placed aimed;
    private static boolean fits;
    /** The piece looked at, for taking. */
    private static PieceRay.@Nullable Hit looked;

    private static final SubmitNodeStorage STORAGE = new SubmitNodeStorage();
    private static final PoseStack IDENTITY = new PoseStack();
    private static @Nullable FeatureRenderDispatcher dispatcher;
    private static final SubmitNodeCollector.CustomGeometryRenderer GHOST = Placing::ghost;
    private static final SubmitNodeCollector.CustomGeometryRenderer OUTLINE = Placing::outline;
    private static Vec3 cam = Vec3.ZERO;
    /** The book's ghost pieces this frame. */
    private static List<BookClient.Ghost> book = List.of();

    private Placing() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(CATEGORY);
            e.register(TURN);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (takeDelay > 0) {
                takeDelay--;
            }
            if (pieceHand(Minecraft.getInstance()) != null) {
                while (TURN.consumeClick()) {
                    turns = (turns + 1) & 3;
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(Placing::input);
        NeoForge.EVENT_BUS.addListener(Placing::draw);
        // The game's own outline would trace a whole cell's pieces as one shape: the piece outline (below) replaces it.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent e) -> {
            if (e.getBlockState().is(SWRegistry.CELL.get())) {
                e.setCanceled(true);
            }
        });
    }

    /**
     * The hand whose piece a right-click places: the main hand first, as vanilla; an off-hand piece only when the main
     * hand holds no Instruction Book (the book's right-click wins, so placing a book never also places a piece).
     */
    private static @Nullable InteractionHand pieceHand(Minecraft mc) {
        if (mc.player == null) {
            return null;
        }
        if (mc.player.getMainHandItem().getItem() instanceof PieceItem) {
            return InteractionHand.MAIN_HAND;
        }
        if (mc.player.getMainHandItem().getItem() instanceof dev.studworks.instructions.InstructionBook) {
            return null;
        }
        return mc.player.getOffhandItem().getItem() instanceof PieceItem ? InteractionHand.OFF_HAND : null;
    }

    /** Right-click places the held piece; left-click on a piece takes it. */
    private static void input(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (event.isUseItem()) {
            InteractionHand hand = pieceHand(mc);
            if (hand == null) {
                return;
            }
            event.setCanceled(true);
            BrickWorld.Placed at = aim(mc, mc.player.getItemInHand(hand));
            if (at != null && fits) {
                event.setSwingHand(true);
                ClientPacketDistributor.sendToServer(new SWNetwork.Place(at.cell(), at.piece(), hand == InteractionHand.OFF_HAND));
            } else {
                event.setSwingHand(false);
            }
        } else if (event.isAttack()) {
            if (takeDelay > 0) {
                // Holding the button: wait as breaking blocks does, then go on (to a piece or a block) at creative's pace.
                event.setCanceled(true);
                event.setSwingHand(false);
                return;
            }
            PieceRay.Hit hit = PieceRay.look(mc.player);
            if (hit != null) {
                event.setCanceled(true);
                event.setSwingHand(true);
                takeDelay = TAKE_PAUSE;
                if (mc.gameMode != null) {
                    ((dev.studworks.mixin.GameModeAccessor) mc.gameMode).studworks$setDestroyDelay(TAKE_PAUSE);
                }
                ClientPacketDistributor.sendToServer(new SWNetwork.Take(hit.owner(), hit.index(), hit.piece()));
            } else if (mc.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                    && mc.level.getBlockState(b.getBlockPos()).is(SWRegistry.CELL.get())) {
                event.setCanceled(true);                        // never break a cell as a block
                event.setSwingHand(false);
            }
        }
    }

    /**
     * Where the held piece goes for the player's aim: measured from a cell, snapped to the studs of what is aimed at.
     * Sets {@link #fits}.
     */
    static BrickWorld.@Nullable Placed aim(Minecraft mc, ItemStack held) {
        fits = false;
        if (!(held.getItem() instanceof PieceItem item) || mc.player == null || mc.level == null
                || !(mc.hitResult instanceof BlockHitResult hr) || hr.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BrickWorld.Placed snapped = BookClient.snap(mc, held);
        if (snapped != null) {
            fits = BrickWorld.blocked(mc.level, snapped.owned()) == null;
            return snapped;                                     // its place in the book's step
        }
        Mould m = Moulds.get(item.mould());
        int scale = Piece.DEFAULT_SCALE, l = Mould.STUD * scale;
        boolean across = (turns & 1) == 1;
        double hx = (across ? m.depth() : m.width()) * Mould.STUD / 2.0, hz = (across ? m.width() : m.depth()) * Mould.STUD / 2.0;
        double h = m.height();
        Vec3 eye = mc.player.getEyePosition();
        Vec3 to = eye.add(mc.player.getViewVector(1f).scale(mc.player.blockInteractionRange()));
        PieceRay.Hit ph = mc.level.getBlockState(hr.getBlockPos()).is(SWRegistry.CELL.get()) ? PieceRay.find(mc.level, hr.getBlockPos(), eye, to) : null;
        double x, y, z;
        boolean side;
        if (ph != null) {
            side = ph.face().getAxis().isHorizontal();
            AABB t = ph.box();
            Vec3 p = ph.point().scale(l);
            double tx0 = t.minX * l, ty0 = t.minY * l, tz0 = t.minZ * l, tx1 = t.maxX * l, ty1 = t.maxY * l, tz1 = t.maxZ * l;
            // The new piece's studs fall on the target's: its middle lies on the target's lattice, shifted by its own half size.
            x = snap(p.x, tx0 + hx);
            z = snap(p.z, tz0 + hz);
            y = ty1;
            switch (ph.face()) {
                case UP -> y = ty1;
                case DOWN -> y = ty0 - h;
                case EAST -> { x = tx1 + hx; y = snapY(p.y, ty0, h); }
                case WEST -> { x = tx0 - hx; y = snapY(p.y, ty0, h); }
                case SOUTH -> { z = tz1 + hz; y = snapY(p.y, ty0, h); }
                case NORTH -> { z = tz0 - hz; y = snapY(p.y, ty0, h); }
            }
        } else {
            Vec3 p = hr.getLocation().scale(l);
            double bottom = hr.getBlockPos().getY() * (double) l;
            Direction face = hr.getDirection();
            side = face.getAxis().isHorizontal();
            // On a block the studs line up with the block's edges.
            x = snap(p.x, hx);
            z = snap(p.z, hz);
            y = p.y;
            switch (face) {
                case UP -> y = p.y;
                case DOWN -> y = p.y - h;
                case EAST -> { x = p.x + hx; y = snapY(p.y, bottom, h); }
                case WEST -> { x = p.x - hx; y = snapY(p.y, bottom, h); }
                case SOUTH -> { z = p.z + hz; y = snapY(p.y, bottom, h); }
                case NORTH -> { z = p.z - hz; y = snapY(p.y, bottom, h); }
            }
        }
        BrickWorld.Placed placed = at(item.mould(), PieceItem.colour(held), x, y, z, scale);
        fits = BrickWorld.blocked(mc.level, placed.owned()) == null;
        if (!fits && side) {
            // Against a side, the nearest plate height that fits (aiming low on a bottom brick would sink it into the ground).
            for (int k = 1; k <= 6 && !fits; k++) {
                for (int sign : new int[] {1, -1}) {
                    BrickWorld.Placed tryAt = at(item.mould(), PieceItem.colour(held), x, y + sign * k * Mould.PLATE, z, scale);
                    if (BrickWorld.blocked(mc.level, tryAt.owned()) == null) {
                        placed = tryAt;
                        fits = true;
                        break;
                    }
                }
            }
        }
        return placed;
    }

    /** The held piece with its underside's middle at (x, y, z) LDU from the world's origin. */
    private static BrickWorld.Placed at(int mould, int colour, double x, double y, double z, int scale) {
        int l = Mould.STUD * scale;
        BlockPos cell = BlockPos.containing(x / l, y / l, z / l);
        return new BrickWorld.Placed(cell, Piece.of(mould, colour, (float) (x - cell.getX() * (double) l), (float) (y - cell.getY() * (double) l),
                (float) (z - cell.getZ() * (double) l), turns, scale));
    }

    /** Dev check (devworld.Lab): places the held piece where the aim puts it now, as a right-click does; returns it. */
    public static BrickWorld.@Nullable Placed placeNow(Minecraft mc) {
        InteractionHand hand = pieceHand(mc);
        BrickWorld.Placed at = hand == null ? null : aim(mc, mc.player.getItemInHand(hand));
        if (at != null && fits) {
            ClientPacketDistributor.sendToServer(new SWNetwork.Place(at.cell(), at.piece(), hand == InteractionHand.OFF_HAND));
            return at;
        }
        return null;
    }

    /** Dev check (devworld.Lab): whether the held piece fits where the aim puts it now. */
    public static boolean fitsNow(Minecraft mc) {
        InteractionHand hand = pieceHand(mc);
        return hand != null && aim(mc, mc.player.getItemInHand(hand)) != null && fits;
    }

    /** The nearest of {@code base + 20k} (a stud lattice) to {@code v}. */
    private static double snap(double v, double base) {
        return base + Math.round((v - base) / Mould.STUD) * (double) Mould.STUD;
    }

    /** A height on the plate grid from {@code base}, the piece's middle nearest the aim. */
    private static double snapY(double aimY, double base, double h) {
        return base + Math.round((aimY - base - h / 2) / Mould.PLATE) * (double) Mould.PLATE;
    }

    // --- the ghost ------------------------------------------------------------------------------------------------

    private static void draw(RenderLevelStageEvent.AfterLevel event) {
        Minecraft mc = Minecraft.getInstance();
        InteractionHand hand = pieceHand(mc);
        aimed = hand == null ? null : aim(mc, mc.player.getItemInHand(hand));
        looked = hand == null && mc.player != null ? PieceRay.look(mc.player) : null;
        book = BookClient.ghosts(mc);
        if (aimed == null && looked == null && book.isEmpty()) {
            return;
        }
        cam = event.getLevelRenderState().cameraRenderState.pos;
        if (aimed != null || !book.isEmpty()) {
            STORAGE.order(0).afterTerrain.submit(new CustomFeatureRenderer.Submit(IDENTITY.last(), RenderTypes.debugQuads(), GHOST));
        }
        STORAGE.order(0).afterTerrain.submit(new CustomFeatureRenderer.Submit(IDENTITY.last(), RenderTypes.linesTranslucent(), OUTLINE));
        if (dispatcher == null) {
            dispatcher = new FeatureRenderDispatcher(mc.gameRenderer.renderBuffers(), mc.getModelManager(), mc.getAtlasManager(), mc.font,
                    mc.gameRenderer.gameRenderState());
        }
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(STORAGE)) {
            if (!frame.isEmpty()) {
                RenderTarget main = mc.gameRenderer.mainRenderTarget();
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Studworks ghost",
                        main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
                    RenderSystem.bindDefaultUniforms(pass);
                    FeatureRenderDispatcher.renderAllFeatures(pass, frame);
                }
            }
        } finally {
            modelView.popMatrix();
        }
    }

    /** The held piece where it would go, in its colour (red if it doesn't fit), see-through. */
    private static void ghost(PoseStack.Pose pose, VertexConsumer buffer) {
        for (BookClient.Ghost g : book) {
            if (g.standIn()) {
                // A part the mod doesn't have yet: a grey 1x1 brick on the stud nearest where it goes (Model.place).
                piece(pose, buffer, g.at(), 0x80808080);
            } else {
                piece(pose, buffer, g.at(), g.argb());
            }
        }
        BrickWorld.Placed at = aimed;
        if (at != null) {
            piece(pose, buffer, at, (0x90 << 24) | (fits ? Palette.get(at.piece().colour()).rgb() : 0xE02020));
        }
    }

    private static void piece(PoseStack.Pose pose, VertexConsumer buffer, BrickWorld.Placed at, int argb) {
        float ox = (float) (at.cell().getX() - cam.x), oy = (float) (at.cell().getY() - cam.y), oz = (float) (at.cell().getZ() - cam.z);
        List<AABB> none = new ArrayList<>();
        PieceMesher.piece(at.piece(), none, PieceMesher.GHOST_INSET, (a, b, c, d, n, facing, colour) -> {
            float shade = switch (facing) {
                case UP -> 1f;
                case DOWN -> 0.5f;
                case NORTH, SOUTH -> 0.8f;
                default -> 0.65f;
            };
            int col = (argb & 0xFF000000) | (int) (((argb >> 16) & 0xFF) * shade) << 16 | (int) (((argb >> 8) & 0xFF) * shade) << 8 | (int) ((argb & 0xFF) * shade);
            vertex(buffer, pose, a, ox, oy, oz, col);
            vertex(buffer, pose, b, ox, oy, oz, col);
            vertex(buffer, pose, c, ox, oy, oz, col);
            vertex(buffer, pose, d, ox, oy, oz, col);
        });
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, Vector3f p, float ox, float oy, float oz, int colour) {
        b.addVertex(pose, p.x + ox, p.y + oy, p.z + oz).setColor(colour);
    }

    /** A thin outline round the piece that would be taken, or round the ghost. */
    private static void outline(PoseStack.Pose pose, VertexConsumer buffer) {
        for (BookClient.Ghost g : book) {
            if (g.outline() != 0) {
                box(pose, buffer, g.at().piece().fullBox().move(g.at().cell().getX(), g.at().cell().getY(), g.at().cell().getZ()), g.outline());
            }
        }
        AABB box = null;
        int colour = 0xC0FFFFFF;
        if (aimed != null) {
            box = aimed.piece().fullBox().move(aimed.cell().getX(), aimed.cell().getY(), aimed.cell().getZ());
            colour = fits ? 0xC0FFFFFF : 0xE0FF3030;
        } else if (looked != null) {
            box = looked.piece().fullBox().move(looked.owner().getX(), looked.owner().getY(), looked.owner().getZ());
            colour = 0x90000000;
        }
        if (box != null) {
            box(pose, buffer, box, colour);
        }
    }

    private static void box(PoseStack.Pose pose, VertexConsumer buffer, AABB box, int colour) {
        box = box.move(-cam.x, -cam.y, -cam.z).inflate(0.002);
        float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ, x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        line(buffer, pose, x0, y0, z0, x1, y0, z0, colour);
        line(buffer, pose, x1, y0, z0, x1, y0, z1, colour);
        line(buffer, pose, x1, y0, z1, x0, y0, z1, colour);
        line(buffer, pose, x0, y0, z1, x0, y0, z0, colour);
        line(buffer, pose, x0, y1, z0, x1, y1, z0, colour);
        line(buffer, pose, x1, y1, z0, x1, y1, z1, colour);
        line(buffer, pose, x1, y1, z1, x0, y1, z1, colour);
        line(buffer, pose, x0, y1, z1, x0, y1, z0, colour);
        line(buffer, pose, x0, y0, z0, x0, y1, z0, colour);
        line(buffer, pose, x1, y0, z0, x1, y1, z0, colour);
        line(buffer, pose, x1, y0, z1, x1, y1, z1, colour);
        line(buffer, pose, x0, y0, z1, x0, y1, z1, colour);
    }

    private static void line(VertexConsumer b, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= len;
        dy /= len;
        dz /= len;
        b.addVertex(p, x0, y0, z0).setColor(c).setNormal(p, dx, dy, dz).setLineWidth(2f);
        b.addVertex(p, x1, y1, z1).setColor(c).setNormal(p, dx, dy, dz).setLineWidth(2f);
    }
}
