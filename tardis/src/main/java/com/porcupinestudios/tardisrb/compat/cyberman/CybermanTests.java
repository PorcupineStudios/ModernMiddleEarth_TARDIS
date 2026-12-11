package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDimensions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs only with The Cyberman Mod loaded ({@code :tardis:runGameTestServer -Pcyberman}); CI runs without it. */
@PrefixGameTestTemplate(false)
public final class CybermanTests {

    private CybermanTests() {}

    /** Phase 1 done-when (docs/plans/cyberman-addon.md): their TARDIS grows our Create console room behind their door. */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 100)
    public static void theirTardisGrowsOurConsoleRoom(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        TardisSavedData.Machine machine;
        try {
            machine = TardisService.create(level, pos, UUID.randomUUID(), 0F, TardisRB.id("create_console_room"));
        } catch (Exception e) {
            throw new AssertionError("their TARDIS did not grow our room: " + e.getMessage(), e);
        }
        helper.assertTrue(machine.ready, "their TARDIS is not ready");
        ServerLevel inside = TardisDimensions.load(level.getServer(), machine);
        helper.assertTrue(inside.getBlockState(machine.origin.offset(15, 7, 15)).is(TardisBlocks.CONSOLE.get()),
                "our console is not in their interior");
        helper.assertFalse(inside.getBlockState(machine.door()).is(TardisBlocks.INTERIOR_DOOR.get()),
                "our door is still where theirs goes");
        helper.assertTrue(inside.getBlockState(machine.door()).getBlock().getDescriptionId().contains("cybermanmod"),
                "their door is not in our room: " + inside.getBlockState(machine.door()));
        helper.succeed();
    }
}
