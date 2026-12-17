package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.door.Windows;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import net.minecraft.core.BlockPos;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import qouteall.imm_ptl.core.portal.Portal;

/** The see-through door (Immersive Portals): the turn through the doorway and a real two-way portal pair. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DoorTests {
    private DoorTests() {}

    private static boolean close(Vec3 a, Vec3 b) {
        return a.distanceTo(b) < 1e-3;
    }

    @GameTest(template = "platform")
    public static void theDoorwayTurnsTheViewAndLinksBothWays(GameTestHelper helper) {
        // looking into a box that faces east (westward) must come out looking south, into the console room
        Vec3 in = Doors.rotation(Direction.EAST, Direction.SOUTH).rotate(new Vec3(-1, 0, 0));
        helper.assertTrue(close(in, new Vec3(0, 0, 1)), "east box -> south room turns the view to " + in);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Vec3 w = Doors.axisW(d);
            Vec3 normal = w.cross(new Vec3(0, 1, 0));
            helper.assertTrue(close(normal, Vec3.atLowerCornerOf(d.getNormal())), d + ": width axis gives " + normal);
            Vec3 turned = Doors.rotation(d, Direction.SOUTH).rotate(Vec3.atLowerCornerOf(d.getOpposite().getNormal()));
            helper.assertTrue(close(turned, new Vec3(0, 0, 1)), d + ": looking in comes out as " + turned);
        }

        Doors.Side a = new Doors.Side(helper.absoluteVec(new Vec3(3, 3, 2.5)), Direction.EAST);
        Doors.Side b = new Doors.Side(helper.absoluteVec(new Vec3(10, 3, 2.5)), Direction.SOUTH);
        Optional<Portal[]> pair = Doors.link(helper.getLevel(), a, helper.getLevel(), b);
        helper.assertTrue(pair.isPresent(), "no portals were made");
        Portal there = pair.get()[0];
        Portal back = pair.get()[1];
        helper.assertTrue(there.isAlive() && back.isAlive(), "a portal isn't in the world");
        helper.assertTrue(close(there.transformPoint(a.center()), b.center()), "the doorway leads to "
                + there.transformPoint(a.center()));
        helper.assertTrue(close(there.getNormal(), new Vec3(1, 0, 0)), "the box portal faces " + there.getNormal());
        helper.assertTrue(close(there.transformLocalVec(new Vec3(-1, 0, 0)), new Vec3(0, 0, 1)),
                "walking in comes out going " + there.transformLocalVec(new Vec3(-1, 0, 0)));
        helper.assertTrue(close(back.transformPoint(b.center()), a.center()), "the way back leads to "
                + back.transformPoint(b.center()));
        helper.assertTrue(Doors.TAG.equals(there.portalTag) && Doors.TAG.equals(back.portalTag), "portals not tagged");
        there.discard();
        back.discard();
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void exteriorWindowsLookOutOfTheMatchingSide(GameTestHelper helper) {
        // the room's door wall (windows facing north, like the door) looks out of the box's front; the far wall out of
        // its back; a window on the west wall (facing east) looks out of the box's left side
        Direction in = Direction.NORTH;
        helper.assertTrue(Windows.outward(Direction.NORTH, in, Direction.EAST) == Direction.EAST, "door wall");
        helper.assertTrue(Windows.outward(Direction.SOUTH, in, Direction.EAST) == Direction.WEST, "far wall");
        helper.assertTrue(Windows.outward(Direction.EAST, in, Direction.EAST) == Direction.SOUTH, "west wall");
        helper.assertTrue(Windows.outward(Direction.WEST, in, Direction.SOUTH) == Direction.EAST, "east wall, box south");

        BlockPos window = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos box = helper.absolutePos(new BlockPos(8, 1, 2));
        Portal view = Windows.view(helper.getLevel(), window, Direction.EAST, helper.getLevel(), box, Direction.NORTH, 0);
        helper.assertTrue(view != null && view.isAlive(), "no view was made");
        var t = TardisContent.tuning().door().windows();
        Direction look = Windows.outward(Direction.EAST, TardisContent.tuning().door().interiorFacing(),
                Direction.NORTH);
        Vec3 dest = Vec3.atBottomCenterOf(box).add(0, t.height(), 0)
                .add(Vec3.atLowerCornerOf(look.getNormal()).scale(t.out()));
        helper.assertTrue(close(view.getDestPos(), dest), "the window looks out from " + view.getDestPos());
        helper.assertTrue(close(view.getNormal(), new Vec3(1, 0, 0)), "the view faces " + view.getNormal());
        helper.assertTrue(close(view.transformLocalVec(new Vec3(-1, 0, 0)), Vec3.atLowerCornerOf(look.getNormal())),
                "looking in comes out looking " + view.transformLocalVec(new Vec3(-1, 0, 0)));
        helper.assertTrue(!view.isTeleportable() && Windows.TAG.equals(view.portalTag), "the view can be walked through");
        view.discard();
        // the box has two windows a side: a room window right of its wall's middle looks out of the right-hand one
        Vec3 middle = Vec3.atCenterOf(window).add(0, 0, 3);   // facing east, you look west: right is north
        helper.assertTrue(Windows.side(window, Direction.EAST, middle) == 1, "a window right of the middle");
        helper.assertTrue(Windows.side(window, Direction.EAST, Vec3.atCenterOf(window)) == 0, "a middle window");
        Portal right = Windows.view(helper.getLevel(), window, Direction.EAST, helper.getLevel(), box,
                Direction.NORTH, 1);
        Vec3 shift = right.getDestPos().subtract(dest);
        helper.assertTrue(close(shift, Doors.axisW(look.getOpposite()).scale(t.spread())),
                "the right-hand window looks out from " + shift + " off the middle");
        right.discard();
        helper.succeed();
    }
}
