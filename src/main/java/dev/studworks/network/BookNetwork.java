package dev.studworks.network;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.instructions.BookData;
import dev.studworks.instructions.InstructionBook;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.Library;
import dev.studworks.instructions.Planned;
import dev.studworks.registry.SWRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import dev.studworks.legacy.net.ByteBufCodecs;
import dev.studworks.legacy.net.StreamCodec;
import dev.studworks.legacy.net.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import dev.studworks.legacy.net.PacketDistributor;
import dev.studworks.legacy.net.RegisterPayloadHandlersEvent;
import dev.studworks.legacy.net.IPayloadContext;

/**
 * The Instruction Book's packets (DESIGN §6). A set goes to the server once, in parts (a client may send only small
 * packets), is kept in the world's {@link Library}, and comes back to any client whose book names it. The book's step
 * and base are set by the client's asks, checked here.
 */
public final class BookNetwork {
    /** Bytes in one part of a set on the wire (a client's packets must stay under 32 KiB). */
    public static final int PART = 30_000;
    /** The biggest set accepted (pieces), and parts. */
    private static final int MAX_PIECES = 60_000, MAX_PARTS = 200;

    /** On the client: a part of a set arrived (set by the client: client.BookClient). */
    public static Consumer<Part> onPart = p -> {};

    private static final Map<UUID, Map<String, byte[][]>> uploads = new HashMap<>();

    private BookNetwork() {}

    static void register(RegisterPayloadHandlersEvent event, String version) {
        var registrar = event.registrar(version);
        registrar.playToServer(Upload.TYPE, Upload.CODEC, Upload::handle);
        registrar.playToServer(SetBase.TYPE, SetBase.CODEC, SetBase::handle);
        registrar.playToServer(SetStep.TYPE, SetStep.CODEC, SetStep::handle);
        registrar.playToServer(Need.TYPE, Need.CODEC, Need::handle);
        registrar.playToServer(GetStep.TYPE, GetStep.CODEC, (p, c) -> {
            if (((Object) c.player()) instanceof ServerPlayer player) {
                dev.studworks.make.BrickBinBlockEntity.giveStep(player, dev.studworks.make.BrickBinBlockEntity.near(player));
            }
        });
        registrar.playToClient(Part.TYPE, Part.CODEC, (p, c) -> onPart.accept(p));
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String name) {
        return new CustomPacketPayload.Type<>(new ResourceLocation(Studworks.MODID, name));
    }

    /** A set as bytes, and its id (from its contents). */
    public static byte[] encode(Instructions set) {
        ByteBuf buf = Unpooled.buffer();
        Instructions.STREAM_CODEC.encode(buf, set);
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }

    public static Instructions decode(byte[] data) {
        return Instructions.STREAM_CODEC.decode(Unpooled.wrappedBuffer(data));
    }

