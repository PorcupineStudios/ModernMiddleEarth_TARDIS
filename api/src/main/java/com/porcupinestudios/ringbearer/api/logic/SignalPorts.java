package com.porcupinestudios.ringbearer.api.logic;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;

/**
 * What a block opens to wires: named ports that give a value out or take one in. Give your block this capability
 * ({@link #BLOCK}) and the wiring tool finds its ports; the wiring calls {@link #read} and {@link #write}, and only
 * writes when a value changed. A port whose wire was cut is written {@link Signal#NONE}, which it should treat as 0 or
 * off, unless it {@link Port#keeps}.
 */
public interface SignalPorts {
    BlockCapability<SignalPorts, Void> BLOCK = BlockCapability.createVoid(RingBearerApi.id("signal_ports"),
            SignalPorts.class);

    /**
     * One port. {@code at} is its middle in the block (0 to 1 a side; ports of a machine several blocks big may lie
     * outside that), {@code side} the way a wire leaves it, {@code row} the way a row of ports beside it runs, so that
     * their wires can fan out without touching. An input that {@code keeps} is "set": it holds its last value when its
     * wire is cut, until a new one arrives.
     */
    record Port(String id, Component name, Signal kind, boolean output, Vec3 at, Direction side, Direction.Axis row,
            boolean keeps) {
        public Port(String id, Component name, Signal kind, boolean output, Vec3 at, Direction side,
                Direction.Axis row) {
            this(id, name, kind, output, at, side, row, false);
        }

        /** A port on its own. */
        public Port(String id, Component name, Signal kind, boolean output, Vec3 at, Direction side) {
            this(id, name, kind, output, at, side, side.getAxis() == Direction.Axis.X ? Direction.Axis.Z
                    : Direction.Axis.X);
        }
    }

    List<Port> ports();

    double read(String port);

    void write(String port, double value);

    /** Told when a strand of this kind is wired to a port, so a socket that can change its kind may follow it. */
    default void wired(String port, Signal strand) {}

    /** The block the ports belong to, when several blocks answer for one machine. */
    default BlockPos home(BlockPos clicked) {
        return clicked;
    }

    // ------------------------------------------------------------------ buses: many strands between two machines at once

    /**
     * Every machine that a bus plugged into this one reaches: only itself, or everything it is joined to (consoles side
     * by side, the parts of an engine), itself included.
     */
    default List<BlockPos> bank(BlockPos home) {
        return List.of(home);
    }

    /** Whether buses only meet here and go on to each other's machines. */
    default boolean hub() {
        return false;
    }

    /**
     * Whether nobody has named or used this port yet. A bus joins ports of the same name; one with no match goes to a
     * blank port, which then takes its name and kind through {@link #adopt}.
     */
    default boolean blank(String port) {
        return false;
    }

    /** A bus gives a {@link #blank} port the name and kind of what is at its other end (or a new name later on). */
    default void adopt(String port, Component name, Signal kind) {}

    /**
     * Whether this output is a control's: it has no name of its own, only the line that starts at it has. While the
     * line has none ({@link #blank}) a bus may take it to any blank input, and names neither of the two.
     */
    default boolean line(String output) {
        return false;
    }

    /** Whether a player picked by hand what this port is joined to, so that a bus leaves it as it is. */
    default boolean chosen(String port) {
        return false;
    }

    /** A player joined this port to the one called {@code other} by hand, or took it off again (null). */
    default void choose(String port, Component other) {}

    /** The side a player chose for buses to leave this machine from, or null for whichever is best. */
    default Direction exit() {
        return null;
    }

    // ------------------------------------------------------------------ pointing and inspecting

    /** The port a player means by clicking here (0 to 1 a side), or null for the nearest one. */
    default Port pointed(Vec3 at) {
        return null;
    }

    /** Where a port shows itself to the player: its control on top of a console, or else where its wire ends. */
    default Vec3 face(Port port) {
        return port.at();
    }

    /** The dye colour (0 to 15) a player gave this port, which its strand in a bus takes on, or -1. */
    default int color(String port) {
        return -1;
    }

    /** The outputs that carry on, unchanged, what comes in here (a splitter's), so that a signal can be followed. */
    default List<String> onward(String input) {
        return List.of();
    }

    default Port port(String id) {
        for (Port p : ports()) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }
}
