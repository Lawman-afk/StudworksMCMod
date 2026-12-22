package dev.studworks.gametest;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A dedicated server with the mod in (1.21.1's test server needs a test to start): a brick placed and found there. */
@GameTestHolder(Studworks.MODID)
@PrefixGameTestTemplate(false)
public final class ServerTest {
    @GameTest(template = "gametest/empty")
    public static void brick(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        Piece piece = new Piece(Moulds.byPart("3001"), 2, 40, 0, 40, 0, 0, 0, 1, Piece.DEFAULT_SCALE);
        helper.assertTrue(BrickWorld.place(helper.getLevel(), new BrickWorld.Placed(at, piece)), "a brick goes in on a dedicated server");
        helper.assertTrue(BrickWorld.piecesIn(helper.getLevel(), at).size() == 1, "and is there");
        helper.succeed();
    }

    private ServerTest() {}
}
