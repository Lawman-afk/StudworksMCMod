package dev.studworks.legacy.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Vanilla's GUI sprites by name (1.20.2's sprite atlas, which the screens use) drawn from 1.20.1's own textures, which
 * hold the same pictures: the button strip of widgets.png (nine-sliced as 1.20.1's buttons are), checkbox.png and the
 * stonecutter's scroller. This branch's own (the 1.21.1 build names the sprites).
 */
public final class LegacySprites {
    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    private static final ResourceLocation CHECKBOX = new ResourceLocation("textures/gui/checkbox.png");
    private static final ResourceLocation STONECUTTER = new ResourceLocation("textures/gui/container/stonecutter.png");

    private LegacySprites() {}

    /** Draws {@code sprite} if it is one of these, and says so. */
    public static boolean draw(GuiGraphics g, ResourceLocation sprite, int x, int y, int width, int height) {
        if (!sprite.getNamespace().equals("minecraft")) {
            return false;
        }
        switch (sprite.getPath()) {
            case "widget/button" -> g.blitNineSliced(WIDGETS, x, y, width, height, 20, 4, 200, 20, 0, 66);
            case "widget/button_highlighted" -> g.blitNineSliced(WIDGETS, x, y, width, height, 20, 4, 200, 20, 0, 86);
            case "widget/button_disabled" -> g.blitNineSliced(WIDGETS, x, y, width, height, 20, 4, 200, 20, 0, 46);
            case "widget/checkbox" -> g.blit(CHECKBOX, x, y, width, height, 0, 0, 20, 20, 64, 64);
            case "widget/checkbox_highlighted" -> g.blit(CHECKBOX, x, y, width, height, 20, 0, 20, 20, 64, 64);
            case "widget/checkbox_selected" -> g.blit(CHECKBOX, x, y, width, height, 0, 20, 20, 20, 64, 64);
            case "widget/checkbox_selected_highlighted" -> g.blit(CHECKBOX, x, y, width, height, 20, 20, 20, 20, 64, 64);
            case "container/stonecutter/scroller" -> g.blit(STONECUTTER, x, y, width, height, 176, 0, 12, 15, 256, 256);
            case "container/stonecutter/scroller_disabled" -> g.blit(STONECUTTER, x, y, width, height, 188, 0, 12, 15, 256, 256);
            default -> {
                return false;
            }
        }
        return true;
    }
}
