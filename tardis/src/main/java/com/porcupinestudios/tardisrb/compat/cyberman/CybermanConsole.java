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
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Our console drives The Cyberman Mod's flight (phase 3, docs/plans/cyberman-addon.md; Kayla 2026-12-11: "my ...
 * console controls, their flight and exterior and door logic"). For a TARDIS linked to one of their machines:
 * <ul>
 * <li>the take-off lever ({@code jump}/{@code hop}) aims as our console always does ({@link ConsoleControls#aim}), sets
 * that as their destination and starts their pre-flight checklist; while their checklist runs it is their throttle;
 * <li>while their checklist runs, a control with a flight role (data {@code tardis/cyberman_roles/*.json}:
 * {@code {"roles": {"tardis_rb:handbrake": "cybermanmod:flight_regulator_alpha", ...}}}) presses that role instead of
 * doing its own job, so their checklist, hull damage and crashes run unchanged;
 * <li>the door control opens and shuts their door;
 * <li>our own ways of moving the box (phase, thrusters, piloting) are refused: their flight moves it.
 * </ul>
 * Everything else (coordinates, destination dial, time controls, rooms) is our console's own and works as always.
 */
final class CybermanConsole {

    private static final ResourceLocation PREPARE = TardisFlightEvents.id("prepare_flight");
    private static final Set<String> TAKE_OFF = Set.of("jump", "hop");
    private static final Set<String> OUR_FLIGHT = Set.of("phase", "thrusters", "pilot");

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
        ResourceLocation role = TAKE_OFF.contains(action) ? throttleId()
                : roles.get(control);
        if (checklist && role != null) {
            if (player.isEmpty()) {
                return Optional.of(Component.literal("Only a crew member at the console can do that"));
            }
            TardisFlightProcedure.press(player.get(), m, role);
            return Optional.of(pending(server, m));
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
        ServerLevel to = server.getLevel(aim.get().dimension());
        if (to == null || TardisDimensions.isInterior(aim.get().dimension())) {
            return Component.translatableWithFallback("tardis_rb.cyberman.no_world", "That world can't be reached");
        }
        // time travel: the moment our time controls aim at is fixed now; their box lands in that moment's past world
        // (or the present when they aim at it), and the crew follow on arrival (CybermanLink.sync)
        TimeTravel.fixTarget(server, tardis);
        to = TimeTravel.landingLevel(server, tardis, to, OptionalLong.empty());
        m.selectedDimension = to.dimension();
        m.selectedPos = aim.get().pos().immutable();
        m.selectedHeading = aim.get().facing().map(d -> d.toYRot()).orElse(m.heading);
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
        roles.forEach((ours, theirs) -> byRole.putIfAbsent(theirs, ours));
        byRole.put(throttleId(), TardisRB.id("demat_lever"));
        List<ResourceLocation> left = f.pending(def);
        String names = left.stream().map(r -> byRole.getOrDefault(r, r).getPath().replace('_', ' '))
                .collect(Collectors.joining(", "));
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
