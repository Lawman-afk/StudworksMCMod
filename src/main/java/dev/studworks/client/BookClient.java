package dev.studworks.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.instructions.BookData;
import dev.studworks.instructions.InstructionBook;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.Model;
import dev.studworks.instructions.Planned;
import dev.studworks.network.BookNetwork;
import dev.studworks.legacy.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import dev.studworks.port.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.InputEvent;
import dev.studworks.legacy.client.RegisterGuiLayersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import dev.studworks.legacy.client.VanillaGuiLayers;
import dev.studworks.legacy.net.PacketDistributor;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;

/**
 * The Instruction Book on the client (DESIGN §6): the sets it has been sent, placing the model's base, the step keys,
 * the step's ghost (handed to {@link Placing} to draw), the callout of the step's pieces, and snapping a held piece to
 * its place in the step.
 */
public final class BookClient {
    public static final KeyMapping NEXT = new KeyMapping("key.studworks.next_step", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            InputConstants.KEY_RBRACKET, Placing.CATEGORY);
    /** Asks the nearest Brick Bin for the step's pieces. */
    public static final KeyMapping GET = new KeyMapping("key.studworks.get_step", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            InputConstants.KEY_G, Placing.CATEGORY);
    public static final KeyMapping PREVIOUS = new KeyMapping("key.studworks.previous_step", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            InputConstants.KEY_LBRACKET, Placing.CATEGORY);

    private static final Map<String, Instructions> sets = new HashMap<>();
    private static final Map<String, byte[][]> arriving = new HashMap<>();
    private static final Set<String> asked = new HashSet<>();
    /** The finished model the chat was last told about (set and base), so it is told once. */
    private static String finishedShown = "";
    /** Quarter turns of a model whose base is being chosen. */
    private static int turns;

    /** The ghost to draw: its faces (null while they are worked out), how see-through, and the pieces outlined. */
    record Ghost(GhostMesh.@Nullable Stood faces, int alpha, List<BrickWorld.Placed> outlined) {}

    /** The colour of a stand-in for a part the mod doesn't have (Model.place). */
    private static final int STAND_IN = 0x808080;

    /** The active book's step as it stands: worked out again when bricks change, not every frame. */
    private record Left(Instructions set, int step, BlockPos base, int turns, int scale, int changes, List<Planned> pieces, List<BrickWorld.Placed> places,
                        java.util.concurrent.CompletableFuture<GhostMesh> mesh) {
        boolean of(Instructions s, BookData d) {
            return set == s && step == d.step() && base.equals(d.base().get()) && turns == d.turns() && scale == d.scale();
        }
    }

    private static @Nullable Left left;
    private static GhostMesh.@Nullable Stood leftStood;
    private static java.util.concurrent.@Nullable CompletableFuture<GhostMesh> leftStoodOf;
    /** The whole model, while its base is being chosen. */
    private static @Nullable Instructions modelOf;
    private static int modelTurns, modelSize;
    private static java.util.concurrent.@Nullable CompletableFuture<GhostMesh> model;
    private static GhostMesh.@Nullable Stood modelStood;
    private static @Nullable BlockPos modelAt;

    private static Left left(Minecraft mc, Instructions set, BookData d) {
        Left l = left;
        if (l != null && l.of(set, d) && l.changes == BrickWorld.changes()) {
            return l;
        }
        List<Planned> pieces = Model.left(mc.level, set, d.step(), d.base().get(), d.turns(), d.scale());
        if (l != null && l.of(set, d) && l.pieces.equals(pieces)) {
            left = new Left(set, d.step(), l.base, l.turns, l.scale, BrickWorld.changes(), l.pieces, l.places, l.mesh);
            return left;                                        // (bricks changed somewhere else: the same ghost)
        }
        List<BrickWorld.Placed> places = pieces.stream().map(p -> Model.place(p, d.base().get(), d.turns(), d.scale())).toList();
        left = new Left(set, d.step(), d.base().get(), d.turns(), d.scale(), BrickWorld.changes(), pieces, places, mesh(pieces, d.turns(), d.scale()));
        return left;
    }

