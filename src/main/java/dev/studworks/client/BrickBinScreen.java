package dev.studworks.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.make.BrickBinBlockEntity;
import dev.studworks.make.BrickBinMenu;
import dev.studworks.port.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import dev.studworks.port.input.KeyEvent;
import dev.studworks.port.input.MouseButtonEvent;
import dev.studworks.port.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * The Brick Bin's screen (DESIGN §10): its pieces by count, searchable by part number, name or colour, sorted by
 * piece or by colour; click takes a stack, right-click one. A creative player sees every piece, endless. The button
 * hands out the Instruction Book's current step.
 */
public class BrickBinScreen extends AbstractContainerScreen<BrickBinMenu> {
    @Override
    protected void renderBg(net.minecraft.client.gui.GuiGraphics gg_, float partial_, int mouseX_, int mouseY_) {}

    static final ResourceLocation TEXTURE = new ResourceLocation(Studworks.MODID, "textures/gui/brick_bin.png");
    // Layout (mirrored from tools/gui.py).
    private static final int W = 176, H = 234;
    private static final int SEARCH_X = 7, SEARCH_Y = 38, SEARCH_W = 140, SEARCH_H = 12;
    private static final int GRID_X = 7, GRID_Y = 54, COLS = 8, ROWS = 4;
    private static final int SCROLL_X = 153, SCROLL_Y = 54, SCROLL_H = 72;

    private record Entry(int mould, int colour, int count) {}

    private static boolean byColour;
    private @Nullable EditBox search;
    private String query = "";
    private int scroll;
    private boolean dragging;
    private List<Entry> shown = List.of();

    public BrickBinScreen(BrickBinMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = W;
        this.imageHeight = H;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
    }

    private boolean creative() {
        return minecraft != null && minecraft.player != null && minecraft.player.getAbilities().instabuild;
    }

