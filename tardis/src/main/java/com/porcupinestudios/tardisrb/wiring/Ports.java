package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the ports of a block. A machine opens its own ({@link SignalPorts#BLOCK}); any other block that gives redstone
 * power (a lever, a button, a detector) counts as one output, so a wire can start straight from it.
 */
public final class Ports {
    public static final String REDSTONE = "redstone";

    private Ports() {}

    /** The ports a block opens, or null. Works on both sides. */
    public static SignalPorts of(Level level, BlockPos pos) {
        SignalPorts own = level.getCapability(SignalPorts.BLOCK, pos, null);
        if (own != null) {
            return own;
        }
        BlockState state = level.getBlockState(pos);
        return state.isSignalSource() && !state.isAir() ? new Redstone(level, pos, state) : null;
    }

    /** The port nearest to where the player points, among those that can be the other end of a wire. */
    public static SignalPorts.Port aim(SignalPorts ports, BlockPos home, Vec3 at, Boolean output) {
        SignalPorts.Port best = ports.pointed(at.subtract(Vec3.atLowerCornerOf(home)));
        if (best != null) {
            return output == null || best.output() == output ? best : null;
        }
        double near = Double.MAX_VALUE;
        for (SignalPorts.Port p : ports.ports()) {
            double d = p.at().add(Vec3.atLowerCornerOf(home)).distanceToSqr(at);
            if ((output == null || p.output() == output) && d < near) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** What a block that knows nothing of wires gives: the strongest redstone signal on any of its sides. */
    private record Redstone(Level level, BlockPos pos, BlockState state) implements SignalPorts {
        @Override
        public List<Port> ports() {
            boolean plain = state.hasProperty(BlockStateProperties.POWERED);
            Vec3 middle = state.getShape(level, pos).isEmpty() ? new Vec3(0.5, 0.5, 0.5)
                    : state.getShape(level, pos).bounds().getCenter();
            return List.of(new Port(REDSTONE, state.getBlock().getName(), plain ? Signal.SWITCH : Signal.LEVEL, true,
                    middle, Direction.DOWN));
        }

        @Override
        public double read(String port) {
            int power = 0;
            for (Direction d : Direction.values()) {
                power = Math.max(power, state.getSignal(level, pos, d));
            }
            return ports().get(0).kind() == Signal.SWITCH ? (power > 0 ? 1 : 0) : power;
        }

        @Override
        public void write(String port, double value) {}
    }

    public static Component name(Level level, End end) {
        SignalPorts p = of(level, end.pos());
        SignalPorts.Port port = p == null ? null : p.port(end.port());
        return port == null ? Component.translatable("tardis_rb.wire.gone") : port.name();
    }
}