    public static String id(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data)).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Splits bytes into parts for the wire. */
    public static byte[][] parts(byte[] data) {
        int n = Math.max(1, (data.length + PART - 1) / PART);
        byte[][] out = new byte[n][];
        for (int i = 0; i < n; i++) {
            out[i] = java.util.Arrays.copyOfRange(data, i * PART, Math.min(data.length, (i + 1) * PART));
        }
        return out;
    }

    private static byte[] join(byte[][] parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }

    private static boolean isBook(ServerPlayer player, int slot) {
        return slot >= 0 && slot < player.getInventory().getContainerSize() && player.getInventory().getItem(slot).getItem() instanceof InstructionBook;
    }

    /** A part of a set the player imports into the book in {@code slot}. */
    public record Upload(int slot, String name, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<Upload> TYPE = payloadType("upload");
        public static final StreamCodec<FriendlyByteBuf, Upload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Upload::slot, ByteBufCodecs.STRING_UTF8, Upload::name, ByteBufCodecs.VAR_INT, Upload::index,
                ByteBufCodecs.VAR_INT, Upload::total, ByteBufCodecs.BYTE_ARRAY, Upload::data, Upload::new);

        @Override
        public Type<Upload> type() {
            return TYPE;
        }

        static void handle(Upload p, IPayloadContext context) {
            if (!(((Object) context.player()) instanceof ServerPlayer player) || p.total < 1 || p.total > MAX_PARTS || p.index < 0 || p.index >= p.total
                    || p.data.length > PART || !isBook(player, p.slot)) {
                return;
            }
            Map<String, byte[][]> mine = uploads.computeIfAbsent(player.getUUID(), u -> new HashMap<>());
            String key = p.slot + "/" + p.name + "/" + p.total;
            byte[][] parts = mine.computeIfAbsent(key, k -> new byte[p.total][]);
            parts[p.index] = p.data;
            for (byte[] part : parts) {
                if (part == null) {
                    return;
                }
            }
            mine.remove(key);
            byte[] data = join(parts);
            Instructions set;
            try {
                set = decode(data);
            } catch (RuntimeException e) {
                player.sendSystemMessage(Component.translatable("studworks.book.bad_file", p.name));
                return;
            }
            if (!valid(set)) {
                player.sendSystemMessage(Component.translatable("studworks.book.too_big", p.name));
                return;
            }
            String id = id(data);
            Library.of(player.level().getServer()).put(id, set);
            ItemStack book = player.getInventory().getItem(p.slot);
            dev.studworks.legacy.component.Comps.set(book, SWRegistry.BOOK.get(), new BookData(id, set.name(), 0, Optional.empty(), 0, dev.studworks.brick.Piece.DEFAULT_SCALE));
            Studworks.LOGGER.info("{} imported \"{}\": {} steps, {} pieces", player.getName().getString(), set.name(), set.steps().size(), set.pieceCount());
        }

        private static boolean valid(Instructions set) {
            if (set.pieceCount() > MAX_PIECES || set.steps().isEmpty()) {
                return false;
            }
            for (List<Planned> s : set.steps()) {
                for (Planned q : s) {
                    if (q.mould() >= Moulds.ALL.size() || !Palette.valid(q.colour()) || !Float.isFinite(q.x() + q.y() + q.z())) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    /** Places (or picks up, with none) the base of the book in {@code slot}'s model, turned {@code turns} quarter turns, {@code scale} studs to a block. */
    public record SetBase(int slot, Optional<BlockPos> base, int turns, int scale) implements CustomPacketPayload {
        public static final Type<SetBase> TYPE = payloadType("set_base");
        public static final StreamCodec<FriendlyByteBuf, SetBase> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetBase::slot, ByteBufCodecs.optional(dev.studworks.legacy.net.Codecs.BLOCK_POS), SetBase::base, ByteBufCodecs.VAR_INT, SetBase::turns,
                ByteBufCodecs.VAR_INT, SetBase::scale,
                SetBase::new);

        @Override
        public Type<SetBase> type() {
            return TYPE;
        }

        static void handle(SetBase p, IPayloadContext context) {
            if (!(((Object) context.player()) instanceof ServerPlayer player) || !isBook(player, p.slot)) {
                return;
            }
            if (!dev.studworks.brick.Piece.validScale(p.scale)) {
                return;
            }
            if (p.base.isPresent() && p.base.get().distToCenterSqr(player.position()) > 64 * 64) {
                return;
            }
            ItemStack book = player.getInventory().getItem(p.slot);
            BookData d = InstructionBook.data(book);
            // Placing the model (it had no base): building starts at step 1 (the user saw it start on the last step).
            if (p.base.isPresent() && d.base().isEmpty()) {
                d = d.withStep(0);
            }
            dev.studworks.legacy.component.Comps.set(book, SWRegistry.BOOK.get(), d.withBase(p.base, Math.floorMod(p.turns, 4), p.scale));
        }
    }

    /** Turns the book in {@code slot} to step {@code step}. */
    public record SetStep(int slot, int step) implements CustomPacketPayload {
        public static final Type<SetStep> TYPE = payloadType("set_step");
        public static final StreamCodec<FriendlyByteBuf, SetStep> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetStep::slot, ByteBufCodecs.VAR_INT, SetStep::step, SetStep::new);

        @Override
        public Type<SetStep> type() {
            return TYPE;
        }

        static void handle(SetStep p, IPayloadContext context) {
            if (!(((Object) context.player()) instanceof ServerPlayer player) || !isBook(player, p.slot)) {
                return;
            }
            ItemStack book = player.getInventory().getItem(p.slot);
            BookData d = InstructionBook.data(book);
            Instructions set = Library.of(player.level().getServer()).get(d.set());
            if (set != null) {
                dev.studworks.legacy.component.Comps.set(book, SWRegistry.BOOK.get(), d.withStep(dev.studworks.legacy.J21.clamp(p.step, 0, set.steps().size() - 1)));
            }
        }
    }

    /** A player asks the nearest Brick Bin for their book's step's pieces (the key, G). */
    public record GetStep() implements CustomPacketPayload {
        public static final Type<GetStep> TYPE = payloadType("get_step");
        public static final StreamCodec<FriendlyByteBuf, GetStep> CODEC = StreamCodec.unit(new GetStep());

        @Override
        public Type<GetStep> type() {
            return TYPE;
        }
    }

    /** A client asks for a set its book names. */
    public record Need(String id) implements CustomPacketPayload {
        public static final Type<Need> TYPE = payloadType("need");
        public static final StreamCodec<FriendlyByteBuf, Need> CODEC = ByteBufCodecs.STRING_UTF8.map(Need::new, Need::id).cast();

        @Override
        public Type<Need> type() {
            return TYPE;
        }

        static void handle(Need p, IPayloadContext context) {
            if (!(((Object) context.player()) instanceof ServerPlayer player)) {
                return;
            }
            Instructions set = Library.of(player.level().getServer()).get(p.id);
            if (set == null) {
                return;
            }
            byte[][] parts = parts(encode(set));
            for (int i = 0; i < parts.length; i++) {
                PacketDistributor.sendToPlayer(player, new Part(p.id, i, parts.length, parts[i]));
            }
        }
    }

    /** A part of a set, to a client. */
    public record Part(String id, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<Part> TYPE = payloadType("part");
        public static final StreamCodec<FriendlyByteBuf, Part> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Part::id, ByteBufCodecs.VAR_INT, Part::index, ByteBufCodecs.VAR_INT, Part::total,
                ByteBufCodecs.BYTE_ARRAY, Part::data, Part::new);

        @Override
        public Type<Part> type() {
            return TYPE;
        }

        /** The whole set from its parts, once all have come. */
        public static Instructions join(byte[][] parts) {
            return decode(BookNetwork.join(parts));
        }
    }

    /** For the inventory slot numbers the packets use. */
    public static int offhandSlot() {
        return Inventory.SLOT_OFFHAND;
    }
}
