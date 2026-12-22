package dev.studworks.client;

import java.util.Locale;

import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import net.minecraft.client.Minecraft;
import dev.studworks.port.GuiGraphicsExtractor;
import dev.studworks.port.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** What the Brick Press's and Brick Bin's screens share: tiles, the scroller, searching, the click. */
final class ScreenBits {
    /** Minecraft's container text colours. */
    static final int TEXT = 0xFF404040, TEXT_LIGHT = 0xFFE0E0E0, TEXT_HINT = 0xFF8A8A8A;
    static final ResourceLocation SCROLLER = ResourceLocation.withDefaultNamespace("container/stonecutter/scroller");
    static final ResourceLocation SCROLLER_OFF = ResourceLocation.withDefaultNamespace("container/stonecutter/scroller_disabled");
    static final int THUMB_W = 12, THUMB_H = 15;

    private ScreenBits() {}

    /** A raised tile (as a button's face, in the container's greys), pressed in when chosen. */
    static void tile(GuiGraphicsExtractor g, int x, int y, boolean over, boolean chosen) {
        int face = chosen ? 0xFF7A9A6A : over ? 0xFFA8B4C8 : 0xFFA0A0A0;
        int light = chosen ? 0xFF4A5A40 : 0xFFE0E0E0, dark = chosen ? 0xFFC8E0B8 : 0xFF5A5A5A;
        g.fill(x, y, x + 18, y + 18, face);
        g.fill(x, y, x + 17, y + 1, light);
        g.fill(x, y, x + 1, y + 17, light);
        g.fill(x, y + 17, x + 18, y + 18, dark);
        g.fill(x + 17, y, x + 18, y + 18, dark);
    }

    /** The stonecutter's scroller in a track of {@code trackH} (its frame's inside), at {@code scroll} of {@code max}. */
    static void scroller(GuiGraphicsExtractor g, int x, int y, int trackH, int scroll, int max) {
        int ty = y + (max == 0 ? 0 : scroll * (trackH - THUMB_H) / max);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, max == 0 ? SCROLLER_OFF : SCROLLER, x, ty, THUMB_W, THUMB_H);
    }

    /** The scroll a dragged thumb gives, its middle following the mouse along the track. */
    static int dragScroll(double mouseY, int trackTop, int trackH, int max) {
        double f = (mouseY - trackTop - THUMB_H / 2.0) / (trackH - THUMB_H);
        return (int) Math.round(Math.max(0, Math.min(1, f)) * max);
    }

    /** Whether a mould matches a search: its part number, or its name ("2x4 brick"). */
    static boolean matches(int mould, String query) {
        if (query.isBlank()) {
            return true;
        }
        String q = query.toLowerCase(Locale.ROOT).strip();
        Mould m = Moulds.get(mould);
        String name = Component.translatable("mould.studworks." + m.key()).getString().toLowerCase(Locale.ROOT);
        return m.part().toLowerCase(Locale.ROOT).startsWith(q) || name.contains(q);
    }

    static boolean matches(int mould, int colour, String query) {
        return matches(mould, query) || matchesColour(colour, query);
    }

    /** Whether a colour's name matches a search. */
    static boolean matchesColour(int colour, String query) {
        String c = Component.translatable("colour.studworks." + Palette.get(colour).key()).getString().toLowerCase(Locale.ROOT);
        return !query.isBlank() && c.contains(query.toLowerCase(Locale.ROOT).strip());
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    /** A count in a tile's corner: 999, then 1.2k. */
    static String count(int n) {
        return n < 1000 ? Integer.toString(n) : n < 10_000 ? String.format(Locale.ROOT, "%.1fk", n / 1000.0) : (n / 1000) + "k";
    }
}
