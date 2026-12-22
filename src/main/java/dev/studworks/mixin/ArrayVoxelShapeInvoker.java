package dev.studworks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;

/** Makes a shape from its grid and edges at once (a cell's many boxes; the constructor is closed on some versions). */
@Mixin(ArrayVoxelShape.class)
public interface ArrayVoxelShapeInvoker {
    @Invoker("<init>")
    static ArrayVoxelShape studworks$of(DiscreteVoxelShape shape, double[] xs, double[] ys, double[] zs) {
        throw new AssertionError();
    }
}
