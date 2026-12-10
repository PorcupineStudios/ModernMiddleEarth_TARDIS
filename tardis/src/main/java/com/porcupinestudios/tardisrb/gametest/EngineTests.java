package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.engine.Engine;
import com.porcupinestudios.tardisrb.engine.EnginePortBlock;
import com.porcupinestudios.tardisrb.interior.Interiors;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The TARDIS engine and its ports (docs/plans/engine-room-and-rooms.md). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EngineTests {
    private EngineTests() {}

    /**
     * Phase 1 done-when: the Create room builds with the engine under the console (firebox on the pit floor, drum
     * above it) and its five ports, one of each kind, and each port finds the engine. Built 80 blocks above the test.
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theCreateRoomHasTheEngineAndFivePortsThatFindIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructureTemplate room = level.getServer().getStructureManager()
                .get(TardisRB.id("interior/console_room_create")).orElseThrow();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        Interiors.build(level, origin, room);
        helper.assertTrue(level.getBlockState(origin).is(TardisBlocks.CONSOLE.get()),
                "the room's console isn't on the origin (its corner comes from the template's console)");
        BlockPos engine = origin.offset(0, -5, 0);
        helper.assertTrue(level.getBlockState(engine).is(TardisBlocks.ENGINE.get()), "no firebox on the pit floor");
        helper.assertTrue(level.getBlockState(origin.offset(0, -3, 0)).is(TardisBlocks.ENGINE_TOP.get()),
                "no drum over the firebox");
        List<EnginePortBlock.Kind> kinds = new ArrayList<>();
        BlockPos corner = origin.offset(Interiors.offset(room));
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(room.getSize()).offset(-1, -1, -1))) {
            if (level.getBlockState(p).getBlock() instanceof EnginePortBlock port) {
                kinds.add(port.kind());
                Optional<BlockPos> found = Engine.find(level, p);
                helper.assertTrue(found.isPresent() && found.get().equals(engine),
                        port.kind() + " port at " + p.subtract(origin) + " finds " + found);
            }
        }
        for (EnginePortBlock.Kind k : EnginePortBlock.Kind.values()) {
            helper.assertTrue(kinds.stream().filter(k::equals).count() == 1, "ports: " + kinds);
        }
        helper.succeed();
    }
}
