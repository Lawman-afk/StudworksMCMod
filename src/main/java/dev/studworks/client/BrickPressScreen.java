package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.studworks.Studworks;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.make.BrickPressMenu;
import dev.studworks.make.Making;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

/**
 * The Brick Press's screen (DESIGN §9): the palette, a searchable grid of moulds shown in the chosen colour, and the
 * Make buttons; Plastic and dyes go in the two slots and show as what's kept.
 */
public class BrickPressScreen extends AbstractContainerScreen<BrickPressMenu> {
    static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Studworks.MODID, "textures/gui/brick_press.png");
    // Layout (mirrored from tools/gui.py).
    private static final int W = 176, H = 234;
    private static final int PALETTE_X = 7, PALETTE_Y = 38, PAL_COLS = 16, PAL_CELL = 10;
    private static final int SEARCH_X = 7, SEARCH_Y = 82, SEARCH_W = 140, SEARCH_H = 12;
    private static final int GRID_X = 7, GRID_Y = 96, COLS = 7, ROWS = 2;
    private static final int SCROLL_X = 135, SCROLL_Y = 96, SCROLL_H = 36;

    private @Nullable EditBox search;
    private String query = "";
    private int scroll;
    private List<Integer> shown = List.of();

    public BrickPressScreen(BrickPressMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelY = BrickPressMenu.INVENTORY_Y - 10;
    }

    @Override
    protected void init() {
        super.init();
        search = new EditBox(font, leftPos + SEARCH_X + 2, topPos + SEARCH_Y + 2, SEARCH_W - 4, SEARCH_H - 2, Component.translatable("studworks.screen.search"));
        search.setBordered(false);
        search.setMaxLength(40);
        search.setTextColor(ScreenBits.TEXT_LIGHT);
        search.setHint(Component.translatable("studworks.screen.search_moulds").withColor(ScreenBits.TEXT_HINT));
        search.setValue(query);
        search.setResponder(s -> {
            query = s;
            scroll = 0;
        });
        addRenderableWidget(search);
        // One button under the output: 10 pieces, or with shift as many as the output holds.
        addRenderableWidget(Button.builder(Component.literal("x10"), b -> make(minecraft != null && minecraft.hasShiftDown()
                        ? BrickPressMenu.BUTTON_MAKE_ALL : BrickPressMenu.BUTTON_MAKE))
                .bounds(leftPos + 148, topPos + 117, 24, 14).tooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable("studworks.press.make_one"))).build());
    }

    private void make(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    private void layout() {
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

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        layout();
        scroll = Math.min(scroll, maxScroll());
        int x = leftPos, y = topPos;
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, W, H, 256, 256);
        // The palette: one swatch a colour, the chosen one ringed.
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = x + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = y + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            Palette.Colour col = Palette.get(c);
            boolean chosen = c == menu.colour(), over = ScreenBits.in(mouseX, mouseY, sx, sy, PAL_CELL, PAL_CELL);
            g.fill(sx, sy, sx + PAL_CELL, sy + PAL_CELL, chosen ? 0xFFFFFFFF : over ? 0xFF303030 : 0xFF8B8B8B);
            if (col.transparent()) {
                g.fill(sx + 1, sy + 1, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xFFE8E8E8);
                g.fill(sx + 1, sy + 1, sx + 5, sy + 5, 0xFFB0B0B0);
                g.fill(sx + 5, sy + 5, sx + PAL_CELL - 1, sy + PAL_CELL - 1, 0xFFB0B0B0);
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

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title, titleLabelX, titleLabelY, ScreenBits.TEXT, false);
        // What's kept: Plastic, and the dyes as a row of swatches (dim when none).
        g.text(font, Component.translatable("studworks.screen.plastic", menu.plastic()), 46, 17, ScreenBits.TEXT, false);
        int dx = 46;
        for (DyeColor d : DyeColor.values()) {
            int have = menu.dye(d);
            int rgb = d.getTextureDiffuseColor();
            g.fill(dx, 28, dx + 6, 34, have > 0 ? 0xFF000000 | rgb : 0x60000000 | rgb);
            dx += 7;
        }
        // The chosen piece and what a batch takes.
        int m = menu.mould(), c = menu.colour();
        StringBuilder dyes = new StringBuilder();
        for (DyeColor d : Making.mix(c)) {
            dyes.append(dyes.isEmpty() ? "" : ", ").append(Component.translatable("color.minecraft." + d.getName()).getString());
        }
        Component cost = Component.translatable("studworks.press.cost", Making.plastic(m), dyes.toString());
        g.text(font, PieceItem.stack(m, c, 1).getHoverName(), 8, 134, ScreenBits.TEXT, false);
        g.text(font, cost, 8, 143, ScreenBits.TEXT_HINT, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractRenderState(g, mouseX, mouseY, partial);
        // Tooltips: a mould's name and number; a dye's count.
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(mouseX, mouseY, tx, ty, 18, 18)) {
                int m = shown.get(scroll * COLS + i);
                g.setTooltipForNextFrame(font, List.of(PieceItem.stack(m, menu.colour(), 1).getHoverName(),
                        Component.translatable("studworks.screen.part", Moulds.get(m).part()).withColor(ScreenBits.TEXT_HINT)), java.util.Optional.empty(), mouseX, mouseY);
            }
        }
        int dx = leftPos + 46;
        for (DyeColor d : DyeColor.values()) {
            if (ScreenBits.in(mouseX, mouseY, dx, topPos + 28, 7, 6)) {
                g.setTooltipForNextFrame(font, Component.translatable("studworks.press.dye_kept", Component.translatable("color.minecraft." + d.getName()),
                        menu.dye(d)), mouseX, mouseY);
            }
            dx += 7;
        }
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = leftPos + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = topPos + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            if (ScreenBits.in(mouseX, mouseY, sx, sy, PAL_CELL, PAL_CELL)) {
                g.setTooltipForNextFrame(font, Component.translatable("colour.studworks." + Palette.get(c).key()), mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int c = 0; c < Palette.ALL.size(); c++) {
            int sx = leftPos + PALETTE_X + 1 + (c % PAL_COLS) * PAL_CELL, sy = topPos + PALETTE_Y + 1 + (c / PAL_COLS) * PAL_CELL;
            if (ScreenBits.in(mx, my, sx, sy, PAL_CELL, PAL_CELL)) {
                make(BrickPressMenu.BUTTON_COLOUR + c);
                ScreenBits.click();
                return true;
            }
        }
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < shown.size(); i++) {
            int tx = leftPos + GRID_X + 1 + (i % COLS) * 18, ty = topPos + GRID_Y + 1 + (i / COLS) * 18;
            if (ScreenBits.in(mx, my, tx, ty, 18, 18)) {
                make(BrickPressMenu.BUTTON_MOULD + shown.get(scroll * COLS + i));
                ScreenBits.click();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (ScreenBits.in(x, y, leftPos + GRID_X, topPos + GRID_Y, COLS * 18 + 14, ROWS * 18 + 2)) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (search != null && search.isFocused() && event.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            return search.keyPressed(event) || true;
        }
        return super.keyPressed(event);
    }
}
