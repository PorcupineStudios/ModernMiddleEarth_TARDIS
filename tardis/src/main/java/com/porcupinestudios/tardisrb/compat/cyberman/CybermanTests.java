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
import com.porcupinestudios.tardisrb.gametest.TimeTravelTests;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisMaterialisation;
import java.util.OptionalLong;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The addon's own GameTests (The Cyberman Mod is required, so every run and CI has them). */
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
        // Kayla 2026-12-11: they weren't in the list a new TARDIS offers (their picker shows only cybermanmod:default)
        List<ResourceLocation> offered = com.sapphic.zetaverse.cybus.mod.tardis.TardisArchitecture
                .rooms(level.registryAccess(), true).stream().map(c -> c.id()).toList();
        helper.assertTrue(offered.containsAll(ours), "a new TARDIS's interior list doesn't offer our rooms: "
                + offered);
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
    /**
     * Our steampunk exterior (Kayla 2026-12-17) is one of theirs: in their exterior registry, worn by their box, and its
     * model's geometry is found by the server (hitboxes, the door's leaves), with the door the same size inside and out
     * so the view through it isn't scaled.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void ourSteampunkExteriorIsOneOfTheirs(GameTestHelper helper) throws Exception {
        ServerLevel level = helper.getLevel();
        ResourceLocation id = TardisRB.id("steampunk");
        var def = level.registryAccess().registryOrThrow(TardisExteriorContent.EXTERIORS).getOptional(id)
                .orElseThrow(() -> new AssertionError("steampunk isn't in their exterior registry"));
        var body = com.sapphic.zetaverse.cybus.mod.tardis.DoorGeometry.bodyBoxes(def.exterior(), 0F, 0.0);
        helper.assertTrue(!body.isEmpty(), "the server can't read the steampunk model's boxes");
        helper.assertTrue(!com.sapphic.zetaverse.cybus.mod.tardis.DoorGeometry.boxes(def.exterior(), 0F, 0.0, true)
                .isEmpty(), "the steampunk exterior has no door leaves");
        var out = com.sapphic.zetaverse.cybus.mod.tardis.DoorGeometry.leafPortalFrame(def.exterior(), 0F, Vec3.ZERO,
                def.exteriorAperture().orElseThrow());
        var in = com.sapphic.zetaverse.cybus.mod.tardis.DoorGeometry.leafPortalFrame(def.interiorDoors(), 0F,
                Vec3.ZERO, def.interiorAperture().orElseThrow());
        helper.assertTrue(Math.abs(out.width() - in.width()) < 0.05 && Math.abs(out.height() - in.height()) < 0.05,
                "the door is " + out.width() + "x" + out.height() + " outside but " + in.width() + "x" + in.height()
                        + " inside");
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        TardisSavedData.Machine m = TardisService.create(level, pos, UUID.randomUUID(), 0F,
                TardisRB.id("create_console_room"));
        TardisService.setExterior(level.getServer(), m, id);
        helper.assertTrue(id.equals(m.model), "their box doesn't wear the steampunk exterior: " + m.model);
        helper.succeed();
    }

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

    /**
     * Landing and time travel done-when: our console aims their TARDIS at the world's first moment; it takes off, their
     * landing checklist is worked through with our controls, it lands in that moment's past, and the player aboard is
     * then in that moment.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 1200)
    public static void theirTardisLandsInThePast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        long wait = Math.max(2, TardisContent.tuning().timeTravel().presentWithin() + 10 - TimeTravel.now(server));
        Trip[] trip = {null};
        int[] presses = {0};
        // registered up front: a test's tick callbacks can't be added from inside one
        helper.onEachTick(() -> {
            Trip t = trip[0];
            if (t == null) {
                return;
            }
            TardisSavedData.Machine m = t.machine();
            if (m.procedure.active && !m.procedure.complete && m.procedure.event != null && presses[0] < 40) {
                TardisFlightEvents.Definition def = TardisFlightProcedure.definition(t.inside(), m, m.procedure.event);
                if (def != null && !m.procedure.pending(def).isEmpty()) {
                    ResourceLocation role = m.procedure.pending(def).getFirst();
                    ResourceLocation ours = role.getPath().equals("flight_throttle_lever")
                            ? TardisRB.id("demat_lever") : CybermanConsole.ourControl(role).orElse(null);
                    if (ours != null) {
                        presses[0]++;
                        Component said = CybermanConsole.use(server, t.record(), t.console(), ours,
                                ours.getPath().equals("demat_lever") ? "jump" : "none", Optional.of(t.pilot()))
                                .orElse(Component.empty());
                        TardisRB.LOG.info("[cyberman test] pressed {} as {}: {} (event {}, preparing {}, phase {})",
                                ours, role, said.getString(), m.procedure.event, m.procedure.preparing, m.phase);
                    }
                }
            }
        });
        helper.succeedWhen(() -> {
            Trip t = trip[0];
            helper.assertTrue(t != null, "not set off yet");
            TardisSavedData.Machine m = t.machine();
            helper.assertTrue(m.phase == TardisMaterialisation.Phase.LANDED && t.past().equals(m.dimension),
                    "not landed in the past yet: " + m.phase + " in " + m.dimension.location() + ", procedure "
                            + m.procedure.event + " landing=" + m.procedure.landing + " presses=" + presses[0]);
            OptionalLong when = TimeTravel.timeOf(t.pilot());
            helper.assertTrue(when.isPresent(), "the pilot is still in the present");
            helper.assertTrue(t.record().location().map(g -> g.dimension().equals(t.past())).orElse(false),
                    "our record doesn't know it landed in the past");
            TimeTravel.home(t.pilot());
            server.getPlayerList().remove(t.pilot());
        });
        helper.runAfterDelay(wait, () -> {
            ServerPlayer pilot = TimeTravelTests.mockPlayer(helper);
            // a survival pilot plays by the rules (a creative one would skip the deep-time lock: Overrides)
            pilot.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
            TardisSavedData.Machine m;
            try {
                m = TardisService.create(level, pos, pilot.getUUID(), 0F, TardisRB.id("create_console_room"));
            } catch (Exception e) {
                server.getPlayerList().remove(pilot);
                helper.fail("their TARDIS did not grow our room: " + e.getMessage());
                return;
            }
            ServerLevel inside = TardisDimensions.load(server, m);
            BlockPos consolePos = m.origin.offset(15, 7, 15);
            TardisRecord record = Interiors.at(inside, consolePos).orElseThrow();
            record.passMilestone(TardisRB.id("vortex_drive")); // opens tardis_rb:time_travel
            ConsoleBlockEntity console = (ConsoleBlockEntity) inside.getBlockEntity(consolePos);
            console.setHandbrake(false);
            console.setState("time_from", 1); // from the beginning of time, nothing added: the world's first moment
            pilot.teleportTo(inside, m.origin.getX() + 15.5, m.origin.getY() + 7, m.origin.getZ() + 20.5, 180F, 0F);
            CybermanConsole.use(server, record, console, TardisRB.id("demat_lever"), "jump", Optional.of(pilot));
            if (!PastWorlds.isPast(m.selectedDimension)) {
                server.getPlayerList().remove(pilot);
                helper.fail("not aimed at a past: " + m.selectedDimension);
                return;
            }
            trip[0] = new Trip(m, inside, record, console, pilot, m.selectedDimension);
        });
    }


    /** Phase 4 done-when: with their mod installed, the crash site's wreck is their box with our wrecked room inside. */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform")
    public static void theCrashSiteIsTheirTardis(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        // the game test server makes no crash site, so place one the way CrashSite does, through our placer
        TardisRecord wreck = com.porcupinestudios.tardisrb.core.TardisManager.get(server).create(server, "Test wreck",
                Optional.empty());
        BlockPos spot = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(spot, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(CybermanCrashSite.place(level, spot, net.minecraft.core.Direction.WEST, wreck),
                "their TARDIS wasn't placed for the wreck");
        TardisSavedData.Machine m = CybermanLink.machine(server, wreck)
                .orElseThrow(() -> new AssertionError("the wreck is not their TARDIS"));
        helper.assertTrue(m.ready && m.interiorId.equals(CybermanCrashSite.WRECK_ROOM),
                "their TARDIS has " + m.interiorId + ", ready=" + m.ready);
        helper.assertTrue(m.owner.equals(CybermanCrashSite.NOBODY) && !wreck.claimed(), "the wreck is already owned");
        ServerLevel out = server.getLevel(m.dimension);
        helper.assertTrue(out != null && out.getBlockState(m.exterior).is(TardisExteriorContent.EXTERIOR_BLOCK.get()),
                "their police box isn't standing at the crash site");
        helper.assertTrue(wreck.location().map(g -> g.pos().equals(m.exterior)).orElse(false),
                "the wreck record doesn't stand where their box does");
        helper.succeed();
    }

    private record Trip(TardisSavedData.Machine machine, ServerLevel inside, TardisRecord record,
            ConsoleBlockEntity console, ServerPlayer pilot,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> past) {}

    /**
     * Kayla 2026-12-11: every TARDIS is theirs, "with the option to have our interiors, and allow regenerating". A box
     * our code stands up is their exterior with our room inside their interior dimension; facing is kept; the
     * Regenerator finds that interior unchanged, and puts back a block taken out of it.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 400)
    public static void everyBoxIsTheirsWithOurRoomThatRegenerates(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.empty());
        BlockPos base = t.location().orElseThrow().pos();
        helper.assertTrue(helper.getLevel().getBlockEntity(base)
                instanceof com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorBlockEntity,
                "their exterior doesn't stand there: " + helper.getLevel().getBlockState(base));
        helper.assertTrue(com.porcupinestudios.tardisrb.block.Exteriors.facing(helper.getLevel(), base)
                == net.minecraft.core.Direction.EAST, "the doors don't face east: "
                + com.porcupinestudios.tardisrb.block.Exteriors.facing(helper.getLevel(), base));
        helper.assertTrue(CybermanLink.machine(server, t).isPresent(), "no Cyberman Mod TARDIS behind the record");
        Interiors.Home home = Interiors.home(server, t).orElseThrow(() -> new AssertionError("no interior found"));
        helper.assertTrue(TardisDimensions.isInterior(home.level().dimension()), "the interior isn't in their dimension: "
                + home.level().dimension().location());
        BlockPos console = home.origin().offset(TardisContent.tuning().interior().console());
        helper.assertTrue(home.level().getBlockState(console).is(TardisBlocks.CONSOLE.get()),
                "our console isn't where our room code expects it: " + home.level().getBlockState(console));
        var scan = com.porcupinestudios.tardisrb.interior.Regenerator.runNow(home.level(), home.origin(), t,
                com.porcupinestudios.tardisrb.interior.Regenerator.Mode.SCAN, Interiors.version(t).orElseThrow());
        helper.assertTrue(scan.changes() == 0 && scan.blockers().isEmpty(), "a fresh interior differs from the "
                + "fresh build: " + scan.changes() + " changes, in the way " + scan.blockers().stream().limit(5)
                .map(p -> p.subtract(home.origin()) + "=" + home.level().getBlockState(p)).toList());
        BlockPos floor = console.below();
        net.minecraft.world.level.block.state.BlockState was = home.level().getBlockState(floor);
        home.level().setBlock(floor, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        t.addEnergy(com.porcupinestudios.tardisrb.progression.TardisContent.tuning().interior().regenerator()
                .energy(), 1000);
        var report = com.porcupinestudios.tardisrb.interior.Regenerator.runNow(home.level(), home.origin(), t,
                com.porcupinestudios.tardisrb.interior.Regenerator.Mode.REGENERATE, Interiors.version(t).orElseThrow());
        helper.assertTrue(report.applied() && home.level().getBlockState(floor) == was, "regenerating didn't put the "
                + "floor back: " + report + ", " + home.level().getBlockState(floor));
        helper.succeed();
    }

    /**
     * Kayla 2026-12-11: "Use their flight, but allow their flight to be compatible in our vortex". Our lever starts
     * their take-off; once their box is in flight, the crew member at the lever flies it down our vortex as their
     * exterior (the loose box draws as their model); our vortex then lands it at the course, which ends their flight
     * with their rematerialisation there.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 1200)
    public static void theirFlightGoesThroughOurVortex(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Trip[] trip = {null};
        BlockPos[] course = {null};
        boolean[] seen = {false};
        helper.onEachTick(() -> {
            Trip t = trip[0];
            if (t == null || seen[0] || !com.porcupinestudios.tardisrb.vortex.Vortex.inVortex(t.record())) {
                return;
            }
            var body = com.porcupinestudios.tardisrb.flight.FreeFlight.body(server, t.record());
            if (body.isPresent() && !body.get().shell().isEmpty()) {
                helper.assertTrue(body.get().shell().equals(t.machine().model.toString()),
                        "the box in the vortex isn't drawn as their exterior: " + body.get().shell());
                helper.assertTrue(t.machine().phase == TardisMaterialisation.Phase.IN_FLIGHT,
                        "their machine isn't held in flight: " + t.machine().phase);
                seen[0] = true;
                com.porcupinestudios.tardisrb.vortex.Vortex.arrive(server, t.record()); // to the end of the tunnel
            }
        });
        helper.succeedWhen(() -> {
            Trip t = trip[0];
            helper.assertTrue(t != null && seen[0], "not in the vortex yet: "
                    + (t == null ? "" : t.machine().phase + " " + t.machine().procedure.event));
            TardisSavedData.Machine m = t.machine();
            helper.assertTrue(m.phase == TardisMaterialisation.Phase.LANDED, "not landed yet: " + m.phase);
            helper.assertTrue(level.getBlockEntity(m.exterior)
                    instanceof com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorBlockEntity
                    && m.exterior.getX() == course[0].getX() && m.exterior.getZ() == course[0].getZ(),
                    "their box didn't come out at the course " + course[0] + ": " + m.exterior);
            server.getPlayerList().remove(t.pilot());
        });
        ServerPlayer pilot = TimeTravelTests.mockPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        TardisSavedData.Machine m;
        try {
            m = TardisService.create(level, pos, pilot.getUUID(), 0F, TardisRB.id("create_console_room"));
        } catch (Exception e) {
            server.getPlayerList().remove(pilot);
            throw new AssertionError("their TARDIS did not grow our room: " + e.getMessage(), e);
        }
        ServerLevel inside = TardisDimensions.load(server, m);
        BlockPos consolePos = m.origin.offset(15, 7, 15);
        TardisRecord record = Interiors.at(inside, consolePos).orElseThrow();
        com.porcupinestudios.tardisrb.gametest.FlightReady.navigation(server, record);
        record.addCharge(1000);
        ConsoleBlockEntity console = (ConsoleBlockEntity) inside.getBlockEntity(consolePos);
        console.setHandbrake(false);
        pilot.teleportTo(inside, m.origin.getX() + 15.5, m.origin.getY() + 7, m.origin.getZ() + 20.5, 180F, 0F);
        CybermanConsole.use(server, record, console, TardisRB.id("demat_lever"), "jump", Optional.of(pilot));
        helper.assertTrue(m.procedure.active, "their take-off didn't start");
        course[0] = m.selectedPos;
        trip[0] = new Trip(m, inside, record, console, pilot, m.selectedDimension);
        int guard = 0;
        TardisFlightEvents.Definition def = TardisFlightProcedure.definition(inside, m, m.procedure.event);
        while (m.procedure.preparing && !m.procedure.pending(def).isEmpty() && guard++ < 10) {
            ResourceLocation role = m.procedure.pending(def).getFirst();
            ResourceLocation ours = role.getPath().equals("flight_throttle_lever") ? TardisRB.id("demat_lever")
                    : CybermanConsole.ourControl(role).orElseThrow();
            CybermanConsole.use(server, record, console, ours, ours.getPath().equals("demat_lever") ? "jump" : "none",
                    Optional.of(pilot));
        }
    }

    /**
     * Kayla 2026-12-11: "their Tardis needs to be able to go through space". Their flying box, with its pilot riding,
     * is carried up into the planet's orbit layer by our sky; the pilot is still aboard there, and their machine knows
     * the box is in space (their flight lives in the dimension it thinks the box is in).
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void theirFlyingBoxGoesUpIntoSpace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        var planet = com.porcupinestudios.tardisrb.space.Planets.all(server).stream()
                .filter(p -> p.link().dimension().equals(level.dimension())).findFirst();
        ServerLevel space = planet.map(p -> server.getLevel(p.link().space())).orElse(null);
        helper.assertTrue(space != null, "this world has no space above it");
        ServerPlayer pilot = TimeTravelTests.mockPlayer(helper);
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.of(pilot));
        TardisSavedData.Machine m = CybermanLink.machine(server, t).orElseThrow();
        com.porcupinestudios.tardisrb.block.Exteriors.lift(level, t.location().get().pos()); // off it flies
        var box = com.sapphic.zetaverse.cybus.mod.tardis.TardisManualFlight.ENTITY.get().create(level);
        helper.assertTrue(box != null, "their flying box wasn't made");
        BlockPos at = helper.absolutePos(new BlockPos(3, 4, 3));
        box.bind(m);
        box.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(box);
        m.manualEntity = box.getUUID();
        m.manualPilot = pilot.getUUID();
        m.sourceDimension = level.dimension();
        pilot.teleportTo(level, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 0, 0);
        pilot.startRiding(box, true);
        Entity there = com.porcupinestudios.tardisrb.space.SpaceTravel.toSpace(box, planet.get(), space);
        helper.assertTrue(there.level() == space && there instanceof com.sapphic.zetaverse.cybus.mod.tardis.TardisFlightEntity,
                "the box isn't in space: " + there.level().dimension().location());
        helper.assertTrue(pilot.getVehicle() == there, "the pilot didn't come along riding it: " + pilot.getVehicle()
                + " in " + pilot.level().dimension().location());
        helper.assertTrue(space.dimension().equals(m.sourceDimension) && there.getUUID().equals(m.manualEntity),
                "their machine doesn't know the box is in space: " + m.sourceDimension.location());
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(there.isAlive() && pilot.getVehicle() == there,
                    "their flight was called off in space");
            pilot.stopRiding();
            there.discard();
            server.getPlayerList().remove(pilot);
            helper.succeed();
        });
    }

    /**
     * Kayla 2026-12-11: "make sure my controls hook into their mod's flight". Our flight yoke, used by a crew member at
     * our console, starts their manual flight: the box lifts off as their flying entity and the crew member rides it.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void ourYokeFliesTheirBoxByHand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer pilot = TimeTravelTests.mockPlayer(helper);
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.of(pilot));
        TardisSavedData.Machine m = CybermanLink.machine(server, t).orElseThrow();
        Interiors.Home home = Interiors.home(server, t).orElseThrow(() -> new AssertionError("no interior found"));
        BlockPos consolePos = home.origin().offset(TardisContent.tuning().interior().console());
        ConsoleBlockEntity console = (ConsoleBlockEntity) home.level().getBlockEntity(consolePos);
        helper.assertTrue(console != null, "no console of ours in their interior");
        BlockPos stand = home.spawn();
        pilot.teleportTo(home.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0, 0);
        Component said = CybermanConsole.use(server, t, console, TardisRB.id("flight_yoke"), "pilot",
                Optional.of(pilot)).orElseThrow(() -> new AssertionError("the yoke isn't routed to their flight"));
        helper.succeedWhen(() -> {
            helper.assertTrue(pilot.getUUID().equals(m.manualPilot) && m.manualFlight,
                    "their manual flight didn't start: " + said.getString());
            helper.assertTrue(pilot.getVehicle() instanceof com.sapphic.zetaverse.cybus.mod.tardis.TardisFlightEntity,
                    "the pilot isn't riding their flying box: " + pilot.getVehicle());
            helper.assertTrue(pilot.getVehicle().getUUID().equals(m.manualEntity), "riding the wrong box");
            com.sapphic.zetaverse.cybus.mod.tardis.TardisManualFlight.finishPilot(server, m);
            server.getPlayerList().remove(pilot);
        });
    }

    /**
     * Kayla 2026-12-11: "reorganize our console to fit the chameleon circuit". The outside station's chameleon dial
     * picks one of their exteriors, the monitor shows it, and the chameleon lever puts it on their box, paying their
     * XP unlock the first time.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 400)
    public static void ourChameleonCircuitChangesTheirExterior(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = TimeTravelTests.mockPlayer(helper);
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.of(owner));
        TardisSavedData.Machine m = CybermanLink.machine(server, t).orElseThrow();
        Interiors.Home home = Interiors.home(server, t).orElseThrow(() -> new AssertionError("no interior found"));
        ConsoleBlockEntity console = (ConsoleBlockEntity) home.level().getBlockEntity(
                home.origin().offset(TardisContent.tuning().interior().console()));
        helper.assertTrue(console != null, "no console of ours in their interior");
        helper.assertTrue(com.porcupinestudios.tardisrb.console.ConsoleControls.shown(server, t).stream()
                .anyMatch(c -> c.id().equals(TardisRB.id("chameleon_lever").toString()) && c.panel() == 0),
                "the chameleon lever isn't on the outside station");
        ResourceLocation before = m.model;
        helper.startSequence().thenWaitUntil(() -> helper.assertFalse(m.travelling(), "still landing"))
                .thenExecute(() -> {
                Component picked = CybermanConsole.use(server, t, console, TardisRB.id("chameleon_dial"), "chameleon",
                        Optional.of(owner)).orElse(null);
                helper.assertTrue(picked == null, "the Cyberman route took the chameleon dial");
                ConsoleBlockEntity.Shown dial = com.porcupinestudios.tardisrb.console.ConsoleControls
                        .shown(server, t).stream().filter(c -> c.id().endsWith(":chameleon_dial")).findFirst()
                        .orElseThrow();
                Component said = com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, t, console, dial,
                        "knob", Optional.of(owner));
                var want = com.porcupinestudios.tardisrb.console.Chameleon.dialled(server, t, console,
                        Optional.of(owner)).orElseThrow();
                helper.assertFalse(want.id().equals(before), "the dial didn't move off the worn exterior: " + said
                        .getString());
                helper.assertTrue(com.porcupinestudios.tardisrb.console.Chameleon.readout(server, t, console)
                        .contains(want.name().getString()), "the monitor doesn't show the dialled disguise");
                int cost = com.sapphic.zetaverse.cybus.mod.tardis.TardisCustomization.UNLOCK_LEVELS.get();
                owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // creative players unlock free
                owner.giveExperienceLevels(cost);
                ConsoleBlockEntity.Shown lever = com.porcupinestudios.tardisrb.console.ConsoleControls
                        .shown(server, t).stream().filter(c -> c.id().endsWith(":chameleon_lever")).findFirst()
                        .orElseThrow();
                Component worn = com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, t, console, lever,
                        "handle", Optional.of(owner));
                helper.assertTrue(want.id().equals(m.model), "their box doesn't wear " + want.id() + ": " + m.model
                        + " (" + worn.getString() + ")");
                // creative players skip the cost (Overrides); the owner is in survival here
                boolean free = com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(owner));
                helper.assertTrue(owner.experienceLevel == (free ? cost : 0), "the unlock was" + (free ? "" : "n't")
                        + " paid (op " + free + "): " + owner.experienceLevel);
                server.getPlayerList().remove(owner);
                }).thenSucceed();
    }

    /**
     * Kayla 2026-12-11, "continue meshing the mods together": their companions are our crew, with their permissions
     * deciding what each may do (our repair and rooms rights are permissions on their companion screen).
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void theirCompanionsAreOurCrew(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = TimeTravelTests.mockPlayer(helper);
        ServerPlayer friend = TimeTravelTests.mockPlayer(helper);
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.of(owner));
        TardisSavedData.Machine m = CybermanLink.machine(server, t).orElseThrow();
        helper.assertTrue(com.porcupinestudios.tardisrb.core.Crew.allowed(server, t, owner,
                com.porcupinestudios.tardisrb.core.Crew.ROOMS), "the owner can't rebuild rooms");
        helper.assertFalse(com.porcupinestudios.tardisrb.core.Crew.allowed(server, t, friend,
                com.porcupinestudios.tardisrb.core.Crew.CONTROLS) && !com.porcupinestudios.tardisrb.progression
                .Overrides.creative(Optional.of(friend)), "a stranger may use the console");
        m.companions.put(friend.getUUID(), new java.util.HashSet<>(java.util.Set.of(
                com.sapphic.zetaverse.cybus.mod.tardis.TardisCompanionPermissions.CONTROLS.toString())));
        CybermanLink.sync(server);
        helper.assertTrue(t.isCrew(friend.getUUID()), "their companion isn't our crew");
        boolean op = com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(friend));
        helper.assertTrue(com.porcupinestudios.tardisrb.core.Crew.allowed(server, t, friend,
                com.porcupinestudios.tardisrb.core.Crew.CONTROLS), "their controls permission doesn't open our console");
        helper.assertTrue(op || !com.porcupinestudios.tardisrb.core.Crew.allowed(server, t, friend,
                com.porcupinestudios.tardisrb.core.Crew.REPAIR), "a companion without our repair permission may repair");
        helper.assertTrue(com.sapphic.zetaverse.cybus.mod.tardis.TardisCompanionPermissions.exists(
                com.porcupinestudios.tardisrb.core.Crew.REPAIR), "our repair permission isn't on their screen");
        m.companions.remove(friend.getUUID());
        CybermanLink.sync(server);
        helper.assertFalse(t.isCrew(friend.getUUID()), "a companion they dropped is still our crew");
        server.getPlayerList().remove(owner);
        server.getPlayerList().remove(friend);
        helper.succeed();
    }

    /** One hull: their hull and our health are one share, whichever side changes it. */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void theirHullIsOurHealth(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.empty());
        TardisSavedData.Machine m = CybermanLink.machine(server, t).orElseThrow();
        CybermanLink.sync(server);
        double max = com.porcupinestudios.tardisrb.progression.Health.max(t);
        m.procedure.hull = 50;
        CybermanLink.sync(server);
        helper.assertTrue(Math.abs(com.porcupinestudios.tardisrb.progression.Health.get(t) - max / 2) < 1e-6,
                "their hull at 50 didn't set our health to half: " + com.porcupinestudios.tardisrb.progression
                        .Health.get(t) + " of " + max);
        com.porcupinestudios.tardisrb.progression.Health.set(t, max * 0.3);
        CybermanLink.sync(server);
        helper.assertTrue(m.procedure.hull == 30, "our health at 30% didn't set their hull: " + m.procedure.hull);
        helper.succeed();
    }

    /** A TARDIS of theirs with our Create room, our record for it and its console, for the tests below. */
    private record Linked(TardisSavedData.Machine machine, ServerLevel inside, TardisRecord record,
            ConsoleBlockEntity console, ServerPlayer pilot) {}

    private static Linked linked(GameTestHelper helper, String name) {
        ServerLevel level = helper.getLevel();
        ServerPlayer pilot = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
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
        com.porcupinestudios.tardisrb.gametest.FlightReady.navigation(level.getServer(), record);
        ConsoleBlockEntity console = (ConsoleBlockEntity) inside.getBlockEntity(consolePos);
        helper.assertTrue(console != null, "no console block entity");
        return new Linked(m, inside, record, console, pilot);
    }

    private static ConsoleBlockEntity.Shown control(MinecraftServer server, TardisRecord record, String id) {
        return com.porcupinestudios.tardisrb.console.ConsoleControls.shown(server, record).stream()
                .filter(c -> c.id().equals(TardisRB.id(id).toString())).findFirst()
                .orElseThrow(() -> new AssertionError(id + " is not on the console"));
    }

    /**
     * Kayla 2026-12-15 ("making console controls that correspond to the cybermen mod controls we don't have anything
     * analogous to"): every control any of their flight events can ask for has a control of ours that a console
     * station puts on the panel.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform")
    public static void everyFlightRoleHasOurControl(GameTestHelper helper) {
        java.util.Set<ResourceLocation> stationed = new java.util.HashSet<>();
        TardisContent.get().stations().values().forEach(st -> st.tiers().forEach(t -> stationed.addAll(
                t.controls().values())));
        List<String> missing = new ArrayList<>();
        for (TardisFlightEvents.Definition def : TardisFlightEvents.values()) {
            for (ResourceLocation role : def.controls()) {
                Optional<ResourceLocation> ours = CybermanConsole.ourControl(role);
                if (ours.isEmpty() || !stationed.contains(ours.get())) {
                    missing.add(def.id().getPath() + ": " + role + " -> " + ours);
                }
            }
        }
        helper.assertTrue(missing.isEmpty(), "their flight controls with no control of ours on the console: " + missing);
        helper.succeed();
    }

    /**
     * Kayla 2026-12-15 ("making our xyz controls work even though theirs uses a textbox"): our coordinate levers set
     * their destination as they turn; a destination typed on their side wins (monitor says so, the take-off lever flies
     * it) until our controls move again.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void ourCoordinatesAreTheirDestination(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Linked l = linked(helper, "cyber_navigator");
        TardisSavedData.Machine m = l.machine();
        ConsoleBlockEntity.Shown lever = control(server, l.record(), "x_lever_4");
        com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, l.record(), l.console(), lever, "handle",
                Optional.empty());
        BlockPos ours = com.porcupinestudios.tardisrb.console.ConsoleControls.aim(server, l.record(), l.console(),
                Optional.empty(), false).orElseThrow().pos();
        helper.assertTrue(ours.equals(m.selectedPos), "turning our X lever did not set their destination: ours "
                + ours + ", theirs " + m.selectedPos);
        helper.assertFalse(CybermanCourse.theirsIsNewer(l.record(), m), "our own course counts as theirs");

        BlockPos typed = new BlockPos(ours.getX() + 300, 80, ours.getZ() - 200);
        m.selectedPos = typed;
        helper.assertTrue(CybermanCourse.theirsIsNewer(l.record(), m), "a course typed on their monitor isn't seen");
        com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, l.record(), l.console(),
                control(server, l.record(), "handbrake"), "handle", Optional.empty());
        helper.assertTrue(typed.equals(m.selectedPos), "the handbrake overwrote their typed course: " + m.selectedPos);
        List<String> where = new ArrayList<>();
        CybermanCourse.readout(server, l.record(), l.console(), 1, where);
        helper.assertTrue(where.stream().anyMatch(x -> x.startsWith("Monitor set")),
                "our monitor doesn't say the typed course is flown next: " + where);
        l.console().setHandbrake(false);
        CybermanConsole.use(server, l.record(), l.console(), TardisRB.id("demat_lever"), "jump",
                Optional.of(l.pilot()));
        helper.assertTrue(m.procedure.active, "the take-off lever did not start their checklist");
        helper.assertTrue(m.selectedPos.getX() == typed.getX() && m.selectedPos.getZ() == typed.getZ(),
                "the take-off lever did not fly the typed course: " + m.selectedPos);
        m.procedure.reset();
        TardisSavedData.get(server).setDirty();

        com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, l.record(), l.console(), lever, "handle",
                Optional.empty());
        BlockPos again = com.porcupinestudios.tardisrb.console.ConsoleControls.aim(server, l.record(), l.console(),
                Optional.empty(), false).orElseThrow().pos();
        helper.assertTrue(again.equals(m.selectedPos), "our lever moved again but their course stayed the typed one: "
                + m.selectedPos + " (ours " + again + ")");
        helper.succeed();
    }

    /**
     * Their in-flight checks (correct the drift, stabilise the vortex) are answered from our console's flight-check
     * controls, and our stabiliser patches their hull with an iron ingot as theirs does.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void ourFlightChecksAnswerTheirEvents(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Linked l = linked(helper, "cyber_checker");
        TardisSavedData.Machine m = l.machine();
        for (String event : List.of("correct_drift", "stabilise_vortex")) {
            TardisFlightEvents.Definition def = TardisFlightProcedure.definition(l.inside(), m,
                    TardisFlightEvents.id(event));
            m.procedure.reset();
            m.procedure.active = true;
            TardisFlightProcedure.begin(server, m, def);
            int before = m.procedure.completedEvents;
            int guard = 0;
            while (!m.procedure.complete && guard++ < 10) {
                ResourceLocation role = m.procedure.pending(def).getFirst();
                ResourceLocation ours = CybermanConsole.ourControl(role)
                        .orElseThrow(() -> new AssertionError("no control of ours is " + role));
                ConsoleBlockEntity.Shown shown = control(server, l.record(), ours.getPath());
                String part = shown.actions().keySet().iterator().next();
                com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, l.record(), l.console(), shown, part,
                        Optional.of(l.pilot()));
            }
            helper.assertTrue(m.procedure.complete && m.procedure.completedEvents == before + 1,
                    event + " was not answered from our console: pending " + m.procedure.pending(def));
        }
        m.procedure.reset();
        m.procedure.hull = 50;
        l.pilot().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 2));
        ConsoleBlockEntity.Shown stabiliser = control(server, l.record(), "stabiliser");
        com.porcupinestudios.tardisrb.console.ConsoleControls.use(server, l.record(), l.console(), stabiliser,
                stabiliser.actions().keySet().iterator().next(), Optional.of(l.pilot()));
        helper.assertTrue(m.procedure.hull == 60, "the stabiliser with an iron ingot didn't patch their hull: "
                + m.procedure.hull);
        helper.assertTrue(l.pilot().getMainHandItem().getCount() == 1, "the iron ingot was not used up");
        TardisSavedData.get(server).setDirty();
        helper.succeed();
    }

    /** Whether the machine linked to {@code tardis} is setting off (or flying) for {@code target}. */
    public static boolean settingOff(MinecraftServer server, TardisRecord tardis, BlockPos target) {
        return CybermanLink.machine(server, tardis).filter(m -> (m.procedure.active || m.travelling())
                && m.selectedPos != null && m.selectedPos.getX() == target.getX()
                && m.selectedPos.getZ() == target.getZ()).isPresent();
    }

    /**
     * Kayla 2026-12-17: "make all the old Tardis commands work in the cybermen version". A box grown from their seed,
     * with one of THEIR interiors, is "your TARDIS" to {@code /tardis} before anyone has stepped in; {@code enter} goes
     * into their interior (never one of our old plots), and the commands that build our rooms say why they can't
     * instead of building a second interior elsewhere.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void oldCommandsWorkOnTheirSeedBox(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer owner = TimeTravelTests.mockPlayer(helper);
        opAt4(owner);
        ResourceLocation theirs = level.registryAccess().registryOrThrow(TardisInteriors.REGISTRY).keySet().stream()
                .filter(id -> id.getNamespace().equals(CybermanCompat.MOD_ID)).sorted().findFirst()
                .orElseThrow(() -> new AssertionError("they have no interior of their own"));
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(pos, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        TardisSavedData.Machine machine;
        try {
            machine = TardisService.create(level, pos, owner.getUUID(), 0F, theirs);
        } catch (Exception e) {
            throw new AssertionError("their TARDIS did not grow " + theirs + ": " + e.getMessage(), e);
        }
        owner.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 3.5, 0F, 0F);
        TardisRecord t = com.porcupinestudios.tardisrb.core.TardisManager.forPlayer(server, owner.getUUID())
                .orElseThrow(() -> new AssertionError("their seed box isn't the owner's TARDIS to our commands"));
        helper.assertTrue(CybermanLink.machine(server, t).map(m -> m.id.equals(machine.id)).orElse(false),
                "the owner's TARDIS isn't their box");
        for (String cmd : List.of("tardis info", "tardis health", "tardis charge 100", "tardis fullRestore",
                "tardis check tardis_rb:short_hop")) {
            helper.assertTrue(run(owner, cmd) >= 0, "/" + cmd + " failed on their box");
        }
        helper.assertTrue(run(owner, "tardis info") > 0 && run(owner, "tardis check tardis_rb:short_hop") > 0,
                "/tardis info or check said no on their box");
        helper.assertTrue(run(owner, "tardis enter") > 0
                && owner.level().dimension().equals(machine.interiorDimension), "/tardis enter didn't go into their "
                + "interior: " + owner.level().dimension().location());
        helper.assertTrue(Interiors.at((ServerLevel) owner.level(), owner.blockPosition()).map(r -> r == t)
                .orElse(false), "standing inside, the commands don't find this TARDIS");
        helper.assertTrue(run(owner, "tardis rebuild_interior") == 0, "rebuild_interior claims to have rebuilt "
                + "their own interior");
        helper.assertTrue(t.plot() < 0, "a plot of our old interior dimension was built for their box: " + t.plot());
        server.getPlayerList().deop(owner.getGameProfile());
        server.getPlayerList().remove(owner);
        helper.succeed();
    }

    /** Makes a player an operator at level 4 (the game test server's own op level is 0). */
    private static void opAt4(ServerPlayer player) {
        player.server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(
                player.getGameProfile(), 4, false));
    }

    /** Runs a command as this player, the way typing it does; gives its result (-1 when it threw or wasn't found). */
    private static int run(ServerPlayer player, String command) {
        int[] result = {-1};
        var source = player.createCommandSourceStack().withSuppressedOutput()
                .withCallback((ok, value) -> result[0] = ok ? value : -1);
        player.server.getCommands().performPrefixedCommand(source, command);
        return result[0];
    }

    /**
     * Kayla 2026-12-17: "make OP work correctly with the Tardis stuff like architect", then "make it for creative rather
     * than OPs so admins on a server can play normally in survival". The Architect as a creative player sees it: every
     * room may be bought (no room cap or requirements) and nothing costs charge; an operator in survival sees the real
     * limits. Creative players also pass any door lock.
     */
    @GameTest(templateNamespace = TardisRB.MOD_ID, template = "platform", timeoutTicks = 200)
    public static void creativePlayersSkipTheArchitectsLimits(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = TimeTravelTests.mockPlayer(helper);
        opAt4(owner);
        owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        TardisRecord t = com.porcupinestudios.tardisrb.gametest.WreckTests.onPlatform(helper, Optional.of(owner));
        helper.assertFalse(com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(owner)),
                "an operator in survival skips the rules");
        Interiors.Home home = Interiors.home(server, t).orElseThrow(() -> new AssertionError("no interior found"));
        helper.assertFalse(com.porcupinestudios.tardisrb.net.ArchitectNet.view(home.level(), t, "", Optional.of(owner))
                .free(), "the Architect is free for an operator in survival");
        owner.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        helper.assertTrue(com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(owner)),
                "a creative player doesn't skip the rules");
        var asCreative = com.porcupinestudios.tardisrb.net.ArchitectNet.view(home.level(), t, "", Optional.of(owner));
        helper.assertTrue(asCreative.free(), "the Architect charges a creative player");
        helper.assertTrue(!asCreative.buy().isEmpty() && asCreative.buy().stream().allMatch(b -> b.blocked().isEmpty()),
                "rooms are locked for a creative player: " + asCreative.buy().stream()
                        .filter(b -> !b.blocked().isEmpty()).map(b -> b.name() + ": " + b.blocked()).toList());
        com.porcupinestudios.tardisrb.door.DoorLock.cycleTo(t, com.porcupinestudios.tardisrb.door.DoorLock.State.LOCKED);
        helper.assertTrue(com.porcupinestudios.tardisrb.door.DoorLock.mayUse(t, owner, false),
                "a locked door keeps a creative player out");
        server.getPlayerList().deop(owner.getGameProfile());
        server.getPlayerList().remove(owner);
        helper.succeed();
    }
}
