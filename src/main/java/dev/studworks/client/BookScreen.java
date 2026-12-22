package dev.studworks.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import dev.studworks.Studworks;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.LDrawReader;
import dev.studworks.network.BookNetwork;
import net.minecraft.ChatFormatting;
import dev.studworks.port.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import dev.studworks.legacy.net.PacketDistributor;

/**
 * Choosing a set for an Instruction Book (DESIGN §6): the building files in the game folder's {@code brick_instructions}
 * folder (LDraw .ldr / .mpd, Studio .io), one button each. The file is read here and the set sent to the server.
 */
public final class BookScreen extends Screen {
    public static final String FOLDER = "brick_instructions";
    private static final int W = 300, H = 236, PER_PAGE = 7;

    private final int slot;
    private final List<Path> files = new ArrayList<>();
    private int page;
    private Component status = Component.empty();

    public BookScreen(int slot) {
        super(Component.translatable("studworks.book.title"));
        this.slot = slot;
    }

    static Path folder() {
        return net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve(FOLDER);
    }

    private int left() {
        return (this.width - W) / 2;
    }

    private int top() {
        return (this.height - H) / 2;
    }

    @Override
    protected void init() {
        files.clear();
        try {
            Files.createDirectories(folder());
            try (Stream<Path> list = Files.list(folder())) {
                list.filter(p -> {
                    String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    return Files.isRegularFile(p) && (n.endsWith(".ldr") || n.endsWith(".mpd") || n.endsWith(".io"));
                }).sorted().forEach(files::add);
            }
        } catch (IOException e) {
            status = Component.translatable("studworks.book.no_folder").withStyle(ChatFormatting.RED);
        }
        int x = left() + 12, y = top() + 44;
        for (int i = page * PER_PAGE; i < Math.min(files.size(), (page + 1) * PER_PAGE); i++) {
            Path file = files.get(i);
            addRenderableWidget(Button.builder(Component.literal(file.getFileName().toString()), b -> pick(file)).bounds(x, y, W - 24, 20).build());
            y += 22;
        }
        int by = top() + H - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turnPage(-1)).bounds(x, by, 20, 20).build()).active = page > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turnPage(1)).bounds(x + 22, by, 20, 20).build()).active =
                (page + 1) * PER_PAGE < files.size();
        addRenderableWidget(Button.builder(Component.translatable("studworks.book.copy_folder"), b -> {
            minecraft.keyboardHandler.setClipboard(folder().toAbsolutePath().toString());
            status = Component.translatable("studworks.book.copied", folder().toAbsolutePath().toString()).withStyle(ChatFormatting.GREEN);
        }).bounds(x + 46, by, 120, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left() + W - 12 - 80, by, 80, 20).build());
    }

    private void turnPage(int by) {
        page += by;
        rebuildWidgets();
    }

    /** Reads the file, sends the set to the server in parts, and keeps it here. */
    private void pick(Path file) {
        String name = file.getFileName().toString();
        try {
            importFile(slot, file);
            onClose();
        } catch (IOException | RuntimeException e) {
            Studworks.LOGGER.warn("Couldn't read {}", file, e);
            status = Component.translatable("studworks.book.unreadable", name, String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
        }
    }

    /** Imports a building file into the book in {@code slot} (also the Lab's check). */
    public static Instructions importFile(int slot, Path file) throws IOException {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        String name = file.getFileName().toString();
        {
            Instructions set = LDrawReader.read(name, Files.readAllBytes(file));
            byte[] data = BookNetwork.encode(set);
            byte[][] parts = BookNetwork.parts(data);
            for (int i = 0; i < parts.length; i++) {
                PacketDistributor.sendToServer(new BookNetwork.Upload(slot, name, i, parts.length, parts[i]));
            }
            BookClient.imported(BookNetwork.id(data), set);
            int missing = set.missing().values().stream().mapToInt(Integer::intValue).sum();
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.translatable("studworks.book.imported", set.name(), set.steps().size(), set.pieceCount()));
                if (missing > 0) {
                    minecraft.player.sendSystemMessage(Component.translatable("studworks.book.missing", missing, String.join(", ", set.missing().keySet()))
                            .withStyle(ChatFormatting.GRAY));
                }
            }
            return set;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void renderBackground(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        super.renderBackground(g.unwrap());
        g.fill(left(), top(), left() + W, top() + H, 0xE0181C20);
        g.outline(left(), top(), W, H, 0xFFE03030);
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        this.renderBackground(g.unwrap(), mouseX, mouseY, partial);   // (1.20.1's Screen.render draws no background)
        super.render(g.unwrap(), mouseX, mouseY, partial);
        int x = left() + 12, y = top() + 10;
        g.text(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFFFF);
        y += 12;
        Component hint = files.isEmpty() ? Component.translatable("studworks.book.empty", FOLDER) : Component.translatable("studworks.book.choose");
        for (FormattedCharSequence line : this.font.split(hint, W - 24)) {
            g.text(this.font, line, x, y, 0xFFB0B0B0);
            y += 10;
        }
        int sy = top() + H - 44;
        for (FormattedCharSequence line : this.font.split(status, W - 24)) {
            g.text(this.font, line, x, sy, 0xFFFFFFFF);
            sy += 10;
        }
    }
}
