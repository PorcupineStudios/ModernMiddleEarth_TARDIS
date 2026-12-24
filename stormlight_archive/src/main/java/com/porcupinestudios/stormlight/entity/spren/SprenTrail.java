package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.ringbearer.api.navigation.FaceWalk;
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
    private static final double FULL_SPEED = 0.28; // blocks a tick at which its flames stream straight back

    private final Deque<Mark> marks = new ArrayDeque<>(); // newest first
    private float still;
    private float stillBefore;
    private Direction surface = Direction.UP;
    private Vec3 flow = Vec3.ZERO;
    private Vec3 flowBefore = Vec3.ZERO;
    private double walked;
    private double walkedBefore;
    private Direction laid = Direction.UP;
    private Vec3 across = new Vec3(1, 0, 0);

    void tick(Vec3 at, int tick, Vec3 went, Direction on) {
        surface = on;
        double moved = went.length();
        flowBefore = flow;
        Vec3 blown = moved > 4 ? Vec3.ZERO : went.scale(-1 / FULL_SPEED);
        blown = blown.lengthSqr() > 1 ? blown.normalize() : blown;
        flow = flow.add(blown.subtract(flow).scale(0.2));
        walkedBefore = walked;
        walked += Math.min(moved, 0.5);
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

    /** The way the air streams past it: nothing at rest, 1 long at speed. */
    public Vec3 flow(float partial) {
        return flowBefore.add(flow.subtract(flowBefore).scale(partial));
    }

    /** How far it has gone in all, in blocks. */
    public double walked(float partial) {
        return walkedBefore + (walked - walkedBefore) * partial;
    }

    /** A direction along the face it is drawn on that goes round edges with it, so a figure does not spin at a corner. */
    public Vec3 across(Direction face) {
        if (face != laid) {
            across = FaceWalk.turned(across, laid, face);
            laid = face;
        }
        return across;
    }

    /** 0 on the move, 1 after a second at rest. */
    public float still(float partial) {
        return stillBefore + (still - stillBefore) * partial;
    }
}
