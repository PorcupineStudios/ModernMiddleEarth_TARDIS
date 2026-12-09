package com.porcupinestudios.lotrport.world.delve;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Issue #176: delve skulls must not all face the same way. */
class SkullFacingTest {
    @Test
    void skullsGetVaryingRotation() {
        MemoryCanvas c = new MemoryCanvas(0, 0, 63, 63, (x, z) -> 64);
        Draw d = new Draw(c, null, 12345L);
        Mat skull = Mat.of("minecraft:skeleton_skull");
        for (int x = 0; x < 40; x++) {
            d.set(x, 70, 3, skull);
        }
        Set<String> seen = new HashSet<>();
        for (int x = 0; x < 40; x++) {
            seen.add(c.at(x, 70, 3).props.get("rotation"));
        }
        assertTrue(!seen.contains(null) && seen.size() > 4, "rotations: " + seen);
    }
}
