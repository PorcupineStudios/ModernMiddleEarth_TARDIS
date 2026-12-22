package com.porcupinestudios.tardisrb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Side;
import org.junit.jupiter.api.Test;

/** Whatever the seed, a Great Library can be walked through and finished. */
class LibraryPlanTest {
    @Test
    void everyLibraryCanBeFinished() {
        for (long seed = 0; seed < 2000; seed++) {
            LibraryPlan plan = new LibraryPlan(seed, 5 + 2 * (int) (seed % 3), 2 + (int) (seed % 4));
            assertEquals(plan.floors(), plan.volumes().size());
            Cell from = plan.middle(0);
            for (int f = 0; f < plan.floors(); f++) {
                boolean last = f == plan.floors() - 1;
                for (Room r : new Room[] {Room.LIGHTS, Room.NEST, Room.CAMP, Room.NODE, Room.ARCHIVE,
                        last ? Room.RETURNS : Room.STAIRS}) {
                    Cell c = plan.find(f, r).orElseThrow(() -> new AssertionError("no " + r));
                    assertTrue(plan.way(from, c).isPresent(), seed + ": no way to " + r + " on floor " + c.floor());
                }
                Cell shelf = plan.volumes().get(f).cell();
                assertEquals(f, shelf.floor());
                assertEquals(Room.STACKS, plan.room(shelf));
                assertTrue(plan.way(from, shelf).isPresent());
                for (int i = 0; i < plan.size() * plan.size(); i++) {
                    Cell c = new Cell(f, i % plan.size(), i / plan.size());
                    assertTrue(c.equals(from) || plan.way(from, c).isPresent(), seed + ": sealed " + c.number());
                    for (Side s : Side.values()) {
                        assertEquals(plan.door(c, s), plan.inside(c.to(s)) && plan.door(c.to(s), s.opposite()));
                    }
                }
                if (!last) {
                    Cell stairs = plan.find(f, Room.STAIRS).orElseThrow();
                    from = new Cell(f + 1, stairs.x(), stairs.z());
                    assertEquals(Room.LANDING, plan.room(from));
                }
            }
            assertEquals(Room.VAULT, plan.room(plan.vault()));
            assertEquals(Room.RETURNS, plan.room(plan.vault().to(plan.vaultDoor())));
            long open = java.util.Arrays.stream(Side.values()).filter(s -> plan.door(plan.vault(), s)).count();
            assertEquals(1, open);
        }
    }

    @Test
    void theSameSeedIsTheSameLibrary() {
        LibraryPlan a = new LibraryPlan(42, 5, 3), b = new LibraryPlan(42, 5, 3), c = new LibraryPlan(43, 5, 3);
        boolean differs = false;
        for (int f = 0; f < 3; f++) {
            for (int i = 0; i < 25; i++) {
                Cell cell = new Cell(f, i % 5, i / 5);
                assertEquals(a.room(cell), b.room(cell));
                differs |= a.room(cell) != c.room(cell);
            }
        }
        assertEquals(a.volumes(), b.volumes());
        assertTrue(differs);
        assertFalse(a.volumes().get(0).number().isEmpty());
        assertEquals("2-B4", new Cell(1, 1, 3).number());
    }
}
