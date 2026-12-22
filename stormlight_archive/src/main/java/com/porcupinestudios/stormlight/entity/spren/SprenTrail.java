package com.porcupinestudios.stormlight.entity.spren;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Where a spren's Roshar form has been lately and how still it is, kept on the client: comet tails, the vine a
 * cultivationspren leaves behind it, the light that grows from a mistspren at rest.
 */
public final class SprenTrail {
    /** A place it was, and the tick it was there. */
    public record Mark(Vec3 at, int tick) {
    }

    private static final int KEEP_TICKS = 50;
    private static final double SPACING = 0.12;

    private final Deque<Mark> marks = new ArrayDeque<>(); // newest first
    private float still;
    private float stillBefore;
    private Direction surface = Direction.UP;

    void tick(Vec3 at, int tick, double moved, Direction on) {
        surface = on;
        stillBefore = still;
        still = moved > 0.02 ? Math.max(0, still - 0.12f) : Math.min(1, still + 0.04f);
        Mark last = marks.peekFirst();
        if (last != null && last.at.distanceToSqr(at) > 16 * 16) {
            marks.clear(); // it jumped to its Radiant's side
            last = null;
        }
        if (last == null || last.at.distanceToSqr(at) > SPACING * SPACING) {
            marks.addFirst(new Mark(at, tick));
        }
        while (!marks.isEmpty() && tick - marks.peekLast().tick > KEEP_TICKS) {
            marks.removeLast();
        }
    }

    /** Newest first. */
    public Iterable<Mark> marks() {
        return marks;
    }

    /** The way the surface it lies on faces: up on the ground, sideways on a wall. */
    public Direction surface() {
        return surface;
    }

    /** 0 on the move, 1 after a second at rest. */
    public float still(float partial) {
        return stillBefore + (still - stillBefore) * partial;
    }
}
