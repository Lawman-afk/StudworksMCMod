package dev.studworks.tool;

import java.util.function.Consumer;

import dev.studworks.brick.Assembly;
import dev.studworks.registry.SWRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;


/**
 * The Build Lifter (DESIGN §5): right-click a piece to lift it and every piece joined to it; right-click again to set
 * the build down, aimed and turned as a held piece is (R, Shift+R, V for which of its pieces joins); Shift+right-click
 * in the air puts the pieces back into the inventory. The lifted build is kept with the world (LiftedBuilds), the tool holding its id (SWRegistry.LIFTED).
 */
public class BuildLifter extends Item {
    /** The creative copier: lifting copies the build (the original stays), setting down keeps it, Shift clears it. */
    private final boolean copier;

    public BuildLifter(Properties properties) {
        this(properties, false);
    }

    public BuildLifter(Properties properties, boolean copier) {
        super(properties);
        this.copier = copier;
    }

    public boolean copier() {
        return copier;
    }

    /** Whether a stack is the creative Build Copier. */
    public static boolean isCopier(ItemStack stack) {
        return ((Object) stack.getItem()) instanceof BuildLifter l && l.copier;
    }

    /** What the tool holds (its build's id and count), or null if empty. */
    public static @org.jspecify.annotations.Nullable LiftRef ref(ItemStack stack) {
        return dev.studworks.legacy.component.Comps.get(stack, SWRegistry.LIFTED.get());
    }

    /** The build held (server side), or null. */
    public static @org.jspecify.annotations.Nullable Assembly build(net.minecraft.server.MinecraftServer server, ItemStack stack) {
        LiftRef r = ref(stack);
        return r == null ? null : dev.studworks.brick.LiftedBuilds.of(server).get(r.id());
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level context_level, java.util.List<net.minecraft.network.chat.Component> out_list, net.minecraft.world.item.TooltipFlag flag) { dev.studworks.legacy.TooltipContext context = dev.studworks.legacy.TooltipContext.of(context_level); java.util.function.Consumer<net.minecraft.network.chat.Component> out = out_list::add;
        LiftRef a = ref(stack);
        if (a == null) {
            out.accept(Component.translatable(copier ? "studworks.copier.empty" : "studworks.lifter.empty").withStyle(ChatFormatting.GRAY));
        } else {
            out.accept(Component.translatable("studworks.lifter.holding", a.count()).withStyle(ChatFormatting.GRAY));
            out.accept(Component.translatable(copier ? "studworks.copier.place" : "studworks.lifter.place").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return ref(stack) != null;
    }
}
