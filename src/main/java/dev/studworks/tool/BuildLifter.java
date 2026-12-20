package dev.studworks.tool;

import java.util.function.Consumer;

import dev.studworks.brick.Assembly;
import dev.studworks.registry.SWRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * The Build Lifter (DESIGN §5): right-click a piece to lift it and every piece joined to it; right-click again to set
 * the build down, aimed and turned as a held piece is (R, Shift+R, V for which of its pieces joins); Shift+right-click
 * in the air puts the pieces back into the inventory. The lifted build is kept on the tool (SWRegistry.ASSEMBLY).
 */
public class BuildLifter extends Item {
    public BuildLifter(Properties properties) {
        super(properties);
    }

    /** The build held, or an empty one. */
    public static Assembly held(ItemStack stack) {
        Assembly a = stack.get(SWRegistry.ASSEMBLY.get());
        return a == null ? new Assembly(java.util.List.of()) : a;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        Assembly a = held(stack);
        if (a.isEmpty()) {
            out.accept(Component.translatable("studworks.lifter.empty").withStyle(ChatFormatting.GRAY));
        } else {
            out.accept(Component.translatable("studworks.lifter.holding", a.parts().size()).withStyle(ChatFormatting.GRAY));
            out.accept(Component.translatable("studworks.lifter.place").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return !held(stack).isEmpty();
    }
}
