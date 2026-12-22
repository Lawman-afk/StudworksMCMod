package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.make.BrickPressMenu;
import dev.studworks.make.Making;
import dev.studworks.make.Materials;
import dev.studworks.port.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import dev.studworks.port.input.KeyEvent;
import dev.studworks.port.input.MouseButtonEvent;
import dev.studworks.port.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

/**
 * The Brick Press's screen (DESIGN §9; after the user's look, 2026-12-20): one input slot for Plastic and dyes, a meter
 * for Plastic and one for each dye showing how full it is (the chosen colour's meters marked), the palette, a
 * searchable grid of moulds in the chosen colour with a scroll bar to drag, the output, and "x10" (what a batch takes
 * is in its tooltip).
 */
public class BrickPressScreen extends AbstractContainerScreen<BrickPressMenu> {
    @Override
    protected void renderBg(net.minecraft.client.gui.GuiGraphics gg_, float partial_, int mouseX_, int mouseY_) {}

    static final ResourceLocation TEXTURE = new ResourceLocation(Studworks.MODID, "textures/gui/brick_press.png");
    // Layout (mirrored from tools/gui.py).
    private static final int W = 176, H = 232;
    private static final int PLASTIC_X = 28, METER_Y = 16, METER_H = 34, DYES_X = 41, DYE_W = 7, DYE_STEP = 8;
    private static final int PALETTE_X = 7, PALETTE_Y = 53, PAL_COLS = 16, PAL_CELL = 9;
    private static final int SEARCH_X = 7, SEARCH_Y = 94, SEARCH_W = 140, SEARCH_H = 12;
    private static final int GRID_X = 7, GRID_Y = 108, COLS = 7, ROWS = 2;
    private static final int SCROLL_X = 135, SCROLL_Y = 108, SCROLL_H = 36;
    /** The plastic meter's colour (Plastic's own off-white) and its darker foot. */
    private static final int PLASTIC_FILL = 0xFFE8E4D6, PLASTIC_DARK = 0xFFB9B5A9;

    private @Nullable EditBox search;
    private @Nullable Button makeButton;
    private String query = "";
    private int scroll;
    private boolean dragging;
    private List<Integer> shown = List.of();

