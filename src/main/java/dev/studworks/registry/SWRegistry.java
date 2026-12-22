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
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Studworks.MODID);

    /** Plastic, the pieces' one material (DESIGN §9). */
    public static final DeferredItem<net.minecraft.world.item.Item> PLASTIC = ITEMS.registerSimpleItem("plastic");

    public static final DeferredBlock<dev.studworks.make.MakerBlock> PRESS = BLOCKS.registerBlock("brick_press",
            p -> new dev.studworks.make.MakerBlock(p, dev.studworks.make.BrickPressBlockEntity::new),
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6.0f).requiresCorrectToolForDrops().sound(SoundType.METAL));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> PRESS_ITEM = ITEMS.registerSimpleBlockItem(PRESS);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.studworks.make.BrickPressBlockEntity>> PRESS_ENTITY =
            BLOCK_ENTITIES.register("brick_press", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(dev.studworks.make.BrickPressBlockEntity::new, PRESS.get()).build(null));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<dev.studworks.make.BrickPressMenu>> PRESS_MENU =
            MENUS.register("brick_press", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(dev.studworks.make.BrickPressMenu::client));

    public static final DeferredBlock<dev.studworks.make.MakerBlock> BIN = BLOCKS.registerBlock("brick_bin",
            p -> new dev.studworks.make.MakerBlock(p, dev.studworks.make.BrickBinBlockEntity::new),
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(2.0f, 6.0f).sound(SoundType.WOOD));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BIN_ITEM = ITEMS.registerSimpleBlockItem(BIN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.studworks.make.BrickBinBlockEntity>> BIN_ENTITY =
            BLOCK_ENTITIES.register("brick_bin", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(dev.studworks.make.BrickBinBlockEntity::new, BIN.get()).build(null));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<dev.studworks.make.BrickBinMenu>> BIN_MENU =
            MENUS.register("brick_bin", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(dev.studworks.make.BrickBinMenu::client));

    public static final DeferredBlock<BrickCellBlock> CELL = BLOCKS.registerBlock("brick_cell", BrickCellBlock::new,
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.2f).sound(SoundType.STONE).noOcclusion().dynamicShape().noLootTable()
                    .pushReaction(PushReaction.BLOCK).isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BrickCellBlockEntity>> CELL_ENTITY =
            BLOCK_ENTITIES.register("brick_cell", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(BrickCellBlockEntity::new, CELL.get()).build(null));

    /** A piece's colour (an index into the palette). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COLOUR = COMPONENTS.registerComponentType("colour",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** What an Instruction Book holds. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<dev.studworks.instructions.BookData>> BOOK = COMPONENTS.registerComponentType(
            "book", b -> b.persistent(dev.studworks.instructions.BookData.CODEC).networkSynchronized(dev.studworks.instructions.BookData.STREAM_CODEC.cast()));

    /** A Build Lifter's lifted build: its id in the world's LiftedBuilds and its count. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<dev.studworks.tool.LiftRef>> LIFTED = COMPONENTS.registerComponentType(
            "lifted", b -> b.persistent(dev.studworks.tool.LiftRef.CODEC).networkSynchronized(dev.studworks.tool.LiftRef.STREAM_CODEC.cast()));

    public static final DeferredItem<dev.studworks.tool.BuildLifter> BUILD_LIFTER = ITEMS.registerItem("build_lifter",
            p -> new dev.studworks.tool.BuildLifter(p.stacksTo(1)));
    /** The creative Build Copier: copies a build and sets down as many copies as wanted (creative only, not crafted). */
    public static final DeferredItem<dev.studworks.tool.BuildLifter> BUILD_COPIER = ITEMS.registerItem("build_copier",
            p -> new dev.studworks.tool.BuildLifter(p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC), true));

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
            .withSearchBar()                                     // (the pieces' own search: they stay out of the main one)
            .displayItems((params, out) -> {
                out.accept(INSTRUCTION_BOOK.get());
                out.accept(BUILD_LIFTER.get());
                out.accept(BUILD_COPIER.get());
                out.accept(PRESS_ITEM.get());
                out.accept(BIN_ITEM.get());
                out.accept(PLASTIC.get());
                // Every piece in every colour, in this tab only: not in the main search (it would bury everything else).
                for (int m = 0; m < Moulds.ALL.size(); m++) {
                    for (int c = 0; c < Palette.ALL.size(); c++) {
                        out.accept(PieceItem.stack(m, c, 1), CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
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
        MENUS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(dev.studworks.port.transfer.Capabilities.Item.BLOCK, PRESS_ENTITY.get(),
                    dev.studworks.make.BrickPressBlockEntity::itemsFor);
            event.registerBlockEntity(dev.studworks.port.transfer.Capabilities.Item.BLOCK, BIN_ENTITY.get(),
                    dev.studworks.make.BrickBinBlockEntity::itemsFor);
        });
    }
}