    /** The ghost of a set's pieces, from its base block's corner. */
    private static java.util.concurrent.CompletableFuture<GhostMesh> mesh(List<Planned> pieces, int turns, int scale) {
        List<dev.studworks.brick.Piece> parts = new ArrayList<>(pieces.size());
        for (Planned p : pieces) {
            BrickWorld.Placed at = Model.place(p, BlockPos.ZERO, turns, scale);
            int l = at.piece().lduPerBlock();
            parts.add(at.piece().moved(at.cell().getX() * l, at.cell().getY() * l, at.cell().getZ() * l));
        }
        return GhostMesh.of(parts, i -> pieces.get(i).known() ? Palette.get(pieces.get(i).colour()).rgb() : STAND_IN);
    }

    private static org.joml.Vector3d corner(BlockPos p) {
        return new org.joml.Vector3d(p.getX(), p.getY(), p.getZ());
    }

    private BookClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(NEXT);
            e.register(PREVIOUS);
            e.register(GET);
        });
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.CROSSHAIR,
                new ResourceLocation(Studworks.MODID, "callout"), (g, delta) -> callout(new dev.studworks.port.GuiGraphicsExtractor(g), delta)));
        BookNetwork.onPart = p -> Minecraft.getInstance().execute(() -> {
            byte[][] parts = arriving.computeIfAbsent(p.id(), k -> new byte[p.total()][]);
            if (p.index() < parts.length) {
                parts[p.index()] = p.data();
            }
            for (byte[] part : parts) {
                if (part == null) {
                    return;
                }
            }
            arriving.remove(p.id());
            try {
                sets.put(p.id(), BookNetwork.Part.join(parts));
            } catch (RuntimeException e) {
                Studworks.LOGGER.warn("A set from the server couldn't be read", e);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent e) -> { if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return; tick(); });
        MinecraftForge.EVENT_BUS.addListener(BookClient::input);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            sets.clear();
            arriving.clear();
            asked.clear();
            left = null;
            leftStood = null;
            leftStoodOf = null;
            modelOf = null;
            model = null;
            modelStood = null;
        });
    }

    /** A set by id, asking the server for it the first time. */
    public static @Nullable Instructions set(String id) {
        Instructions s = sets.get(id);
        if (s == null && !id.isEmpty() && asked.add(id)) {
            PacketDistributor.sendToServer(new BookNetwork.Need(id));
        }
        return s;
    }

    /** A set this client just imported: kept, so it needn't come back from the server. */
    static void imported(String id, Instructions set) {
        sets.put(id, set);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        int slot = InstructionBook.activeSlot(mc.player);
        while (NEXT.consumeClick()) {
            step(mc, slot, +1);
        }
        while (PREVIOUS.consumeClick()) {
            step(mc, slot, -1);
        }
        while (GET.consumeClick()) {
            if (slot >= 0) {
                PacketDistributor.sendToServer(new BookNetwork.GetStep());
            }
        }
        // R turns a model whose base is still to be placed (a held piece takes R otherwise).
        if (choosingBase(mc)) {
            while (Placing.TURN.consumeClick()) {
                turns = (turns + 1) & 3;
            }
            while (Placing.SIZE.consumeClick()) {
                Placing.cycleSize(mc);
            }
        }
    }

    /** Whether a book whose model has no base yet is in hand (R and B are its keys then). */
    static boolean choosingBase(Minecraft mc) {
        InteractionHand hand = mc.player == null ? null : heldBook(mc);
        return hand != null && InstructionBook.data(mc.player.getItemInHand(hand)).base().isEmpty();
    }

    private static void step(Minecraft mc, int slot, int by) {
        if (slot < 0) {
            return;
        }
        BookData d = InstructionBook.data(mc.player.getInventory().getItem(slot));
        Instructions set = set(d.set());
        if (set == null) {
            return;
        }
        int to = dev.studworks.legacy.J21.clamp(d.step() + by, 0, set.steps().size() - 1);
        if (to != d.step()) {
            PacketDistributor.sendToServer(new BookNetwork.SetStep(slot, to));
        }
    }

    /** The hand whose book a right-click uses: the main hand first, as vanilla; an off-hand book only when no piece is in the main hand. */
    private static @Nullable InteractionHand heldBook(Minecraft mc) {
        if (mc.player.getMainHandItem().getItem() instanceof InstructionBook) {
            return InteractionHand.MAIN_HAND;
        }
        if (mc.player.getMainHandItem().getItem() instanceof dev.studworks.brick.PieceItem) {
            return null;
        }
        return mc.player.getOffhandItem().getItem() instanceof InstructionBook ? InteractionHand.OFF_HAND : null;
    }

    private static int slotOf(Minecraft mc, InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : mc.player.getInventory().selected;
    }

    /** Right-click with a book: choose a file; place the model's base; sneak to pick the base up again. */
    private static void input(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.player == null) {
            return;
        }
        InteractionHand hand = heldBook(mc);
        if (hand == null) {
            return;
        }
        event.setCanceled(true);
        int slot = slotOf(mc, hand);
        BookData d = InstructionBook.data(mc.player.getItemInHand(hand));
        if (!d.hasSet() || (mc.player.isShiftKeyDown() && d.base().isEmpty())) {
            mc.setScreen(new BookScreen(slot));
            return;
        }
        if (d.base().isPresent()) {
            if (mc.player.isShiftKeyDown()) {
                PacketDistributor.sendToServer(new BookNetwork.SetBase(slot, Optional.empty(), d.turns(), d.scale()));
                turns = d.turns();
            }
            return;
        }
        BlockPos base = aimedBase(mc);
        if (base != null) {
            event.setSwingHand(true);
            PacketDistributor.sendToServer(new BookNetwork.SetBase(slot, Optional.of(base), turns, Placing.size()));
        }
    }

    /** The block a model's base goes in for the aim: the space in front of the face aimed at. */
    private static @Nullable BlockPos aimedBase(Minecraft mc) {
        BlockHitResult hit = Placing.surface(mc);
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getBlockPos().relative(hit.getDirection());
        }
        return null;
    }

    // --- the ghost ------------------------------------------------------------------------------------------------

    /** What to draw this frame: the active book's step (pieces not yet built), or a held book's whole model where it would stand. */
    static @Nullable Ghost ghost(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return null;
        }
        InteractionHand hand = heldBook(mc);
        if (hand != null) {
            BookData d = InstructionBook.data(mc.player.getItemInHand(hand));
            Instructions set = d.base().isEmpty() ? set(d.set()) : null;
            BlockPos base = set == null ? null : aimedBase(mc);
            if (base != null) {
                if (model == null || modelOf != set || modelTurns != turns || modelSize != Placing.size()) {
                    modelOf = set;
                    modelTurns = turns;
                    modelSize = Placing.size();
                    model = mesh(set.through(set.steps().size() - 1), turns, modelSize);
                    modelStood = null;
                }
                GhostMesh m = model.getNow(null);
                if (m != null && (modelStood == null || !base.equals(modelAt))) {
                    modelStood = new GhostMesh.Stood(m, null, corner(base));
                    modelAt = base;
                }
                return new Ghost(modelStood, 0x50, List.of());
            }
        }
        ItemStack book = InstructionBook.active(mc.player);
        Instructions set = book == null ? null : set(InstructionBook.data(book).set());
        if (set == null) {
            return null;
        }
        Left l = left(mc, set, InstructionBook.data(book));
        if (l.pieces.isEmpty()) {
            return null;
        }
        GhostMesh m = l.mesh.getNow(null);
        if (m != null && leftStoodOf != l.mesh) {
            leftStood = new GhostMesh.Stood(m, null, corner(l.base));
            leftStoodOf = l.mesh;
        }
        return new Ghost(leftStoodOf == l.mesh ? leftStood : null, 0x90, l.places);
    }

    /**
     * The held piece snapped to its place in the active book's step: the step's next piece of the same mould nearest the
     * aim (colours may differ: the player's choice), or null.
     */
    static BrickWorld.@Nullable Placed snap(Minecraft mc, ItemStack held) {
        if (!(((Object) held.getItem()) instanceof PieceItem item) || mc.player == null || mc.level == null) {
            return null;
        }
        ItemStack book = InstructionBook.active(mc.player);
        if (book == null) {
            return null;
        }
        BookData d = InstructionBook.data(book);
        Instructions set = set(d.set());
        if (set == null) {
            return null;
        }
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getViewVector(1f);
        double reach = mc.player.getBlockReach() + 1;
        double slack = dev.studworks.legacy.J21.clamp(3.0 / d.scale(), 0.2, 3);      // (three studs, whatever their size)
        BrickWorld.Placed best = null;
        double bestScore = Double.MAX_VALUE;
        Left l = left(mc, set, d);
        for (int i = 0; i < l.pieces.size(); i++) {
            Planned p = l.pieces.get(i);
            if (p.mould() != item.mould()) {
                continue;
            }
            BrickWorld.Placed at = l.places.get(i);
            Vec3 c = at.box().getCenter();
            double along = c.subtract(eye).dot(look);
            double dist = c.distanceToSqr(eye.add(look.scale(along)));
            if (along < 0 || along > reach || dist > slack * slack) {
                continue;                                       // only near the aim line
            }
            double score = dist + (p.colour() == PieceItem.colour(held) ? 0 : 10);   // the right colour first
            if (score < bestScore) {
                bestScore = score;
                dev.studworks.brick.Piece q = at.piece();
                best = new BrickWorld.Placed(at.cell(), new dev.studworks.brick.Piece(item.mould(), PieceItem.colour(held), q.x(), q.y(), q.z(),
                        q.qx(), q.qy(), q.qz(), q.qw(), q.scale()));
            }
        }
        return best;
    }

    /** Whether a piece snapped to its place in the active book's set fits there. */
    static boolean fits(Minecraft mc, BrickWorld.Placed snapped) {
        ItemStack book = InstructionBook.active(mc.player);
        Instructions set = book == null ? null : set(InstructionBook.data(book).set());
        return (set == null ? BrickWorld.blocked(mc.level, snapped)
                : dev.studworks.instructions.SetFit.blocked(mc.level, set, InstructionBook.data(book), snapped)) == null;
    }

    // --- the callout ----------------------------------------------------------------------------------------------

    /** The booklet's callout: the set, the step, and the step's pieces still to place, with counts. */
    private static void callout(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        ItemStack book = InstructionBook.active(mc.player);
        InteractionHand hand = heldBook(mc);
        if (book == null && hand != null && InstructionBook.data(mc.player.getItemInHand(hand)).hasSet()) {
            BookData d = InstructionBook.data(mc.player.getItemInHand(hand));
            g.fill(4, 4, 4 + 230, 4 + 24, 0xB0101418);
            g.text(mc.font, Component.translatable("studworks.book.place_base", d.name()), 8, 8, 0xFFFFFFFF);
            g.text(mc.font, Component.translatable("studworks.book.place_base_hint"), 8, 18, 0xFFB0B0B0);
            return;
        }
        if (book == null) {
            return;
        }
        BookData d = InstructionBook.data(book);
        Instructions set = set(d.set());
        if (set == null) {
            return;
        }
        List<Planned> left = left(mc, set, d).pieces;
        if (left.isEmpty() && d.step() + 1 >= set.steps().size()) {
            // The last step built: the model is finished, and the book's panel and ghosts go away (after the user's look).
            String done = d.set() + "@" + d.base().get().asLong();
            if (!done.equals(finishedShown)) {
                finishedShown = done;
                mc.player.sendSystemMessage(Component.translatable("studworks.book.finished", d.name()));
            }
            return;
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, Planned> first = new HashMap<>();
        for (Planned p : left) {
            String key = p.known() ? p.mould() + "/" + p.colour() : "?" + p.part();
            counts.merge(key, 1, Integer::sum);
            first.putIfAbsent(key, p);
        }
        // No taller than half the screen: a file without steps may ask for hundreds of kinds at once.
        int cols = 6, most = cols * Math.max(1, (g.guiHeight() / 2 - 26) / 22);
        int more = counts.size() > most ? counts.size() - most + 1 : 0;
        int rows = Math.max(1, (Math.min(counts.size(), most) + cols - 1) / cols);
        int w = 8 + cols * 34, h = 26 + rows * 22;
        g.fill(4, 4, 4 + w, 4 + h, 0xB0101418);
        g.outline(4, 4, w, h, 0xFFE03030);
        g.text(mc.font, Component.translatable("studworks.book.step", d.name(), d.step() + 1, set.steps().size()), 8, 8, 0xFFFFFFFF);
        if (left.isEmpty()) {
            g.text(mc.font, Component.translatable("studworks.book.step_done"), 8, 20, 0xFF80E080);
            return;
        }
        int i = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            Planned p = first.get(e.getKey());
            int x = 8 + (i % cols) * 34, y = 22 + (i / cols) * 22;
            if (more > 0 && i == most - 1) {
                g.text(mc.font, "+" + more, x + 4, y + 5, 0xFFB0B0B0);
                break;
            }
            if (p.known()) {
                g.item(PieceItem.stack(p.mould(), p.colour(), 1), x, y);
            } else {
                g.fill(x + 2, y + 2, x + 14, y + 14, 0xFF808080);
                g.text(mc.font, "?", x + 5, y + 4, 0xFFFFFFFF);
            }
            g.text(mc.font, "x" + e.getValue(), x + 17, y + 8, 0xFFFFFFFF);
            i++;
        }
    }
}
