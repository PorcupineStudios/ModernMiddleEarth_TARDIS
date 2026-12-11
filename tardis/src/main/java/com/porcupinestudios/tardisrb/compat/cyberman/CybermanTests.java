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
import java.util.Optional;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.sapphic.zetaverse.cybus.mod.api.flight.TardisFlightEvents;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisFlightProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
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


    /**
     * Phases 2 and 3 done-when: their TARDIS with our room gets one of our records (found from our console), and our
     * take-off lever sets their destination and starts their checklist, which our controls then work through.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void ourConsoleStartsTheirFlight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer pilot = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "cyber_pilot"));
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        TardisSavedData.Machine m;
        try {
            m = TardisService.create(level, pos, pilot.getUUID(), 0F, TardisRB.id("create_console_room"));
        } catch (Exception e) {
            throw new AssertionError("their TARDIS did not grow our room: " + e.getMessage(), e);
        }
        ServerLevel inside = TardisDimensions.load(level.getServer(), m);
        BlockPos consolePos = m.origin.offset(15, 7, 15);
        TardisRecord record = Interiors.at(inside, consolePos).orElseThrow(
                () -> new AssertionError("no record of ours for their TARDIS"));
        helper.assertTrue(CybermanLink.machine(level.getServer(), record).map(x -> x.id.equals(m.id)).orElse(false),
                "the record is not linked to their machine");
        helper.assertTrue(record.location().map(g -> g.pos().equals(m.exterior)).orElse(false),
                "the record doesn't stand where their box does: " + record.location() + " vs " + m.exterior);
        ConsoleBlockEntity console = (ConsoleBlockEntity) inside.getBlockEntity(consolePos);
        helper.assertTrue(console != null, "no console block entity");
        console.setHandbrake(false);
        CybermanConsole.use(level.getServer(), record, console, TardisRB.id("demat_lever"), "jump", Optional.of(pilot));
        helper.assertTrue(m.procedure.active && m.procedure.preparing, "their checklist did not start");
        helper.assertTrue(m.selectedPos != null && m.selectedPos.getX() == m.exterior.getX()
                && m.selectedPos.getZ() == m.exterior.getZ(), "their destination is not our course: " + m.selectedPos);
        TardisFlightEvents.Definition def = TardisFlightProcedure.definition(inside, m, m.procedure.event);
        int guard = 0;
        while (m.procedure.preparing && !m.procedure.pending(def).isEmpty() && guard++ < 10) {
            ResourceLocation role = m.procedure.pending(def).getFirst();
            ResourceLocation ours = role.getPath().equals("flight_throttle_lever") ? TardisRB.id("demat_lever")
                    : CybermanConsole.ourControl(role).orElseThrow(() -> new AssertionError("no control of ours is " + role));
            String action = ours.getPath().equals("demat_lever") ? "jump" : "none";
            CybermanConsole.use(level.getServer(), record, console, ours, action, Optional.of(pilot));
        }
        helper.assertFalse(m.procedure.preparing, "the checklist did not finish: " + m.procedure.pending(def)
                + " after " + guard + " presses");
        helper.assertTrue(m.procedure.active && m.travelling(), "their TARDIS did not take off (active="
                + m.procedure.active + ", phase=" + m.phase + ")");
        helper.succeed();
    }
}
