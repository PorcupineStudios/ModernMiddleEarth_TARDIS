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

    default Port port(String id) {
        for (Port p : ports()) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }
}
