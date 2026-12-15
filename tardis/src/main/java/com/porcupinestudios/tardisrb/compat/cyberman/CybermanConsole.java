package com.porcupinestudios.tardisrb.compat.cyberman;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.console.ConsoleControls;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.OptionalLong;
import com.sapphic.zetaverse.cybus.mod.api.flight.TardisFlightEvents;
import com.sapphic.zetaverse.cybus.mod.tardis.FlightProcedure;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDimensions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisFlightProcedure;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisManualFlight;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisNavigation;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Our console drives The Cyberman Mod's flight (phase 3, docs/plans/cyberman-addon.md; Kayla 2026-12-11: "my ...
 * console controls, their flight and exterior and door logic"). For a TARDIS linked to one of their machines:
 * <ul>
 * <li>the take-off lever ({@code jump}/{@code hop}) aims as our console always does ({@link ConsoleControls#aim}), sets
 * that as their destination and starts their pre-flight checklist; while their checklist runs it is their throttle;
 * <li>while their checklist runs, a control with a flight role (data {@code tardis/cyberman_roles/*.json}:
 * {@code {"roles": {"tardis_rb:drift_lever": "cybermanmod:flight_drift_lever", ...}}}) presses that role instead of
 * doing its own job, so their checklist, hull damage and crashes run unchanged;
 * <li>the door control opens and shuts their door;
 * <li>the flight yoke and thrusters start their manual flight ({@link #fly});
 * <li>our own phase control is refused: their flight moves the box.
 * </ul>
 * Everything else (coordinates, destination dial, time controls, rooms) is our console's own and works as always.
 */
final class CybermanConsole {

    private static final ResourceLocation PREPARE = TardisFlightEvents.id("prepare_flight");
    private static final Set<String> TAKE_OFF = Set.of("jump", "hop");
    /** Our controls for flying the box by hand: they seat the crew member in their flying box. */
    private static final Set<String> MANUAL = Set.of("pilot", "thrusters");
    private static final Set<String> OUR_FLIGHT = Set.of("phase");

    private static volatile Map<ResourceLocation, ResourceLocation> roles = Map.of();

    private CybermanConsole() {}

    static void register() {
        ConsoleControls.addRoute(CybermanConsole::use);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Loader()));
    }

    static Optional<Component> use(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console,
            ResourceLocation control, String action, Optional<ServerPlayer> player) {
        Optional<TardisSavedData.Machine> found = CybermanLink.machine(server, tardis);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        TardisSavedData.Machine m = found.get();
        CybermanLink.rememberConsole(tardis, console.getBlockPos());
        FlightProcedure f = m.procedure;
        boolean checklist = f.active && !f.complete && f.event != null;
        ResourceLocation role = roles.containsKey(control) ? roles.get(control)
                : TAKE_OFF.contains(action) ? throttleId() : null;
        if (checklist && role != null) {
            if (player.isEmpty()) {
                return Optional.of(Component.translatableWithFallback("tardis_rb.cyberman.crew_only",
                        "Only a crew member at the console can do that"));
            }
            if (!TardisFlightProcedure.press(player.get(), m, role)) {
                return Optional.of(Component.translatableWithFallback("tardis_rb.cyberman.wrong_control",
                        "Not that one! %s", pending(server, m)));
            }
            return Optional.of(pending(server, m));
        }
        if (ConsoleControls.isRole(action)) {
            return Optional.of(check(server, m, control, player));
        }
        if (TAKE_OFF.contains(action)) {
            return Optional.of(takeOff(server, tardis, console, m, player));
        }
        if (action.equals("door")) {
            try {
                TardisService.open(server, m, !m.open);
                return Optional.of(Component.literal(m.open ? "Doors open" : "Doors shut"));
            } catch (IllegalStateException e) {
                return Optional.of(Component.literal(e.getMessage()));
            }
        }
        if (MANUAL.contains(action)) {
            return Optional.of(fly(server, m, player));
        }
        if (OUR_FLIGHT.contains(action)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.cyberman.not_here",
                    "This TARDIS flies by its checklist: use the take-off lever"));
        }
        return Optional.empty();
    }

    /** Sets their destination from our console and starts their pre-flight checklist (what their throttle does). */
    static Component takeOff(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console,
            TardisSavedData.Machine m, Optional<ServerPlayer> player) {
        if (m.travelling() || m.procedure.active) {
            return Component.translatableWithFallback("tardis_rb.cyberman.busy", "The TARDIS is already flying");
        }
        if (console.handbrake()) {
            return Component.translatableWithFallback("tardis_rb.console.handbrake_on", "Handbrake on");
        }
        Optional<ConsoleControls.Aim> aim = ConsoleControls.aim(server, tardis, console, player);
        if (aim.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.console.nowhere", "The TARDIS isn't standing anywhere");
        }
        // the last destination set wins (CybermanCourse): one typed on their monitor since our controls last moved
        // is kept, else our controls' aim (with the ground found, which following the controls never loads)
        CybermanCourse.Course course;
        if (CybermanCourse.theirsIsNewer(tardis, m)) {
            course = CybermanCourse.Course.of(m).orElseThrow();
        } else {
            course = CybermanCourse.ours(server, tardis, console, m, player, true).orElse(null);
            if (course == null) {
                return Component.translatableWithFallback("tardis_rb.cyberman.no_world", "That world can't be reached");
            }
            CybermanCourse.remember(tardis, course);
        }
        ServerLevel to = server.getLevel(course.dimension());
        if (to == null || TardisDimensions.isInterior(course.dimension())) {
            return Component.translatableWithFallback("tardis_rb.cyberman.no_world", "That world can't be reached");
        }
        // time travel: the moment our time controls aim at is fixed now; their box lands in that moment's past world
        // (or the present when they aim at it), and the crew follow on arrival (CybermanLink.sync)
        TimeTravel.fixTarget(server, tardis);
        to = TimeTravel.landingLevel(server, tardis, to, OptionalLong.empty());
        m.selectedDimension = to.dimension();
        m.selectedPos = course.pos();
        m.selectedHeading = course.heading();
        if (!to.dimension().equals(course.dimension())) {
            // flying to a past world: what we wrote is still the present course, so the next press doesn't think
            // their side changed it
            CybermanCourse.remember(tardis, new CybermanCourse.Course(to.dimension(), course.pos(), course.heading()));
        }
        ServerLevel inside = server.getLevel(m.interiorDimension);
        TardisFlightEvents.Definition def = TardisFlightProcedure.definition(inside, m, PREPARE);
        if (def == null) {
            return Component.literal("No pre-flight checklist");
        }
        m.procedure.reset();
        m.procedure.crashed = false;
        m.procedure.active = true;
        m.procedure.preparing = true;
        m.procedure.start(def);
        TardisSavedData.get(server).setDirty();
        CybermanLink.holdDestination(server, m);
        CybermanVortex.plan(server, tardis, aim.get(), player);
        return pending(server, m);
    }

    /**
     * Kayla 2026-12-11: "make sure my controls hook into their mod's flight". The flight yoke (and the thrusters switch)
     * start their manual flight, as their manual flight panel does: the box lifts off as their flying entity with the
     * crew member riding it, steered and landed by their flight keys. Their checks run unchanged (doors shut first,
     * hull, companion permissions, room to lift off).
     */
    static Component fly(MinecraftServer server, TardisSavedData.Machine m, Optional<ServerPlayer> player) {
        if (player.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.cyberman.crew_only",
                    "Only a crew member at the console can do that");
        }
        ServerPlayer p = player.get();
        if (m.travelling() || m.procedure.active || m.hasPendingManualPilot()) {
            return Component.translatableWithFallback("tardis_rb.cyberman.busy", "The TARDIS is already flying");
        }
        if (m.procedure.hull < 20) {
            return Component.translatableWithFallback("tardis_rb.cyberman.hull", "The hull needs repairs first");
        }
        if (!TardisNavigation.allowed(p, m, p.blockPosition())) {
            return Component.translatableWithFallback("tardis_rb.cyberman.not_allowed",
                    "You aren't allowed to fly this TARDIS");
        }
        TardisManualFlight.start(p, m);
        if (p.getUUID().equals(m.manualPilot)) {
            return Component.translatableWithFallback("tardis_rb.cyberman.piloting", "Flying by hand");
        }
        if (m.hasPendingManualPilot()) {
            return Component.translatableWithFallback("tardis_rb.cyberman.doors_first",
                    "Shutting the doors, then off we go");
        }
        return Component.translatableWithFallback("tardis_rb.cyberman.no_lift",
                "The TARDIS can't lift off where it stands");
    }

    /**
     * A flight-check control (drift, vector, stabiliser, regulators) used when no checklist waits. Like their console's
     * stabiliser, ours takes an iron ingot to patch the hull 10 while the box stands (their hull is our health share,
     * CybermanHull); the amount is theirs, so both consoles repair alike.
     */
    private static Component check(MinecraftServer server, TardisSavedData.Machine m, ResourceLocation control,
            Optional<ServerPlayer> player) {
        boolean stabiliser = FlightRole.STABILISER.equals(roles.get(control));
        if (stabiliser && player.isPresent() && player.get().getMainHandItem().is(Items.IRON_INGOT)
                && !m.travelling() && !m.procedure.active) {
            if (m.procedure.hull >= 100) {
                return Component.translatableWithFallback("tardis_rb.cyberman.hull_whole", "The hull is whole");
            }
            ServerPlayer p = player.get();
            if (!p.getAbilities().instabuild) {
                p.getMainHandItem().shrink(1);
            }
            m.procedure.hull = Math.min(100, m.procedure.hull + 10);
            TardisSavedData.get(server).setDirty();
            return Component.translatableWithFallback("tardis_rb.cyberman.hull_patched", "Hull patched: %s%%",
                    m.procedure.hull);
        }
        return Component.translatableWithFallback("tardis_rb.console.no_check", "No flight check is waiting");
    }

    /** Their flight controls that our controls stand for, by name. */
    static final class FlightRole {
        static final ResourceLocation STABILISER = TardisFlightEvents.id("flight_stabilizer_comparator");

        private FlightRole() {}
    }

    /** "Next: <our control>, <our control>, ..." for the checklist step their flight is waiting on. */
    private static Component pending(MinecraftServer server, TardisSavedData.Machine m) {
        FlightProcedure f = m.procedure;
        if (!f.active || f.event == null) {
            return Component.translatableWithFallback("tardis_rb.cyberman.under_way", "Under way");
        }
        TardisFlightEvents.Definition def = TardisFlightProcedure.definition(server.getLevel(m.interiorDimension), m,
                f.event);
        if (def == null || f.complete) {
            return Component.translatableWithFallback("tardis_rb.cyberman.under_way", "Under way");
        }
        Map<ResourceLocation, ResourceLocation> byRole = new HashMap<>();
        new java.util.TreeMap<>(roles).forEach((ours, theirs) -> byRole.putIfAbsent(theirs, ours));
        byRole.putIfAbsent(throttleId(), TardisRB.id("demat_lever"));
        MutableComponent names = Component.empty();
        for (ResourceLocation r : f.pending(def)) {
            if (!names.getSiblings().isEmpty()) {
                names.append(", ");
            }
            ResourceLocation ours = byRole.get(r);
            names.append(ours == null ? Component.literal(r.getPath().replace('_', ' '))
                    : Component.translatableWithFallback("tardis_rb.control." + ours.getPath(),
                            ours.getPath().replace('_', ' ')));
        }
        return Component.translatableWithFallback("tardis_rb.cyberman.next", "Checklist: %s", names);
    }

    /** Our control that stands for one of their regulator roles, for tests and help text. */
    static Optional<ResourceLocation> ourControl(ResourceLocation role) {
        return roles.entrySet().stream().filter(e -> e.getValue().equals(role)).map(Map.Entry::getKey).sorted()
                .findFirst();
    }

    private static ResourceLocation throttleId() {
        return TardisFlightEvents.id("flight_throttle_lever");
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "tardis/cyberman_roles");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller p) {
            Map<ResourceLocation, ResourceLocation> next = new HashMap<>();
            files.forEach((file, json) -> {
                try {
                    var obj = GsonHelper.getAsJsonObject(GsonHelper.convertToJsonObject(json, file.toString()), "roles");
                    obj.entrySet().forEach(e -> next.put(ResourceLocation.parse(e.getKey()),
                            ResourceLocation.parse(e.getValue().getAsString())));
                } catch (RuntimeException e) {
                    TardisRB.LOG.warn("Bad Cyberman flight roles file {}: {}", file, e.getMessage());
                }
            });
            roles = Map.copyOf(next);
        }
    }
}
