package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDimensions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriorDefinition;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriors;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs only with The Cyberman Mod loaded ({@code :tardis:runGameTestServer -Pcyberman}); CI runs without it. */
@PrefixGameTestTemplate(false)
public final class CybermanTests {

    private CybermanTests() {}

    /**
     * Phase 1 done-when (docs/plans/cyberman-addon.md): their TARDIS grows each of our console rooms (every
     * {@code tardis_rb:} entry in their interior registry), with our console in it and their door in our doorway.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void theirTardisGrowsOurConsoleRooms(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<ResourceLocation> ours = new ArrayList<>();
        level.registryAccess().registryOrThrow(TardisInteriors.REGISTRY).keySet().stream()
                .filter(id -> id.getNamespace().equals(TardisRB.MOD_ID)).sorted().forEach(ours::add);
        helper.assertTrue(ours.size() >= 3, "only " + ours + " of our rooms are in their interior registry");
        int x = 0;
        for (ResourceLocation id : ours) {
            BlockPos pos = helper.absolutePos(new BlockPos(x, 2, 1));
            x += 2;
            level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
            TardisSavedData.Machine machine;
            try {
                machine = TardisService.create(level, pos, UUID.randomUUID(), 0F, id);
            } catch (Exception e) {
                throw new AssertionError("their TARDIS did not grow " + id + ": " + e.getMessage(), e);
            }
            helper.assertTrue(machine.ready, id + ": their TARDIS is not ready");
            ServerLevel inside = TardisDimensions.load(level.getServer(), machine);
            TardisInteriorDefinition def = TardisInteriors.resolve(level.registryAccess(), id);
            StructureTemplate room = level.getStructureManager().get(def.template().location()).orElseThrow();
            BlockPos console = room.filterBlocks(machine.origin,
                    new StructurePlaceSettings().setRotation(def.template().rotation()), TardisBlocks.CONSOLE.get())
                    .getFirst().pos();
            helper.assertTrue(inside.getBlockState(console).is(TardisBlocks.CONSOLE.get()),
                    id + ": our console is not in their interior");
            helper.assertTrue(BuiltInRegistries.BLOCK.getKey(inside.getBlockState(machine.door()).getBlock()).getNamespace()
                    .equals("cybermanmod"), id + ": their door is not in our doorway: " + inside.getBlockState(machine.door()));
        }
        helper.succeed();
    }

}
