package dev.studworks.network;

import java.util.List;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Placing and taking pieces: the client works out where its aim puts a piece (client.Placing) and asks; the server
 * checks the reach, the item and the fit, and does it.
 */
public final class SWNetwork {
    private static final String VERSION = "1";

    private SWNetwork() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar(VERSION);
            registrar.playToServer(Place.TYPE, Place.CODEC, Place::handle);
            registrar.playToServer(Take.TYPE, Take.CODEC, Take::handle);
            registrar.playToServer(Resync.TYPE, Resync.CODEC, Resync::handle);
            registrar.playToServer(Turn.TYPE, Turn.CODEC, Turn::handle);
            registrar.playToServer(Lift.TYPE, Lift.CODEC, Lift::handle);
            registrar.playToServer(SetDown.TYPE, SetDown.CODEC, SetDown::handle);
            registrar.playToServer(Unload.TYPE, Unload.CODEC, Unload::handle);
            registrar.playToServer(BuildNeed.TYPE, BuildNeed.CODEC, BuildNeed::handle);
            registrar.playToClient(BuildPart.TYPE, BuildPart.CODEC, (p, c) -> onBuildPart.accept(p));
            BookNetwork.register(event, VERSION);
        });
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Studworks.MODID, name));
    }

    /** Whether a box is within the player's reach (a little slack for the client's aim). */
    private static boolean inReach(ServerPlayer player, AABB box) {
        double reach = player.blockInteractionRange() + 2;
        return box.distanceToSqr(player.getEyePosition()) <= reach * reach;
    }

    /** Put the held piece here: {@code piece} measured from {@code cell}; its mould and colour come from the hand. */
    public record Place(BlockPos cell, Piece piece, boolean offhand) implements CustomPacketPayload {
        public static final Type<Place> TYPE = payloadType("place");
        public static final StreamCodec<RegistryFriendlyByteBuf, Place> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Place::cell, Piece.STREAM_CODEC.cast(), Place::piece, ByteBufCodecs.BOOL, Place::offhand, Place::new);

        @Override
        public Type<Place> type() {
            return TYPE;
        }

        static void handle(Place p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            InteractionHand hand = p.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack held = player.getItemInHand(hand);
            if (!(held.getItem() instanceof PieceItem item) || player.isSpectator()) {
                return;
            }
            Piece q = p.piece;
            if (q.scale() != Piece.DEFAULT_SCALE) {
                return;                                         // (other scales come with DESIGN §3)
            }
            Piece piece = new Piece(item.mould(), PieceItem.colour(held), q.x(), q.y(), q.z(), q.qx(), q.qy(), q.qz(), q.qw(), q.scale());
            BrickWorld.Placed placed = new BrickWorld.Placed(p.cell, piece);
            Level level = player.level();
            if (!inReach(player, placed.box()) || !level.mayInteract(player, p.cell)) {
                return;
            }
            if (BrickWorld.place(level, placed)) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                AABB box = placed.box();
                level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4f, 1.8f);
            }
        }
    }

    /** Sends a player the cells a box reaches into again (block and pieces), so a view that fell behind catches up. */
    static void resend(ServerPlayer player, BrickWorld.Placed where) {
        Level level = player.level();
        for (BlockPos pos : BrickWorld.cells(where.box().inflate(0.5))) {
            if (level.isLoaded(pos)) {
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
                if (level.getBlockEntity(pos) instanceof BrickCellBlockEntity cell) {
                    var packet = cell.getUpdatePacket();
                    if (packet != null) {
                        player.connection.send(packet);
                    }
                }
            }
        }
    }

    /** A client clicked a cell where it saw a piece but found none to take: send it that area again. */
    public record Resync(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Resync> TYPE = payloadType("resync");
        public static final StreamCodec<RegistryFriendlyByteBuf, Resync> CODEC = BlockPos.STREAM_CODEC.map(Resync::new, Resync::pos).cast();

        @Override
        public Type<Resync> type() {
            return TYPE;
        }

        static void handle(Resync p, IPayloadContext context) {
            if (context.player() instanceof ServerPlayer player && player.blockPosition().distSqr(p.pos) < 64 * 64) {
                resend(player, new BrickWorld.Placed(p.pos, Piece.of(0, 0, 40, 40, 40, 0, Piece.DEFAULT_SCALE)));
            }
        }
    }

    /** Why the last take was refused (dev checks read it; empty if it was done). */
    public static volatile String refused = "";

    /** Take the piece at {@code index} of the cell at {@code owner}, if it is still {@code piece}. */
    public record Take(BlockPos owner, int index, Piece piece) implements CustomPacketPayload {
        public static final Type<Take> TYPE = payloadType("take");
        public static final StreamCodec<RegistryFriendlyByteBuf, Take> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Take::owner, ByteBufCodecs.VAR_INT, Take::index, Piece.STREAM_CODEC.cast(), Take::piece, Take::new);

        @Override
        public Type<Take> type() {
            return TYPE;
        }

        static void handle(Take p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) {
                refused = "no player";
                return;
            }
            Level level = player.level();
            // The piece the client means: at its index if still there, else the same piece elsewhere in that cell's list,
            // else the one of that mould nearest where the client saw it (a client a step behind still takes the right one).
            int index = -1;
            if (level.getBlockEntity(p.owner) instanceof BrickCellBlockEntity cell) {
                List<Piece> list = cell.pieces();
                if (p.index >= 0 && p.index < list.size() && list.get(p.index).equals(p.piece)) {
                    index = p.index;
                } else {
                    index = list.indexOf(p.piece);
                    double best = 2.0;
                    for (int i = 0; index < 0 && i < list.size(); i++) {
                        Piece q = list.get(i);
                        double d = Math.sqrt(Math.pow(q.x() - p.piece.x(), 2) + Math.pow(q.y() - p.piece.y(), 2) + Math.pow(q.z() - p.piece.z(), 2));
                        if (q.mould() == p.piece.mould() && d < best) {
                            best = d;
                            index = i;
                        }
                    }
                    if (index >= 0) {
                        for (int i = 0; i < list.size(); i++) {
                            Piece q = list.get(i);
                            double d = Math.sqrt(Math.pow(q.x() - p.piece.x(), 2) + Math.pow(q.y() - p.piece.y(), 2) + Math.pow(q.z() - p.piece.z(), 2));
                            if (q.mould() == p.piece.mould() && d < best) {
                                best = d;
                                index = i;
                            }
                        }
                    }
                }
            }
            if (index < 0) {
                refused = "not there on the server";
                resend(player, new BrickWorld.Placed(p.owner, p.piece));       // (the client's view was behind: show it what's there)
                return;
            }
            Piece actual = ((BrickCellBlockEntity) level.getBlockEntity(p.owner)).pieces().get(index);
            BrickWorld.Placed placed = new BrickWorld.Placed(p.owner, actual);
            if (!inReach(player, placed.box())) {
                refused = "out of reach: " + placed.box() + " from " + player.getEyePosition();
                return;
            }
            if (!level.mayInteract(player, p.owner)) {
                refused = "may not interact at " + p.owner;
                return;
            }
            Piece taken = BrickWorld.remove(level, p.owner, index);
            if (taken == null) {
                refused = "remove gave nothing";
                return;
            }
            refused = "";
            if (!player.getAbilities().instabuild) {
                ItemStack stack = PieceItem.stack(taken.mould(), taken.colour(), 1);
                player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            AABB box = placed.box();
            level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.4f, 1.6f);
        }
    }

    /** The main hand's Build Lifter, or empty. */
    private static ItemStack lifter(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        return held.getItem() instanceof dev.studworks.tool.BuildLifter ? held : ItemStack.EMPTY;
    }

    /** Lift the piece at {@code index} of the cell at {@code owner} (if it is still {@code piece}) and all joined to it. */
    public record Lift(BlockPos owner, int index, Piece piece) implements CustomPacketPayload {
        public static final Type<Lift> TYPE = payloadType("lift");
        public static final StreamCodec<RegistryFriendlyByteBuf, Lift> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Lift::owner, ByteBufCodecs.VAR_INT, Lift::index, Piece.STREAM_CODEC.cast(), Lift::piece, Lift::new);

        @Override
        public Type<Lift> type() {
            return TYPE;
        }

        static void handle(Lift p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) {
                return;
            }
            ItemStack tool = lifter(player);
            if (tool.isEmpty() || dev.studworks.tool.BuildLifter.ref(tool) != null) {
                return;
            }
            Level level = player.level();
            if (!(level.getBlockEntity(p.owner) instanceof BrickCellBlockEntity cell) || p.index < 0 || p.index >= cell.pieces().size()
                    || !cell.pieces().get(p.index).equals(p.piece)) {
                return;
            }
            BrickWorld.Placed start = new BrickWorld.Placed(p.owner, cell.pieces().get(p.index));
            if (!inReach(player, start.box()) || !level.mayInteract(player, p.owner)) {
                return;
            }
            java.util.List<BrickWorld.Placed> group = dev.studworks.brick.Assembly.connected(level, start);
            for (BrickWorld.Placed g : group) {
                if (!level.mayInteract(player, g.cell())) {
                    return;
                }
            }
            dev.studworks.brick.Assembly build = dev.studworks.brick.Assembly.of(group);
            boolean copy = dev.studworks.tool.BuildLifter.isCopier(tool);
            if (copy && !player.getAbilities().instabuild) {
                return;                                         // (the copier is creative's)
            }
            for (BrickWorld.Placed g : copy ? java.util.List.<BrickWorld.Placed>of() : group) {
                if (level.getBlockEntity(g.cell()) instanceof BrickCellBlockEntity owner) {
                    int i = owner.pieces().indexOf(g.piece());
                    if (i >= 0) {
                        BrickWorld.remove(level, g.cell(), i);
                    }
                }
            }
            String id = dev.studworks.brick.LiftedBuilds.of(player.level().getServer()).add(build);
            tool.set(dev.studworks.registry.SWRegistry.LIFTED.get(), new dev.studworks.tool.LiftRef(id, build.parts().size()));
            AABB box = start.box();
            level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.5f, 1.2f);
        }
    }

    /** Set the held build down: its part {@code part} at {@code piece} measured from {@code cell} (that part's turn and place). */
    public record SetDown(int part, BlockPos cell, Piece piece) implements CustomPacketPayload {
        public static final Type<SetDown> TYPE = payloadType("set_down");
        public static final StreamCodec<RegistryFriendlyByteBuf, SetDown> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetDown::part, BlockPos.STREAM_CODEC, SetDown::cell, Piece.STREAM_CODEC.cast(), SetDown::piece, SetDown::new);

        @Override
        public Type<SetDown> type() {
            return TYPE;
        }

        static void handle(SetDown p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) {
                return;
            }
            ItemStack tool = lifter(player);
            dev.studworks.brick.Assembly build = tool.isEmpty() ? null : dev.studworks.tool.BuildLifter.build(player.level().getServer(), tool);
            if (build == null || build.isEmpty() || p.part < 0 || p.part >= build.parts().size()) {
                return;
            }
            Piece ref = build.parts().get(p.part);
            Piece q = p.piece;
            Piece at = new Piece(ref.mould(), ref.colour(), q.x(), q.y(), q.z(), q.qx(), q.qy(), q.qz(), q.qw(), ref.scale());
            java.util.List<BrickWorld.Placed> placed = build.place(p.part, new BrickWorld.Placed(p.cell, at));
            Level level = player.level();
            for (BrickWorld.Placed b : placed) {
                if (!inReach(player, b.box()) && !inReach(player, new BrickWorld.Placed(p.cell, at).box()) || !level.mayInteract(player, b.cell())) {
                    return;
                }
            }
            boolean copy = dev.studworks.tool.BuildLifter.isCopier(tool);
            if (copy && !player.getAbilities().instabuild) {
                return;
            }
            if (BrickWorld.placeAll(level, placed)) {
                if (!copy) {                                    // (the copier keeps its build: another copy, and another)
                    dev.studworks.brick.LiftedBuilds.of(player.level().getServer()).remove(dev.studworks.tool.BuildLifter.ref(tool).id());
                    tool.remove(dev.studworks.registry.SWRegistry.LIFTED.get());
                }
                AABB box = new BrickWorld.Placed(p.cell, at).box();
                level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5f, 1.4f);
            }
        }
    }

    /** Put the held build's pieces back into the inventory (dropping what doesn't fit), emptying the tool. */
    public record Unload() implements CustomPacketPayload {
        public static final Type<Unload> TYPE = payloadType("unload");
        public static final StreamCodec<RegistryFriendlyByteBuf, Unload> CODEC = StreamCodec.unit(new Unload());

        @Override
        public Type<Unload> type() {
            return TYPE;
        }

        static void handle(Unload p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) {
                return;
            }
            ItemStack tool = lifter(player);
            if (tool.isEmpty()) {
                return;
            }
            dev.studworks.tool.LiftRef ref = dev.studworks.tool.BuildLifter.ref(tool);
            dev.studworks.brick.Assembly build = dev.studworks.tool.BuildLifter.build(player.level().getServer(), tool);
            if (ref == null || build == null) {
                tool.remove(dev.studworks.registry.SWRegistry.LIFTED.get());
                return;
            }
            dev.studworks.brick.LiftedBuilds.of(player.level().getServer()).remove(ref.id());
            tool.remove(dev.studworks.registry.SWRegistry.LIFTED.get());
            for (Piece q : player.getAbilities().instabuild || dev.studworks.tool.BuildLifter.isCopier(tool) ? java.util.List.<Piece>of() : build.parts()) {
                player.getInventory().placeItemBackInInventory(PieceItem.stack(q.mould(), q.colour(), 1), net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
    }

    /** Where a client takes a build's parts as they come (client.Placing sets it). */
    public static java.util.function.Consumer<BuildPart> onBuildPart = p -> {};

    /** A client asks for a lifted build (to draw its ghost). */
    public record BuildNeed(String id) implements CustomPacketPayload {
        public static final Type<BuildNeed> TYPE = payloadType("build_need");
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildNeed> CODEC = ByteBufCodecs.STRING_UTF8.map(BuildNeed::new, BuildNeed::id).cast();

        @Override
        public Type<BuildNeed> type() {
            return TYPE;
        }

        static void handle(BuildNeed p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            dev.studworks.brick.Assembly build = dev.studworks.brick.LiftedBuilds.of(player.level().getServer()).get(p.id);
            if (build == null) {
                return;
            }
            io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
            dev.studworks.brick.Assembly.STREAM_CODEC.encode(buf, build);
            byte[] all = new byte[buf.readableBytes()];
            buf.readBytes(all);
            byte[][] parts = BookNetwork.parts(all);
            for (int i = 0; i < parts.length; i++) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new BuildPart(p.id, i, parts.length, parts[i]));
            }
        }
    }

    /** A part of a lifted build, to a client. */
    public record BuildPart(String id, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<BuildPart> TYPE = payloadType("build_part");
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildPart> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BuildPart::id, ByteBufCodecs.VAR_INT, BuildPart::index, ByteBufCodecs.VAR_INT, BuildPart::total,
                ByteBufCodecs.BYTE_ARRAY, BuildPart::data, BuildPart::new);

        @Override
        public Type<BuildPart> type() {
            return TYPE;
        }

        /** The whole build from its parts. */
        public static dev.studworks.brick.Assembly join(byte[][] parts) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            for (byte[] b : parts) {
                out.writeBytes(b);
            }
            return dev.studworks.brick.Assembly.STREAM_CODEC.decode(io.netty.buffer.Unpooled.wrappedBuffer(out.toByteArray()));
        }
    }

    /**
     * Turn a piece on its joint by 15 degrees ({@code way} 1 or -1; DESIGN §7): the piece and everything built on its
     * side (all joined to it but not through the piece it turns against) swing about the joint's axis together, if all
     * of it fits where it would go; else nothing moves.
     */
    public record Turn(BlockPos owner, int index, Piece piece, int way) implements CustomPacketPayload {
        public static final Type<Turn> TYPE = payloadType("turn");
        public static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Turn::owner, ByteBufCodecs.VAR_INT, Turn::index, Piece.STREAM_CODEC.cast(), Turn::piece,
                ByteBufCodecs.VAR_INT, Turn::way, Turn::new);
        /** One turn's step: Shift+R's. */
        public static final double STEP = Math.toRadians(15);

        @Override
        public Type<Turn> type() {
            return TYPE;
        }

        static void handle(Turn p, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) {
                return;
            }
            Level level = player.level();
            if (!(level.getBlockEntity(p.owner) instanceof BrickCellBlockEntity cell)) {
                return;
            }
            int index = cell.pieces().indexOf(p.piece);
            if (index < 0) {
                resend(player, new BrickWorld.Placed(p.owner, p.piece));
                return;
            }
            BrickWorld.Placed start = new BrickWorld.Placed(p.owner, cell.pieces().get(index));
            if (!inReach(player, start.box()) || !level.mayInteract(player, p.owner)) {
                return;
            }
            // The piece itself on a joint, else the nearest piece joined to it that is (a brick built on a hinge's flap
            // turns the flap); none: nothing happens, and nothing is said (after the user's word).
            BrickWorld.Placed jointed = null;
            for (BrickWorld.Placed g : dev.studworks.brick.Assembly.connected(level, start, 256)) {
                if (dev.studworks.brick.Connect.turnJoint(level, g) != null) {
                    jointed = g;
                    break;
                }
            }
            if (jointed == null) {
                return;
            }
            Piece clicked = jointed.piece() == start.piece() ? null : start.piece();
            start = jointed;
            String why = turn(level, start, p.way >= 0 ? STEP : -STEP, clicked);
            if ("away".equals(why)) {
                return;                                         // (the clicked piece isn't on the side that would move)
            }
            if (why != null) {
                player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("studworks.turn." + why));
                return;
            }
            AABB box = start.box();
            level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.3f, 2.0f);
        }
    }

    /** Whether any of these pieces rests on a block (not a piece): its underside on something solid just below it. */
    private static boolean resting(Level level, List<BrickWorld.Placed> side) {
        for (BrickWorld.Placed g : side) {
            AABB b = g.box();
            AABB under = new AABB(b.minX + 0.01, b.minY - 0.002, b.minZ + 0.01, b.maxX - 0.01, b.minY - 0.0005, b.maxZ - 0.01);   // (touching: a hair)
            for (BlockPos pos : BrickWorld.cells(under)) {
                var state = level.getBlockState(pos);
                if (!state.isAir() && !state.is(dev.studworks.registry.SWRegistry.CELL.get()) && !state.getCollisionShape(level, pos).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Turns a piece on its joint by {@code angle} with everything on its side; null if done, else why not ("none", "locked", "blocked"). */
    public static @org.jspecify.annotations.Nullable String turn(Level level, BrickWorld.Placed start, double angle) {
        return turn(level, start, angle, null);
    }

    /** As {@link #turn(Level, BrickWorld.Placed, double)}; "away" (and nothing done) if {@code mustMove} is not on the side that would turn. */
    public static @org.jspecify.annotations.Nullable String turn(Level level, BrickWorld.Placed start, double angle, @org.jspecify.annotations.Nullable Piece mustMove) {
        dev.studworks.brick.Connect.TurnJoint joint = dev.studworks.brick.Connect.turnJoint(level, start);
        if (joint == null) {
            return "none";
        }
        // The two sides of the joint; the smaller one turns (clicking a hinge's base doesn't swing the whole model round it).
        java.util.Set<Piece> stopA = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        stopA.add(joint.partner().piece());
        List<BrickWorld.Placed> sideA = dev.studworks.brick.Assembly.connected(level, start, dev.studworks.brick.Assembly.MAX, stopA);
        java.util.Set<Piece> stopB = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        stopB.add(start.piece());
        List<BrickWorld.Placed> sideB = dev.studworks.brick.Assembly.connected(level, joint.partner(), sideA.size() + 1, stopB);
        // The side resting on the ground (or any block) stays; with both or neither resting, the clicked side turns unless
        // it is the bigger (clicking a hinge's base doesn't swing the whole model round it).
        boolean restA = resting(level, sideA), restB = resting(level, sideB);
        boolean b = restA != restB ? restA : sideB.size() < sideA.size();
        List<BrickWorld.Placed> group = b ? sideB : sideA;
        BrickWorld.Placed own = b ? joint.partner() : start, other = b ? start : joint.partner();
        if (b) {
            angle = -angle;
        }
        for (BrickWorld.Placed g : group) {
            if (g.piece() != own.piece() && dev.studworks.brick.Connect.joined(g, other)) {
                return "locked";                                // (held to the other side some other way too)
            }
        }
        if (mustMove != null && group.stream().noneMatch(g -> g.piece() == mustMove)) {
            return "away";
        }
        org.joml.Quaterniond r = new org.joml.Quaterniond().rotationAxis(angle, joint.axis().x, joint.axis().y, joint.axis().z);
        List<BrickWorld.Placed> moved = new java.util.ArrayList<>(group.size());
        for (BrickWorld.Placed g : group) {
            int l = g.piece().lduPerBlock();
            org.joml.Vector3d o = new org.joml.Vector3d(g.cell().getX() * (double) l + g.piece().x(), g.cell().getY() * (double) l + g.piece().y(),
                    g.cell().getZ() * (double) l + g.piece().z());
            org.joml.Vector3d to = r.transform(o.sub(joint.at())).add(joint.at());
            org.joml.Quaterniond q = new org.joml.Quaterniond(r).mul(new org.joml.Quaterniond(g.piece().qx(), g.piece().qy(), g.piece().qz(), g.piece().qw())).normalize();
            moved.add(BrickWorld.at(g.piece().mould(), g.piece().colour(), to.x, to.y, to.z,
                    new org.joml.Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), g.piece().scale()));
        }
        for (BrickWorld.Placed g : group) {
            if (level.getBlockEntity(g.cell()) instanceof BrickCellBlockEntity owner) {
                int i = owner.pieces().indexOf(g.piece());
                if (i >= 0) {
                    BrickWorld.remove(level, g.cell(), i);
                }
            }
        }
        // A hinge stops one turn short of where it would meet itself: the last turn showed the halves deep in one another
        // (after the user's look). Its next turn must fit too.
        boolean room = true;
        if (joint.hinge()) {
            org.joml.Quaterniond r2 = new org.joml.Quaterniond().rotationAxis(2 * angle, joint.axis().x, joint.axis().y, joint.axis().z);
            for (BrickWorld.Placed g : group) {
                int l = g.piece().lduPerBlock();
                org.joml.Vector3d o = new org.joml.Vector3d(g.cell().getX() * (double) l + g.piece().x(), g.cell().getY() * (double) l + g.piece().y(),
                        g.cell().getZ() * (double) l + g.piece().z());
                org.joml.Vector3d to = r2.transform(o.sub(joint.at())).add(joint.at());
                org.joml.Quaterniond q = new org.joml.Quaterniond(r2).mul(new org.joml.Quaterniond(g.piece().qx(), g.piece().qy(), g.piece().qz(), g.piece().qw())).normalize();
                BrickWorld.Placed next = BrickWorld.at(g.piece().mould(), g.piece().colour(), to.x, to.y, to.z,
                        new org.joml.Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), g.piece().scale()).owned();
                if (!BrickWorld.inAir(level, next) && BrickWorld.blocked(level, next) != null) {
                    room = false;
                    break;
                }
            }
        }
        if (room && BrickWorld.placeAll(level, moved)) {
            return null;
        }
        BrickWorld.placeAll(level, group);                      // (back as it was)
        return "blocked";
    }
}
