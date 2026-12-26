package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.flight.blind.BlindFlight;
import com.porcupinestudios.tardisrb.flight.blind.BlindTuning;
import com.porcupinestudios.tardisrb.flight.blind.CurrentTuning;
import com.porcupinestudios.tardisrb.flight.blind.Currents;
import com.porcupinestudios.tardisrb.flight.blind.Floors;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Blind flight (docs/blind-flight.md): the currents, a flight from take-off to landing, and the floor finder. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlindFlightTests {
    private BlindFlightTests() {}

    /** The same world always has the same currents, neighbours push alike, and most of the flow closes into loops. */
    @GameTest(template = "platform")
    public static void currentsAreFixedAndSmooth(GameTestHelper helper) {
        CurrentTuning t = CurrentTuning.get();
        double squares = 0;
        int open = 0;
        int count = 0;
        for (int i = 0; i < 2000; i++) {
            double x = i * 379 - 300000;
            double z = i * 613 % 90000;
            Vec2 a = Currents.field(42, t, x, z, true);
            helper.assertTrue(a.equals(Currents.field(42, t, x, z, true)), "the current changed at " + x + ", " + z);
            Vec2 b = Currents.field(42, t, x + 4, z, true);
            helper.assertTrue(a.add(b.negated()).length() < 2, "the current jumps between " + a.x + "," + a.y + " and "
                    + b.x + "," + b.y);
            squares += a.lengthSquared();
            // flow that closes into loops neither gathers nor spreads
            Vec2 east = Currents.field(42, t, x + 2, z, true);
            Vec2 west = Currents.field(42, t, x - 2, z, true);
            Vec2 south = Currents.field(42, t, x, z + 2, true);
            Vec2 north = Currents.field(42, t, x, z - 2, true);
            open += Math.abs((east.x - west.x + south.y - north.y) / 4) > 0.001 ? 1 : 0;
            count++;
        }
        double push = Math.sqrt(squares / count);
        helper.assertTrue(push > 3 && push < 8, "a typical push is " + push + " blocks a second");
        helper.assertTrue(open > count * 0.1 && open < count * 0.5, open + " of " + count + " spots have broken flow");
        helper.assertTrue(!Currents.field(43, t, 100, 100, true).equals(Currents.field(42, t, 100, 100, true)),
                "another world has the same currents");
        helper.succeed();
    }

    /** Takes off, flies on its engine and is pushed off its heading, takes its one fix, and comes down where it is. */
    @GameTest(template = "platform", timeoutTicks = 400)
    public static void fliesBlindAndLandsWhereItIs(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        BlockPos from = t.location().get().pos();
        helper.assertTrue(BlindFlight.launch(server, t, Optional.empty()).problem().isPresent(), "it flew with no charge");
        t.addCharge(100);
        long before = t.charge();
        ok(helper, BlindFlight.launch(server, t, Optional.empty()));
        helper.assertTrue(BlindFlight.flying(t) && t.location().isEmpty(), "it isn't flying");
        helper.assertTrue(!Exteriors.standsAt(helper.getLevel(), from), "the box is still standing there");
        BlindFlight.steer(t, 90, BlindTuning.get().throttleNotches());
        helper.runAfterDelay(200, () -> {
            Vec2 at = BlindFlight.position(t).orElseThrow();
            helper.assertTrue(at.x - from.getX() > 60, "it didn't fly east: " + at.x + " from " + from.getX());
            helper.assertTrue(Math.abs(at.y - from.getZ() - 0.5) > 0.5, "no current pushed it");
            helper.assertTrue(t.charge() < before - BlindTuning.get().launchCharge(), "flying cost no charge");
            CompoundTag seen = BlindFlight.instruments(server, t);
            helper.assertTrue(!seen.contains("fix_x") && !seen.contains("x"), "the pilot is told where it is");
            ok(helper, BlindFlight.fix(t));
            seen = BlindFlight.instruments(server, t);
            helper.assertTrue(Math.abs(seen.getDouble("fix_x") - at.x) < 3, "the fix is wrong");
            helper.assertTrue(BlindFlight.fix(t).problem().isPresent(), "a second fix worked on the first ship");
            // somewhere certain to land
            BlockPos ground = BlockPos.containing(at.x, 0, at.y);
            ok(helper, BlindFlight.land(server, t));
            BlockPos landed = t.location().get().pos();
            int radius = BlindTuning.get().landingRadius();
            helper.assertTrue(Math.abs(landed.getX() - ground.getX()) <= radius + 1
                    && Math.abs(landed.getZ() - ground.getZ()) <= radius + 1, "it landed at " + landed + ", was over "
                            + ground);
            helper.assertTrue(!BlindFlight.flying(t) && Exteriors.standsAt(helper.getLevel(), landed), "no box there");
            CompoundTag chart = BlindFlight.chartView(server, t, at.x, at.y, 16).orElseThrow();
            helper.assertTrue(chart.getByteArray("known")[chart.getByteArray("known").length / 2] == 1,
                    "where it flew isn't charted");
            Exteriors.lift(helper.getLevel(), landed);
            helper.succeed();
        });
    }

    /** Out of charge the engine dies, but it can still go back to where it took off. */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void outOfChargeItCanStillGoHome(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        BlockPos from = t.location().get().pos();
        t.addCharge(BlindTuning.get().launchCharge());
        ok(helper, BlindFlight.launch(server, t, Optional.empty()));
        BlindFlight.steer(t, 0, BlindTuning.get().throttleNotches());
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(BlindFlight.instruments(server, t).getDouble("speed") == 0, "the engine ran on nothing");
            ok(helper, BlindFlight.home(server, t));
            helper.assertTrue(t.location().get().pos().equals(from), "home is " + from + ", it went to " + t.location());
            Exteriors.lift(helper.getLevel(), from);
            helper.succeed();
        });
    }

    /** The surface is floor 0 and the space under it floor 1; a flooded surface can't be landed on. */
    @GameTest(template = "platform")
    public static void floorsAreCountedFromTheSurface(GameTestHelper helper) {
        for (int y = 2; y <= 8; y++) {
            helper.setBlock(new BlockPos(4, y, 4), y == 2 || y == 6 ? Blocks.STONE : Blocks.AIR);
        }
        BlockPos column = helper.absolutePos(new BlockPos(4, 0, 4));
        List<Floors.Floor> floors = Floors.find(helper.getLevel(), column.getX(), column.getZ(), 1);
        helper.assertTrue(floors.size() == 2 && floors.get(0).level() == 0 && floors.get(1).level() == 1,
                "floors " + floors);
        helper.assertTrue(floors.get(0).pos().equals(helper.absolutePos(new BlockPos(4, 7, 4)))
                && floors.get(1).pos().equals(helper.absolutePos(new BlockPos(4, 3, 4))), "floors " + floors);
        helper.assertTrue(Floors.find(helper.getLevel(), column.getX(), column.getZ(), 0).size() == 1,
                "it looked below the surface");
        helper.setBlock(new BlockPos(4, 7, 4), Blocks.WATER);
        helper.assertTrue(Floors.find(helper.getLevel(), column.getX(), column.getZ(), 0).isEmpty(),
                "it would land in water");
        helper.setBlock(new BlockPos(4, 7, 4), Blocks.AIR);
        helper.succeed();
    }

    private static void ok(GameTestHelper helper, Flight.Outcome out) {
        helper.assertTrue(out.done(), out.problem().map(c -> c.getString()).orElse(""));
    }
}
