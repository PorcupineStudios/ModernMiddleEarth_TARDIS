package com.porcupinestudios.tardisrb.client.wiring;

import com.porcupinestudios.tardisrb.wiring.Bus;
import com.porcupinestudios.tardisrb.wiring.Wire;
import com.porcupinestudios.tardisrb.wiring.WirePath;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * The open casing of a {@link Bus}: a floor and two walls in every block it goes through, a strap over each straight one
 * and a plug at each end. Its colour tells the tier.
 */
final class Casing {
    private static final double PX = WirePath.PX;
    private static final double WALL = 0.5 * PX;
    private static final double FLOOR = 0.45 * PX;

    interface Out {
        /** Two corners of a box, what it is made of and the block whose light it takes. */
        void box(Vec3 a, Vec3 b, Boxes.Skin skin, int tint, BlockPos cell);
    }

    private final Bus bus;
    private final Out out;
    private final int tint;
    private BlockPos cell;
    private Vec3 ground;
    private Vec3 up;

    private Casing(Bus bus, Out out) {
        this.bus = bus;
        this.out = out;
        tint = tint(bus.size());
    }

    /** Copper, bronze, brass, then steel: how many lines a bus holds can be told from afar. */
    static int tint(int size) {
        return size <= 4 ? 0xFFE59B78 : size <= 8 ? 0xFFC79A66 : size <= 16 ? 0xFFF7C76E : 0xFF9FB0C4;
    }

    static void build(Bus bus, Out out) {
        new Casing(bus, out).build();
    }

    private void build() {
        List<Wire.Step> path = bus.path();
        double h = bus.height();
        for (int i = 0; i < path.size(); i++) {
            Wire.Step s = path.get(i);
            Wire.Step before = i == 0 ? null : path.get(i - 1);
            Wire.Step after = i + 1 == path.size() ? null : path.get(i + 1);
            cell = s.cell();
            up = Vec3.atLowerCornerOf(s.face().getOpposite().getNormal());
            ground = Vec3.atCenterOf(cell).subtract(up.scale(0.5));
            // the ways this block is open: back to where it came from and on to where it goes
            Direction back = before != null ? WirePath.arrive(before, s).getOpposite()
                    : bus.head() == s.face() ? null : bus.head();
            Direction on = after != null ? WirePath.leave(s, after) : bus.tail() == s.face() ? null : bus.tail();
            double backTo = before != null && before.cell().equals(cell) ? 0.5 - h : 0.5;
            double onTo = after != null && !after.cell().equals(cell) && after.face() != s.face() ? 0.5 + h : 0.5;
            if (back != null && on == back.getOpposite()) {
                run(on, -backTo, onTo);
                strap(on);
            } else {
                middle(back, on);
                if (back != null) {
                    run(back, bus.half(), backTo);
                }
                if (on != null) {
                    run(on, bus.half(), onTo);
                }
            }
            if (before == null) {
                plug(back);
            }
            if (after == null) {
                plug(on);
            }
        }
    }

    /** A box in this block's own frame: along {@code d}, across it, and up from the surface. */
    private void put(Direction d, double a0, double a1, double c0, double c1, double h0, double h1, Boxes.Skin skin,
            int color) {
        Vec3 way = Vec3.atLowerCornerOf(d.getNormal());
        Vec3 side = up.cross(way);
        out.box(ground.add(way.scale(a0)).add(side.scale(c0)).add(up.scale(h0)),
                ground.add(way.scale(a1)).add(side.scale(c1)).add(up.scale(h1)), skin, color, cell);
    }

    private void run(Direction d, double from, double to) {
        double w = bus.half();
        double h = bus.height();
        put(d, from, to, -w, w, 0, FLOOR, Boxes.Skin.BACK, -1);
        put(d, from, to, -w - WALL, -w, 0, h, Boxes.Skin.CASE, tint);
        put(d, from, to, w, w + WALL, 0, h, Boxes.Skin.CASE, tint);
    }

    /** Where it turns, or ends in the surface itself: a square with walls where it does not go on. */
    private void middle(Direction a, Direction b) {
        double w = bus.half();
        double h = bus.height();
        Direction any = Direction.values()[0];
        for (Direction d : Direction.values()) {
            if (Math.abs(Vec3.atLowerCornerOf(d.getNormal()).dot(up)) < 0.5) {
                any = d;
                if (d != a && d != b) {
                    put(d, w, w + WALL, -w - WALL, w + WALL, 0, h, Boxes.Skin.CASE, tint);
                }
            }
        }
        put(any, -w, w, -w, w, 0, FLOOR, Boxes.Skin.BACK, -1);
    }

    private void strap(Direction d) {
        double w = bus.half() + WALL;
        double h = bus.height();
        double t = 0.4 * PX;
        put(d, -PX, PX, -w - t, -w, 0, h + t, Boxes.Skin.BRACKET, -1);
        put(d, -PX, PX, w, w + t, 0, h + t, Boxes.Skin.BRACKET, -1);
        put(d, -PX, PX, -w, w, h, h + t, Boxes.Skin.BRACKET, -1);
        for (int s = -1; s <= 1; s += 2) {
            double c = s * (w - 0.5 * PX);
            put(d, -0.5 * PX, 0.5 * PX, c - 0.5 * PX, c + 0.5 * PX, h + t, h + 2 * t, Boxes.Skin.COPPER, -1);
        }
    }

    /** The plug on a machine; {@code d} is the way to it, or null when it sits under the end. */
    private void plug(Direction d) {
        double w = bus.half() + WALL + 0.5 * PX;
        double h = bus.height() + 0.5 * PX;
        if (d == null) {
            Direction any = up.y == 0 ? Direction.UP : Direction.NORTH;
            put(any, -w, w, -w, w, h - PX, h, Boxes.Skin.BRACKET, -1);
        } else {
            put(d, 0.5 - 2 * PX, 0.5, -w, w, 0, h, Boxes.Skin.BRACKET, -1);
            put(d, 0.5 - 1.5 * PX, 0.5 - 0.5 * PX, -w - 0.3 * PX, w + 0.3 * PX, 0, h + 0.3 * PX, Boxes.Skin.CASE, tint);
        }
    }
}
