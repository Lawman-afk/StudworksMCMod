package dev.studworks.network;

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
                return;
            }
            Level level = player.level();
            if (!(level.getBlockEntity(p.owner) instanceof BrickCellBlockEntity cell) || p.index < 0 || p.index >= cell.pieces().size()
                    || !cell.pieces().get(p.index).equals(p.piece)) {
                return;
            }
            BrickWorld.Placed placed = new BrickWorld.Placed(p.owner, p.piece);
            if (!inReach(player, placed.box()) || !level.mayInteract(player, p.owner)) {
                return;
            }
            Piece taken = BrickWorld.remove(level, p.owner, p.index);
            if (taken == null) {
                return;
            }
            if (!player.getAbilities().instabuild) {
                ItemStack stack = PieceItem.stack(taken.mould(), taken.colour(), 1);
                player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            AABB box = placed.box();
            level.playSound(null, box.getCenter().x, box.getCenter().y, box.getCenter().z, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.4f, 1.6f);
        }
    }
}
