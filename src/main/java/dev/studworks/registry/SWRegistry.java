package dev.studworks.registry;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickCellBlock;
import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the mod adds so far: the brick cell, a piece item per mould, the colour on a piece, the creative tab. */
public final class SWRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Studworks.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Studworks.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Studworks.MODID);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Studworks.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Studworks.MODID);

    public static final DeferredBlock<BrickCellBlock> CELL = BLOCKS.registerBlock("brick_cell", BrickCellBlock::new,
            p -> p.mapColor(MapColor.NONE).strength(0.2f).sound(SoundType.STONE).noOcclusion().dynamicShape().noLootTable()
                    .pushReaction(PushReaction.IMMOVEABLE).isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos, box) -> false));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BrickCellBlockEntity>> CELL_ENTITY =
            BLOCK_ENTITIES.register("brick_cell", () -> new BlockEntityType<>(BrickCellBlockEntity::new, CELL.get()));

    /** A piece's colour (an index into the palette). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COLOUR = COMPONENTS.registerComponentType("colour",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** What an Instruction Book holds. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<dev.studworks.instructions.BookData>> BOOK = COMPONENTS.registerComponentType(
            "book", b -> b.persistent(dev.studworks.instructions.BookData.CODEC).networkSynchronized(dev.studworks.instructions.BookData.STREAM_CODEC.cast()));

    public static final DeferredItem<dev.studworks.instructions.InstructionBook> INSTRUCTION_BOOK = ITEMS.registerItem("instruction_book",
            p -> new dev.studworks.instructions.InstructionBook(p.stacksTo(1)));

    /** One item per mould, in the catalogue's order. */
    public static final List<DeferredItem<PieceItem>> PIECES = new ArrayList<>();

    static {
        for (int i = 0; i < Moulds.ALL.size(); i++) {
            int mould = i;
            PIECES.add(ITEMS.registerItem(Moulds.get(i).key(), p -> new PieceItem(mould, p)));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("pieces", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.studworks"))
            .icon(() -> PieceItem.stack(Moulds.byPart("3001"), 2, 1))
            .displayItems((params, out) -> {
                out.accept(INSTRUCTION_BOOK.get());
                for (int m = 0; m < Moulds.ALL.size(); m++) {
                    for (int c = 0; c < Palette.ALL.size(); c++) {
                        out.accept(PieceItem.stack(m, c, 1));
                    }
                }
            })
            .build());

    private SWRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        COMPONENTS.register(modBus);
        TABS.register(modBus);
    }
}
