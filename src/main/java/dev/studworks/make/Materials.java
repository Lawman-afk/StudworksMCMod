package dev.studworks.make;

import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Plastic and dye kept as amounts (DESIGN §9): what goes into a Brick Press or a Brick Bin is taken in at once, Plastic
 * as units and each dye as {@link Making#UNITS_PER_DYE} units of its colour, so hoppers can feed them without end.
 */
public final class Materials {
    /** The most of each kept, what a full meter shows (a hopper stops when it is full): 4 stacks of Plastic, 64 dyes. */
    public static final int MAX_PLASTIC = 256, MAX_DYE = 256;

    private int plastic;
    private final int[] dye = new int[DyeColor.values().length];
    private final Runnable changed;

    public Materials(Runnable changed) {
        this.changed = changed;
    }

    public int plastic() {
        return plastic;
    }

    public int dye(DyeColor d) {
        return dye[d.ordinal()];
    }

    /** Whether some of {@code stack} can be taken in. */
    public boolean accepts(ItemStack stack) {
        if (Making.isPlastic(stack)) {
            return plastic < MAX_PLASTIC;
        }
        DyeColor d = Making.dye(stack);
        return d != null && dye[d.ordinal()] + Making.UNITS_PER_DYE <= MAX_DYE;
    }

    /** Takes in as much of {@code stack} as there's room for; returns what's left. */
    public ItemStack absorb(ItemStack stack) {
        if (stack.isEmpty()) {
            return stack;
        }
        ItemStack rest = stack.copy();
        if (Making.isPlastic(rest)) {
            int n = Math.min(rest.getCount(), MAX_PLASTIC - plastic);
            plastic += n;
            rest.shrink(n);
        } else {
            DyeColor d = Making.dye(rest);
            if (d != null) {
                int n = Math.min(rest.getCount(), (MAX_DYE - dye[d.ordinal()]) / Making.UNITS_PER_DYE);
                dye[d.ordinal()] += n * Making.UNITS_PER_DYE;
                rest.shrink(n);
            }
        }
        if (rest.getCount() != stack.getCount()) {
            changed.run();
        }
        return rest;
    }

    /** How many batches of this mould and colour the materials make. */
    public int batches(int mould, int colour) {
        int n = plastic / Making.plastic(mould);
        int[] need = new int[dye.length];
        for (DyeColor d : Making.mix(colour)) {
            need[d.ordinal()]++;
        }
        for (int i = 0; i < dye.length; i++) {
            if (need[i] > 0) {
                n = Math.min(n, dye[i] / need[i]);
            }
        }
        return n;
    }

    /** Uses up the materials for {@code n} batches (call {@link #batches} first). */
    public void use(int mould, int colour, int n) {
        plastic -= Making.plastic(mould) * n;
        for (DyeColor d : Making.mix(colour)) {
            dye[d.ordinal()] -= n;
        }
        changed.run();
    }

    /** What's missing for {@code n} batches: plastic, then the dyes short, as (dye, units) pairs. */
    public String missing(int mould, int colour, int n) {
        StringBuilder sb = new StringBuilder();
        int p = Making.plastic(mould) * n - plastic;
        if (p > 0) {
            sb.append(p).append(" plastic");
        }
        int[] need = new int[dye.length];
        for (DyeColor d : Making.mix(colour)) {
            need[d.ordinal()] += n;
        }
        for (DyeColor d : DyeColor.values()) {
            int short_ = need[d.ordinal()] - dye[d.ordinal()];
            if (short_ > 0) {
                int items = (short_ + Making.UNITS_PER_DYE - 1) / Making.UNITS_PER_DYE;
                sb.append(sb.isEmpty() ? "" : ", ").append(items).append(' ').append(d.getName().replace('_', ' ')).append(" dye");
            }
        }
        return sb.toString();
    }

    /** Drops what's kept as items (Plastic, and whole dyes; part-used dye units are lost), when the block goes. */
    public void drop(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        drop(level, pos, new ItemStack(dev.studworks.registry.SWRegistry.PLASTIC.get()), plastic);
        for (DyeColor d : DyeColor.values()) {
            drop(level, pos, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(d.getName() + "_dye"))), dye[d.ordinal()] / Making.UNITS_PER_DYE);
        }
        plastic = 0;
        java.util.Arrays.fill(dye, 0);
    }

    private static void drop(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, ItemStack kind, int n) {
        while (n > 0) {
            int c = Math.min(n, kind.getMaxStackSize());
            net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), kind.copyWithCount(c));
            n -= c;
        }
    }

    public void save(ValueOutput out) {
        out.putInt("plastic", plastic);
        out.store("dye", Codec.INT.listOf(), java.util.Arrays.stream(dye).boxed().toList());
    }

    public void load(ValueInput in) {
        plastic = in.getIntOr("plastic", 0);
        List<Integer> d = in.read("dye", Codec.INT.listOf()).orElse(List.of());
        for (int i = 0; i < dye.length; i++) {
            dye[i] = i < d.size() ? d.get(i) : 0;
        }
    }

    /** For a menu's synced values: plastic, then each dye. */
    public int get(int index) {
        return index == 0 ? plastic : dye[index - 1];
    }

    public void set(int index, int value) {
        if (index == 0) {
            plastic = value;
        } else {
            dye[index - 1] = value;
        }
    }

    public static final int SYNCED = 1 + 16;
}