    @Override
    protected void init() {
        super.init();
        search = new EditBox(font, leftPos + SEARCH_X + 2, topPos + SEARCH_Y + 2, SEARCH_W - 4, SEARCH_H - 2, Component.translatable("studworks.screen.search"));
        search.setBordered(false);
        search.setMaxLength(40);
        search.setTextColor(ScreenBits.TEXT_LIGHT);
        search.setHint(Component.translatable("studworks.screen.search_pieces").withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)));
        search.setValue(query);
        search.setResponder(s -> {
            query = s;
            scroll = 0;
        });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal(byColour ? "C" : "P"), b -> {
            byColour = !byColour;
            b.setMessage(Component.literal(byColour ? "C" : "P"));
        }).bounds(leftPos + 151, topPos + 36, 18, 15).tooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.translatable("studworks.bin.sort"))).build());
        addRenderableWidget(Button.builder(Component.translatable("studworks.bin.get_step"), b -> button(BrickBinMenu.BUTTON_STEP))
                .bounds(leftPos + 7, topPos + 130, 162, 14).build());
    }

    private void button(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    /** What {@link #shown} was laid out for. */
    private String laidOut = "";
    private int keptCount;

    /** Lays the pieces out again if anything they depend on changed (a creative bin's are over 100,000: never each frame). */
    private void layout() {
        String now = creative() + "/" + byColour + "/" + menu.bin().news() + "/" + query;
        if (now.equals(laidOut)) {
            return;
        }
        laidOut = now;
        keptCount = pieces();
        List<Entry> out = new ArrayList<>();
        if (creative()) {
            int moulds = Moulds.ALL.size(), colours = Palette.ALL.size();
            boolean[] mould = new boolean[moulds], colour = new boolean[colours];
            for (int m = 0; m < moulds; m++) {
                mould[m] = ScreenBits.matches(m, query);
            }
            for (int c = 0; c < colours; c++) {
                colour[c] = ScreenBits.matchesColour(c, query);
            }
            for (int i = 0; i < moulds * colours; i++) {        // (already in order)
                int m = byColour ? i % moulds : i / colours, c = byColour ? i / moulds : i % colours;
                if (mould[m] || colour[c]) {
                    out.add(new Entry(m, c, -1));
                }
            }
            shown = out;
            return;
        } else {
            for (Map.Entry<Integer, Integer> e : menu.bin().stock().entrySet()) {
                int m = e.getKey() >> 8, c = e.getKey() & 0xFF;
                if (ScreenBits.matches(m, c, query)) {
                    out.add(new Entry(m, c, e.getValue()));
                }
            }
        }
        out.sort(byColour ? Comparator.comparingInt(Entry::colour).thenComparingInt(Entry::mould)
                : Comparator.comparingInt(Entry::mould).thenComparingInt(Entry::colour));
        shown = out;
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + COLS - 1) / COLS - ROWS);
    }

    private int pieces() {
        int n = 0;
        for (int v : menu.bin().stock().values()) {
            n += v;
        }
        return n;
    }

    public void renderBackground(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        super.renderBackground(g.unwrap());
        layout();
        scroll = Math.min(scroll, maxScroll());
        int x = leftPos, y = topPos;
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, W, H, 256, 256);
        for (int i = 0; i < COLS * ROWS; i++) {
            int index = scroll * COLS + i;
            if (index >= shown.size()) {
                break;
            }
            Entry e = shown.get(index);
            int tx = x + GRID_X + 1 + (i % COLS) * 18, ty = y + GRID_Y + 1 + (i / COLS) * 18;
            ScreenBits.tile(g, tx, ty, ScreenBits.in(mouseX, mouseY, tx, ty, 18, 18), false);
            g.fakeItem(PieceItem.stack(e.mould(), e.colour(), 1), tx + 1, ty + 1);
        }
        if (shown.isEmpty()) {
            for (var line : font.split(Component.translatable(query.isBlank() ? "studworks.bin.empty" : "studworks.screen.no_match"), COLS * 18 - 8)) {
                g.text(font, line, x + GRID_X + 4, y + GRID_Y + 6, ScreenBits.TEXT_HINT, false);
                y += 10;
            }
            y = topPos;
        }
        ScreenBits.scroller(g, x + SCROLL_X - 1, y + SCROLL_Y + 1, SCROLL_H, scroll, maxScroll());
    }

    @Override
    protected void renderLabels(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        g.text(font, title, titleLabelX, titleLabelY, ScreenBits.TEXT, false);
        Component kept = creative() ? Component.translatable("studworks.bin.creative")
                : Component.translatable("studworks.bin.kept", keptCount, menu.plastic());
        g.text(font, kept, 28, 21, ScreenBits.TEXT, false);
        // The counts over the tiles (in front of the items).
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            Entry e = shown.get(scroll * COLS + i);
            if (e.count() < 0) {
                continue;                                       // (creative: endless, no count)
            }
            String n = ScreenBits.count(e.count());
            int tx = GRID_X + 1 + (i % COLS) * 18, ty = GRID_Y + 1 + (i / COLS) * 18;
            g.text(font, n, tx + 18 - font.width(n), ty + 10, 0xFFFFFFFF, true);
        }
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        this.renderBackground(g.unwrap(), mouseX, mouseY, partial);   // (1.20.1's Screen.render draws no background)
        super.render(g.unwrap(), mouseX, mouseY, partial);
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(mouseX, mouseY, tx, ty, 18, 18)) {
                Entry e = shown.get(scroll * COLS + i);
                g.setTooltipForNextFrame(font, List.of(PieceItem.stack(e.mould(), e.colour(), 1).getHoverName(),
                        Component.translatable("studworks.screen.part", Moulds.get(e.mould()).part()).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)),
                        Component.translatable("studworks.bin.take_hint").withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT))), java.util.Optional.empty(), mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX_, double mouseY_, int button_) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_); boolean doubleClick = false;
        if (ScreenBits.in(event.x(), event.y(), leftPos + SCROLL_X - 1, topPos + SCROLL_Y, ScreenBits.THUMB_W, SCROLL_H + 2) && maxScroll() > 0) {
            dragging = true;
            scroll = ScreenBits.dragScroll(event.y(), topPos + SCROLL_Y + 1, SCROLL_H, maxScroll());
            return true;
        }
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(event.x(), event.y(), tx, ty, 18, 18)) {
                Entry e = shown.get(scroll * COLS + i);
                button(BrickBinMenu.take(e.mould(), e.colour(), event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT));
                ScreenBits.click();
                return true;
            }
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(double mouseX_, double mouseY_, int button_, double dx, double dy) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_);
        if (dragging) {
            scroll = ScreenBits.dragScroll(event.y(), topPos + SCROLL_Y + 1, SCROLL_H, maxScroll());
            return true;
        }
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX_, double mouseY_, int button_) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_);
        dragging = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollY) { double scrollX = 0;
        if (ScreenBits.in(x, y, leftPos + GRID_X, topPos + GRID_Y, COLS * 18 + 14, ROWS * 18 + 2)) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(x, y, scrollY);
    }

    @Override
    public boolean keyPressed(int key_, int scancode_, int modifiers_) { KeyEvent event = new KeyEvent(key_, scancode_, modifiers_);
        if (search != null && search.isFocused() && event.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            return search.keyPressed(event.key(), event.scancode(), event.modifiers()) || true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }
}
