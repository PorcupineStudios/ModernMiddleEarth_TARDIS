package com.porcupinestudios.lotrport.npc.chase;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Chase events on {@code NeoForge.EVENT_BUS} (Java listeners and KubeJS alike): a chase starting (cancellable), a
 * wave coming out, a runner getting out (or caught, or gone), a bridge parting, the chase ending. Music, quests and
 * achievements hang off these.
 */
public abstract class ChaseEvent extends Event {
    /** Base for the events about one chase. */
    public abstract static class Of extends ChaseEvent {
        private final Chase chase;

        protected Of(Chase chase) {
            this.chase = chase;
        }

        public Chase chase() {
            return chase;
        }
    }

    /** About to start; cancel to keep it from starting. {@code reason}: "command", "alarm", "after_boss", ... */
    public static final class Start extends Of implements ICancellableEvent {
        private final String reason;

        public Start(Chase chase, String reason) {
            super(chase);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    /** A wave is coming out ({@code size} goblins). */
    public static final class Wave extends Of {
        private final int size;

        public Wave(Chase chase, int size) {
            super(chase);
            this.size = size;
        }

        public int size() {
            return size;
        }
    }

    /** A runner is out of it: {@code ESCAPED}, {@code CAUGHT} (died) or {@code LEFT} (logged out, changed world). */
    public static final class RunnerOut extends Of {
        private final UUID player;
        private final Chase.RunnerState state;

        public RunnerOut(Chase chase, UUID player, Chase.RunnerState state) {
            super(chase);
            this.player = player;
            this.state = state;
        }

        public UUID player() {
            return player;
        }

        public Chase.RunnerState state() {
            return state;
        }
    }

    /** Over. */
    public static final class End extends Of {
        private final Chase.Outcome outcome;

        public End(Chase chase, Chase.Outcome outcome) {
            super(chase);
            this.outcome = outcome;
        }

        public Chase.Outcome outcome() {
            return outcome;
        }
    }

    /** A bridge parted (by a chase or the command): the blocks it was. */
    public static final class BridgeCut extends ChaseEvent {
        private final ServerLevel level;
        private final List<BlockPos> blocks;

        public BridgeCut(ServerLevel level, List<BlockPos> blocks) {
            this.level = level;
            this.blocks = List.copyOf(blocks);
        }

        public ServerLevel level() {
            return level;
        }

        public List<BlockPos> blocks() {
            return blocks;
        }
    }
}
