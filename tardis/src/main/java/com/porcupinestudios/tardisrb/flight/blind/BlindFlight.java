package com.porcupinestudios.tardisrb.flight.blind;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.event.JumpEvent;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.flight.FlightEnergy;
import com.porcupinestudios.tardisrb.flight.FreeFlight;
import com.porcupinestudios.tardisrb.flight.Landing;
import com.porcupinestudios.tardisrb.flight.Materialise;
import com.porcupinestudios.tardisrb.flight.TardisSounds;
import com.porcupinestudios.tardisrb.progression.Overrides;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.space.SpaceTravel;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Flying the early TARDIS blind (docs/blind-flight.md; first rough version, Kayla 2026-12-26). The pilot plans on a
 * chart of the vortex's {@link Currents}, then flies by compass, throttle and clock while the currents push the ship.
 * Nothing tells them where they are but a position fix (one a flight, until the {@value #FIX_STAT} stat improves it).
 * They bring it down when they think they have arrived, on the surface under wherever they really are.
 *
 * <p>While it flies the box stands nowhere (the record has no location) and the flight is the record's module data
 * {@value #MODULE}: a point moving over the world it left, so no chunks load until it lands. Headings are compass
 * degrees: 0 north, 90 east.
 */
public final class BlindFlight {
    public static final ResourceLocation FEATURE = TardisRB.id("blind_flight");
    public static final ResourceLocation HISTORY = TardisRB.id("blind_flight");
    public static final String MODULE = "tardis_rb:blind_flight";
    /** Charted squares per dimension, and the last flight's real track. */
    public static final String CHART = "tardis_rb:vortex_chart";
    /** 0: a few fixes a flight. 1: any number, each costing charge. 2: always on, costing charge by the second. */
    public static final String FIX_STAT = "position_fix";
    /** The deepest floor the ship reaches below the surface; nothing gives any yet. */
    public static final String FLOOR_STAT = "floor_reach";
    private static final int MAX_TRACK = 600;

    private BlindFlight() {}

    public static void register() {
        BlindTuning.register();
        CurrentTuning.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            for (TardisRecord t : List.copyOf(TardisManager.get(e.getServer()).all())) {
                if (flying(t)) {
                    tick(e.getServer(), t);
                }
            }
        });
    }

    public static boolean flying(TardisRecord tardis) {
        return tardis.moduleData(MODULE).contains("x");
    }

    /** Takes off. The doors must have finished shutting first ({@link Materialise#afterDoorsShut}). */
    public static Flight.Outcome launch(MinecraftServer server, TardisRecord tardis, Optional<ServerPlayer> by) {
        if (flying(tardis)) {
            return Flight.Outcome.fail("tardis_rb.blind.already", "The TARDIS is already flying");
        }
        if (Vortex.inVortex(tardis)) {
            return Flight.Outcome.fail("tardis_rb.vortex.busy", "The TARDIS is in the time vortex");
        }
        if (tardis.location().isEmpty()) {
            return Flight.Outcome.fail("tardis_rb.hop.nowhere", "The TARDIS isn't standing anywhere");
        }
        if (FreeFlight.isLoose(tardis)) {
            return Flight.Outcome.fail("tardis_rb.blind.loose", "Set the box down first");
        }
        Unlocks.Result unlocked = Unlocks.check(server, tardis, FEATURE, by);
        if (!unlocked.allowed()) {
            return new Flight.Outcome(Optional.of(unlocked.reason()), Optional.empty());
        }
        GlobalPos from = tardis.location().get();
        ServerLevel level = server.getLevel(from.dimension());
        if (level == null || !flyable(level)) {
            return Flight.Outcome.fail("tardis_rb.blind.no_surface", "There is no open ground to fly over here");
        }
        if (NeoForge.EVENT_BUS.post(new JumpEvent.Plan(tardis, from, from)).isCanceled()) {
            return Flight.Outcome.fail("tardis_rb.hop.cancelled", "Something holds the TARDIS in place");
        }
        BlindTuning tuning = BlindTuning.get();
        boolean free = Overrides.free(by);
        if (!free && !FlightEnergy.burn(tardis, tuning.launchCharge(), false)) {
            return Flight.Outcome.fail("tardis_rb.hop.charge", "Needs %s charge (the TARDIS has %s)",
                    tuning.launchCharge(), tardis.charge());
        }
        Doors.close(server, tardis);
        Direction facing = Exteriors.lift(level, from.pos());
        Materialise.fadeOut(level, from.pos(), facing, tardis);
        TardisSounds.play(server, tardis, from, TardisSounds.MATERIALISE);
        CompoundTag f = new CompoundTag();
        f.putString("dimension", from.dimension().location().toString());
        f.putLong("from", from.pos().asLong());
        f.putInt("facing", facing.get2DDataValue());
        f.putDouble("x", from.pos().getX() + 0.5);
        f.putDouble("z", from.pos().getZ() + 0.5);
        f.putLong("flight", level.random.nextLong());
        f.putBoolean("free", free);
        f.putInt("fixes", tuning.fixes());
        track(f);
        tardis.setModuleData(MODULE, f);
        tardis.setLocation(Optional.empty());
        return new Flight.Outcome(Optional.empty(), Optional.empty());
    }

    /** A world with open sky and ground under it, in the present. */
    private static boolean flyable(ServerLevel level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling()
                && level.dimension() != Vortex.DIMENSION && !SpaceTravel.isSpace(level)
                && !PastWorlds.isPast(level.dimension());
    }

    /** Orders a heading (compass degrees) and a throttle notch; the ship takes a while to answer. */
    public static void steer(TardisRecord tardis, double heading, int throttle) {
        if (!flying(tardis)) {
            return;
        }
        CompoundTag f = tardis.moduleData(MODULE);
        f.putDouble("ordered", Mth.positiveModulo(heading, 360.0));
        f.putInt("throttle", Mth.clamp(throttle, 0, BlindTuning.get().throttleNotches()));
        tardis.setModuleData(MODULE, f);
    }

    static void tick(MinecraftServer server, TardisRecord tardis) {
        CompoundTag f = tardis.moduleData(MODULE);
        ServerLevel level = level(server, f);
        if (tardis.location().isPresent() || level == null) {
            // set down some other way (/tardis summon), or its world is gone
            tardis.setModuleData(MODULE, new CompoundTag());
            return;
        }
        BlindTuning t = BlindTuning.get();
        int ticks = f.getInt("ticks") + 1;
        f.putInt("ticks", ticks);
        double throttle = (double) f.getInt("throttle") / t.throttleNotches();
        boolean fixing = fixLevel(tardis) >= 2;
        if (!f.getBoolean("free")) {
            double owed = f.getDouble("owed")
                    + (throttle * t.chargePerSecond() + (fixing ? t.fixChargePerSecond() : 0)) / 20;
            long whole = (long) owed;
            f.putDouble("owed", owed - whole);
            FlightEnergy.burn(tardis, whole, true);
            if (tardis.charge() <= 0) {
                throttle = 0; // out of charge: adrift, but it can still come down
                fixing = false;
            }
        }
        if (ticks % 20 == 0) {
            FlightEnergy.second(tardis);
        }
        double heading = f.getDouble("heading");
        double turn = Mth.wrapDegrees(f.getDouble("ordered") - heading);
        heading = Mth.positiveModulo(heading + Mth.clamp(turn, -t.turnRate() / 20, t.turnRate() / 20), 360.0);
        f.putDouble("heading", heading);
        double speed = f.getDouble("speed");
        speed += Mth.clamp(throttle * t.fullSpeed() - speed, -t.acceleration() / 20, t.acceleration() / 20);
        f.putDouble("speed", speed);
        Vec2 push = Currents.at(level, f.getDouble("x"), f.getDouble("z"), true)
                .add(Currents.wander(f.getLong("flight"), ticks / 20.0));
        var border = level.getWorldBorder();
        double rad = Math.toRadians(heading);
        f.putDouble("x", Mth.clamp(f.getDouble("x") + (Math.sin(rad) * speed + push.x) / 20,
                border.getMinX() + 16, border.getMaxX() - 16));
        f.putDouble("z", Mth.clamp(f.getDouble("z") + (-Math.cos(rad) * speed + push.y) / 20,
                border.getMinZ() + 16, border.getMaxZ() - 16));
        if (fixing) {
            putFix(f);
        }
        if (ticks % 20 == 0) {
            track(f);
        }
        tardis.setModuleData(MODULE, f);
    }

    static int fixLevel(TardisRecord tardis) {
        return (int) Unlocks.stat(tardis, FIX_STAT);
    }

    /** Takes a position fix: where the ship is at this moment goes on the chart. */
    public static Flight.Outcome fix(TardisRecord tardis) {
        if (!flying(tardis)) {
            return Flight.Outcome.fail("tardis_rb.blind.not_flying", "The TARDIS isn't flying");
        }
        CompoundTag f = tardis.moduleData(MODULE);
        if (fixLevel(tardis) <= 0) {
            if (f.getInt("fixes") <= 0) {
                return Flight.Outcome.fail("tardis_rb.blind.no_fixes", "The position finder is burnt out until you land");
            }
            f.putInt("fixes", f.getInt("fixes") - 1);
        } else if (fixLevel(tardis) == 1 && !f.getBoolean("free")
                && !FlightEnergy.burn(tardis, BlindTuning.get().fixCharge(), false)) {
            return Flight.Outcome.fail("tardis_rb.hop.charge", "Needs %s charge (the TARDIS has %s)",
                    BlindTuning.get().fixCharge(), tardis.charge());
        }
        putFix(f);
        tardis.setModuleData(MODULE, f);
        return new Flight.Outcome(Optional.empty(), Optional.empty());
    }

    private static void putFix(CompoundTag f) {
        f.putDouble("fix_x", f.getDouble("x"));
        f.putDouble("fix_z", f.getDouble("z"));
        f.putInt("fix_ticks", f.getInt("ticks"));
    }

    /** Comes down on the surface under wherever the ship is. With no dry ground near, it stays up. */
    public static Flight.Outcome land(MinecraftServer server, TardisRecord tardis) {
        if (!flying(tardis)) {
            return Flight.Outcome.fail("tardis_rb.blind.not_flying", "The TARDIS isn't flying");
        }
        CompoundTag f = tardis.moduleData(MODULE);
        ServerLevel level = level(server, f);
        Optional<BlockPos> spot = level == null ? Optional.empty() : Floors.land(level, Mth.floor(f.getDouble("x")),
                Mth.floor(f.getDouble("z")), BlindTuning.get().landingRadius(), (int) Unlocks.stat(tardis, FLOOR_STAT));
        if (spot.isEmpty()) {
            return Flight.Outcome.fail("tardis_rb.blind.no_ground", "No dry ground below. Fly on and try again");
        }
        return setDown(server, tardis, level, spot.get(), f);
    }

    /** Gives up and goes back to where it took off, so nobody is ever stranded. */
    public static Flight.Outcome home(MinecraftServer server, TardisRecord tardis) {
        if (!flying(tardis)) {
            return Flight.Outcome.fail("tardis_rb.blind.not_flying", "The TARDIS isn't flying");
        }
        CompoundTag f = tardis.moduleData(MODULE);
        ServerLevel level = level(server, f);
        BlockPos from = BlockPos.of(f.getLong("from"));
        Optional<BlockPos> spot = level == null ? Optional.empty()
                : Landing.find(level, from, 16, 24).or(() -> Floors.land(level, from.getX(), from.getZ(), 48, 0));
        if (spot.isEmpty()) {
            return Flight.Outcome.fail("tardis_rb.hop.no_space", "There is nowhere to land near there");
        }
        return setDown(server, tardis, level, spot.get(), f);
    }

    private static Flight.Outcome setDown(MinecraftServer server, TardisRecord tardis, ServerLevel level, BlockPos spot,
            CompoundTag f) {
        track(f);
        chart(tardis, level, f);
        tardis.setModuleData(MODULE, new CompoundTag());
        // through space only: the console's time controls don't send this flight's crew into the past
        CompoundTag present = new CompoundTag();
        present.putBoolean("present", true);
        tardis.setModuleData(TimeTravel.TARGET, present);
        GlobalPos landed = Flight.setDown(server, tardis,
                GlobalPos.of(level.dimension(), BlockPos.of(f.getLong("from"))), level, spot,
                Direction.from2DDataValue(f.getInt("facing")), 0, HISTORY);
        TimeTravel.clearTarget(tardis);
        return new Flight.Outcome(Optional.empty(), Optional.of(landed));
    }

    private static ServerLevel level(MinecraftServer server, CompoundTag f) {
        ResourceLocation id = ResourceLocation.tryParse(f.getString("dimension"));
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    // ---- the chart ----

    /** Adds where the ship is to the flight's track (x, z pairs), thinned out when it gets long. */
    private static void track(CompoundTag f) {
        int[] old = f.getIntArray("track");
        int every = Math.max(1, f.getInt("track_every"));
        int seconds = f.getInt("ticks") / 20;
        if (seconds % every != 0) {
            return;
        }
        if (old.length >= MAX_TRACK * 2) {
            int[] half = new int[old.length / 4 * 2];
            for (int i = 0; i + 1 < half.length; i += 2) {
                half[i] = old[i * 2];
                half[i + 1] = old[i * 2 + 1];
            }
            old = half;
            f.putInt("track_every", every * 2);
        }
        int[] now = Arrays.copyOf(old, old.length + 2);
        now[old.length] = Mth.floor(f.getDouble("x"));
        now[old.length + 1] = Mth.floor(f.getDouble("z"));
        f.putIntArray("track", now);
    }

    /** After landing: everything in a circle round the ship's path is charted (like fog of war clearing),
     * and the real track is kept to look back at. */
    private static void chart(TardisRecord tardis, ServerLevel level, CompoundTag f) {
        BlindTuning t = BlindTuning.get();
        CompoundTag chart = tardis.moduleData(CHART);
        Set<Long> cells = charted(tardis, level);
        int[] track = f.getIntArray("track");
        int reach = t.chartRadius() / t.chartCell();
        double radius = (double) t.chartRadius() / t.chartCell();
        for (int i = 0; i + 1 < track.length; i += 2) {
            int[] a = {track[i], track[i + 1]};
            int[] b = i + 3 < track.length ? new int[] {track[i + 2], track[i + 3]} : a;
            // points can be further apart than a square on a long flight
            int steps = 1 + (int) (Math.hypot(b[0] - a[0], b[1] - a[1]) / t.chartCell());
            for (int s = 0; s <= steps; s++) {
                int cx = Math.floorDiv(a[0] + (b[0] - a[0]) * s / steps, t.chartCell());
                int cz = Math.floorDiv(a[1] + (b[1] - a[1]) * s / steps, t.chartCell());
                for (int dx = -reach; dx <= reach; dx++) {
                    for (int dz = -reach; dz <= reach; dz++) {
                        if (dx * dx + dz * dz <= radius * radius) {
                            cells.add(cell(cx + dx, cz + dz));
                        }
                    }
                }
            }
        }
        chart.putLongArray(chartKey(level), cells.stream().mapToLong(Long::longValue).toArray());
        chart.putIntArray("last_track", track);
        chart.putString("last_dimension", level.dimension().location().toString());
        tardis.setModuleData(CHART, chart);
    }

    static Set<Long> charted(TardisRecord tardis, ServerLevel level) {
        return Arrays.stream(tardis.moduleData(CHART).getLongArray(chartKey(level))).boxed()
                .collect(Collectors.toSet());
    }

    /** Squares are kept by their size too, so changing {@code chart_cell} starts a new chart instead of garbling it. */
    private static String chartKey(ServerLevel level) {
        return level.dimension().location() + "@" + BlindTuning.get().chartCell();
    }

    static long cell(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    /** Arrows across and down in one {@link #chartView}. */
    public static final int CHART_WIDE = 41;
    public static final int CHART_HIGH = 31;

    /**
     * The currents round ({@code x}, {@code z}), an arrow every {@code step} blocks: {@code vx}/{@code vz} in
     * hundredths of a block per second, row by row, and which arrows are charted. Uncharted ones leave out the
     * layers that only show once charted.
     */
    public static Optional<CompoundTag> chartView(MinecraftServer server, TardisRecord tardis, double x, double z,
            double step) {
        return chartLevel(server, tardis).map(level -> {
            double gap = Mth.clamp(step, 8, 4096);
            double x0 = Math.floor(Mth.clamp(x, -3e7, 3e7) / gap - CHART_WIDE / 2) * gap;
            double z0 = Math.floor(Mth.clamp(z, -3e7, 3e7) / gap - CHART_HIGH / 2) * gap;
            Set<Long> charted = charted(tardis, level);
            int size = BlindTuning.get().chartCell();
            int[] vx = new int[CHART_WIDE * CHART_HIGH];
            int[] vz = new int[vx.length];
            byte[] known = new byte[vx.length];
            for (int i = 0; i < vx.length; i++) {
                double ax = x0 + i % CHART_WIDE * gap;
                double az = z0 + i / CHART_WIDE * gap;
                boolean k = charted.contains(cell(Math.floorDiv(Mth.floor(ax), size),
                        Math.floorDiv(Mth.floor(az), size)));
                Vec2 v = Currents.at(level, ax, az, k);
                vx[i] = Math.round(v.x * 100);
                vz[i] = Math.round(v.y * 100);
                known[i] = (byte) (k ? 1 : 0);
            }
            CompoundTag out = new CompoundTag();
            out.putDouble("x0", x0);
            out.putDouble("z0", z0);
            out.putDouble("step", gap);
            out.putIntArray("vx", vx);
            out.putIntArray("vz", vz);
            out.putByteArray("known", known);
            return out;
        });
    }

    /** What the pilot's instruments show. Never the real position: only the start and the last fix. */
    public static CompoundTag instruments(MinecraftServer server, TardisRecord tardis) {
        CompoundTag f = tardis.moduleData(MODULE);
        BlindTuning t = BlindTuning.get();
        CompoundTag out = new CompoundTag();
        boolean flying = flying(tardis);
        out.putBoolean("flying", flying);
        out.putLong("charge", tardis.charge());
        out.putLong("charge_cap", Unlocks.chargeCap(tardis));
        out.putInt("notches", t.throttleNotches());
        out.putDouble("full_speed", t.fullSpeed());
        out.putInt("fix_level", fixLevel(tardis));
        Optional<ServerLevel> level = chartLevel(server, tardis);
        level.ifPresent(l -> out.putString("dimension", l.dimension().location().toString()));
        BlockPos start = flying ? BlockPos.of(f.getLong("from"))
                : tardis.location().map(GlobalPos::pos).orElse(BlockPos.ZERO);
        out.putInt("start_x", start.getX());
        out.putInt("start_z", start.getZ());
        if (flying) {
            for (String key : List.of("heading", "ordered", "speed", "fix_x", "fix_z")) {
                if (f.contains(key)) {
                    out.putDouble(key, f.getDouble(key));
                }
            }
            for (String key : List.of("throttle", "ticks", "fixes")) {
                out.putInt(key, f.getInt(key));
            }
            if (f.contains("fix_ticks")) {
                out.putInt("fix_ticks", f.getInt("fix_ticks"));
            }
        } else {
            CompoundTag chart = tardis.moduleData(CHART);
            if (level.isPresent() && chart.getString("last_dimension").equals(out.getString("dimension"))) {
                out.putIntArray("last_track", chart.getIntArray("last_track"));
            }
        }
        return out;
    }

    /** The world the chart is of: the one it flies over, else the one it stands in, if it can fly there. */
    public static Optional<ServerLevel> chartLevel(MinecraftServer server, TardisRecord tardis) {
        return flying(tardis) ? Optional.ofNullable(level(server, tardis.moduleData(MODULE)))
                : tardis.location().map(at -> server.getLevel(at.dimension())).filter(BlindFlight::flyable);
    }

    /** The ship's real position, for tests and admins: the pilot is never told. */
    public static Optional<Vec2> position(TardisRecord tardis) {
        CompoundTag f = tardis.moduleData(MODULE);
        return flying(tardis) ? Optional.of(new Vec2((float) f.getDouble("x"), (float) f.getDouble("z")))
                : Optional.empty();
    }
}