    public BrickPressScreen(BrickPressMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = W;
        this.imageHeight = H;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        search = new EditBox(font, leftPos + SEARCH_X + 2, topPos + SEARCH_Y + 2, SEARCH_W - 4, SEARCH_H - 2, Component.translatable("studworks.screen.search"));
        search.setBordered(false);
        search.setMaxLength(40);
        search.setTextColor(ScreenBits.TEXT_LIGHT);
        search.setHint(Component.translatable("studworks.screen.search_moulds").withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)));
        search.setValue(query);
        search.setResponder(s -> {
            query = s;
            scroll = 0;
        });
        addRenderableWidget(search);
        // Under the output: 10 pieces, or with shift as many as the output holds.
        makeButton = addRenderableWidget(Button.builder(Component.literal("x10"), b -> button(minecraft != null && net.minecraft.client.gui.screens.Screen.hasShiftDown()
                ? BrickPressMenu.BUTTON_MAKE_ALL : BrickPressMenu.BUTTON_MAKE)).bounds(leftPos + 148, topPos + 129, 24, 14).build());
    }

    private void button(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private @org.jspecify.annotations.Nullable String laidOut;

    private void layout() {
        if (query.equals(laidOut)) {
            return;
        }
        laidOut = query;
        List<Integer> out = new ArrayList<>();
        for (int m = 0; m < Moulds.ALL.size(); m++) {
            if (ScreenBits.matches(m, query)) {
                out.add(m);
            }
        }
        shown = out;
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + COLS - 1) / COLS - ROWS);
    }

    /** The make button's tooltip: the chosen piece, and what a batch of 10 takes. */
    private Tooltip makeTooltip() {
        int m = menu.mould(), c = menu.colour();
        StringBuilder dyes = new StringBuilder();
        for (DyeColor d : Making.mix(c)) {
            dyes.append(dyes.isEmpty() ? "" : ", ").append(Component.translatable("color.minecraft." + d.getName()).getString());
        }
        return Tooltip.create(PieceItem.stack(m, c, 1).getHoverName().copy().append("\n")
                .append(Component.translatable("studworks.press.batch", Making.plastic(m), dyes.toString()).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)))
                .append("\n").append(Component.translatable("studworks.press.make_one").withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT))));
    }

    public void renderBackground(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        super.renderBackground(g.unwrap());
        layout();
        scroll = Math.min(scroll, maxScroll());
        if (makeButton != null) {
            makeButton.setTooltip(makeTooltip());
        }
        int x = leftPos, y = topPos;
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, W, H, 256, 256);
        // The meters: Plastic, then each dye, filled from the bottom; the chosen piece's ones marked underneath.
        List<DyeColor> mix = Making.mix(menu.colour());
        meter(g, x + PLASTIC_X, y + METER_Y, 10, menu.plastic(), Materials.MAX_PLASTIC, PLASTIC_FILL, PLASTIC_DARK, true);
        for (DyeColor d : DyeColor.values()) {
            int mx = x + DYES_X + d.ordinal() * DYE_STEP;
            float[] dye = d.getTextureDiffuseColors();
            int rgb = (int) (dye[0] * 255) << 16 | (int) (dye[1] * 255) << 8 | (int) (dye[2] * 255);
            meter(g, mx, y + METER_Y, DYE_W, menu.dye(d), Materials.MAX_DYE, 0xFF000000 | rgb, shade(rgb, 0.7), mix.contains(d));
        }
        // The palette: one swatch a colour, the chosen one ringed white.
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = x + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = y + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            Palette.Colour col = Palette.get(c);
            boolean chosen = c == menu.colour(), over = ScreenBits.in(mouseX, mouseY, sx, sy, PAL_CELL, PAL_CELL);
            g.fill(sx, sy, sx + PAL_CELL, sy + PAL_CELL, chosen ? 0xFFFFFFFF : over ? 0xFF303030 : 0xFF8B8B8B);
            if (col.transparent()) {
                g.fill(sx + 1, sy + 1, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xFFE8E8E8);
                g.fill(sx + 1, sy + 1, sx + 4, sy + 4, 0xFFB0B0B0);
                g.fill(sx + 4, sy + 4, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xFFB0B0B0);
                g.fill(sx + 1, sy + 1, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xA0000000 | col.rgb());
            } else {
                g.fill(sx + 1, sy + 1, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xFF000000 | col.rgb());
            }
        }
        // The moulds, in the chosen colour.
        for (int i = 0; i < COLS * ROWS; i++) {
            int index = scroll * COLS + i;
            if (index >= shown.size()) {
                break;
            }
            int m = shown.get(index);
            int tx = x + GRID_X + 1 + (i % COLS) * 18, ty = y + GRID_Y + 1 + (i / COLS) * 18;
            ScreenBits.tile(g, tx, ty, ScreenBits.in(mouseX, mouseY, tx, ty, 18, 18), m == menu.mould());
            g.fakeItem(PieceItem.stack(m, menu.colour(), 1), tx + 1, ty + 1);
        }
        if (shown.isEmpty()) {
            g.text(font, Component.translatable("studworks.screen.no_match"), x + GRID_X + 4, y + GRID_Y + 6, ScreenBits.TEXT_HINT, false);
        }
        ScreenBits.scroller(g, x + SCROLL_X - 1, y + SCROLL_Y + 1, SCROLL_H, scroll, maxScroll());
    }

    /**
     * A meter in its frame ({@code w} wide, the frame's inside 32 high): filled from the bottom as far as {@code amount}
     * of {@code max}, with a lighter top edge; a small mark under it when the chosen piece takes from it.
     */
    private static void meter(GuiGraphicsExtractor g, int fx, int fy, int w, int amount, int max, int fill, int dark, boolean marked) {
        int inner = METER_H - 2, h = (int) Math.ceil(inner * Math.min(1.0, amount / (double) max));
        int x0 = fx + 1, x1 = fx + w - 1, bottom = fy + 1 + inner;
        if (h > 0) {
            g.fill(x0, bottom - h, x1, bottom, fill);
            g.fill(x1 - 1, bottom - h, x1, bottom, dark);                   // its shaded right edge
            g.fill(x0, bottom - h, x1, bottom - h + 1, shade(fill & 0xFFFFFF, 1.25));
        }
        if (marked) {
            g.fill(fx + w / 2 - 1, fy + METER_H, fx + w / 2 + 1, fy + METER_H + 2, 0xFF404040);
        }
    }

    private static int shade(int rgb, double k) {
        int r = (int) Math.min(255, ((rgb >> 16) & 0xFF) * k), gr = (int) Math.min(255, ((rgb >> 8) & 0xFF) * k), b = (int) Math.min(255, (rgb & 0xFF) * k);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    @Override
    protected void renderLabels(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        g.text(font, title, titleLabelX, titleLabelY, ScreenBits.TEXT, false);
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics gg_, int mouseX, int mouseY, float partial) { GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg_);
        this.renderBackground(g.unwrap(), mouseX, mouseY, partial);   // (1.20.1's Screen.render draws no background)
        super.render(g.unwrap(), mouseX, mouseY, partial);
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(mouseX, mouseY, tx, ty, 18, 18)) {
                int m = shown.get(scroll * COLS + i);
                g.setTooltipForNextFrame(font, List.of(PieceItem.stack(m, menu.colour(), 1).getHoverName(),
                        Component.translatable("studworks.screen.part", Moulds.get(m).part()).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT))), Optional.empty(), mouseX, mouseY);
            }
        }
        if (ScreenBits.in(mouseX, mouseY, leftPos + PLASTIC_X, topPos + METER_Y, 10, METER_H)) {
            g.setTooltipForNextFrame(font, List.of(Component.translatable("item.studworks.plastic"),
                    Component.translatable("studworks.press.meter", menu.plastic(), Materials.MAX_PLASTIC).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)),
                    Component.translatable("studworks.press.meter_batches", menu.plastic() / Making.plastic(menu.mould())).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT))),
                    Optional.empty(), mouseX, mouseY);
        }
        for (DyeColor d : DyeColor.values()) {
            int mx = leftPos + DYES_X + d.ordinal() * DYE_STEP;
            if (ScreenBits.in(mouseX, mouseY, mx, topPos + METER_Y, DYE_STEP, METER_H)) {
                g.setTooltipForNextFrame(font, List.of(Component.translatable("studworks.press.dye", Component.translatable("color.minecraft." + d.getName())),
                        Component.translatable("studworks.press.meter", menu.dye(d), Materials.MAX_DYE).withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT)),
                        Component.translatable("studworks.press.meter_units").withStyle(s_ -> s_.withColor(ScreenBits.TEXT_HINT))), Optional.empty(), mouseX, mouseY);
            }
        }
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = leftPos + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = topPos + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            if (ScreenBits.in(mouseX, mouseY, sx, sy, PAL_CELL, PAL_CELL)) {
                g.setTooltipForNextFrame(font, Component.translatable("colour.studworks." + Palette.get(c).key()), mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX_, double mouseY_, int button_) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_); boolean doubleClick = false;
        double mx = event.x(), my = event.y();
        if (ScreenBits.in(mx, my, leftPos + SCROLL_X - 1, topPos + SCROLL_Y, ScreenBits.THUMB_W, SCROLL_H + 2) && maxScroll() > 0) {
            dragging = true;
            dragTo(my);
            return true;
        }
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = leftPos + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = topPos + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            if (ScreenBits.in(mx, my, sx, sy, PAL_CELL, PAL_CELL)) {
                button(BrickPressMenu.BUTTON_COLOUR + c);
                ScreenBits.click();
                return true;
            }
        }
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(mx, my, tx, ty, 18, 18)) {
                button(BrickPressMenu.BUTTON_MOULD + shown.get(scroll * COLS + i));
                ScreenBits.click();
                return true;
            }
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(double mouseX_, double mouseY_, int button_, double dx, double dy) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_);
        if (dragging) {
            dragTo(event.y());
            return true;
        }
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX_, double mouseY_, int button_) { MouseButtonEvent event = new MouseButtonEvent(mouseX_, mouseY_, button_);
        dragging = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    private void dragTo(double mouseY) {
        scroll = ScreenBits.dragScroll(mouseY, topPos + SCROLL_Y + 1, SCROLL_H, maxScroll());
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
