package com.porcupinestudios.tardisrb.creature.sontaran;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Sontarans' pure rules, with the shipped settings. */
class SontaranRulesTest {
    private static SontaranSettings settings;

    @BeforeAll
    static void load() throws Exception {
        try (var in = SontaranRulesTest.class.getResourceAsStream("/data/tardis_rb/tardis/sontaran/settings.json")) {
            settings = SontaranSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(in)))
                    .getOrThrow();
        }
    }

    @Test
    void onlyABlowFromBehindToTheNeckFindsTheVent() {
        var vent = settings.vent();
        // yaw 0 faces south (+z), so behind is north (-z)
        assertTrue(ProbicVent.struck(0, 0, -2, 0.8, vent));
        assertFalse(ProbicVent.struck(0, 0, 2, 0.8, vent), "from the front");
        assertFalse(ProbicVent.struck(0, 2, 0, 0.8, vent), "from the side");
        assertFalse(ProbicVent.struck(0, 0, -2, 0.2, vent), "at the legs");
        assertTrue(ProbicVent.struck(90, 2, 0, 0.8, vent), "facing west, struck from the east");
        assertTrue(ProbicVent.struck(90 - 720, 2, 0, 0.8, vent), "yaws wrap");
    }

    @Test
    void ordersFitTheSituation() {
        var rules = settings.squad();
        assertEquals(Order.PATROL, choose(6, 6, false, 0, 0, 0));
        assertEquals(Order.ADVANCE, choose(6, 6, true, rules.encircle() + 5, 0, 0));
        assertEquals(Order.ENCIRCLE, choose(6, 6, true, rules.encircle() - 1, 0, 0));
        assertEquals(Order.ADVANCE, choose(2, 2, true, 5, 0, 0), "two can't surround anyone");
        assertEquals(Order.FLUSH, choose(6, 6, true, 10, rules.coverTicks(), 0));
        assertEquals(Order.DISARRAY, choose(5, 6, true, 10, 0, 40));
        assertEquals(Order.LAST_STAND, choose(2, 6, true, 10, 0, 0));
    }

    private static Order choose(int alive, int strength, boolean foe, double distance, int hidden, int disarray) {
        return Tactics.choose(new Tactics.Situation(alive, strength, foe, distance, hidden, disarray), settings.squad());
    }

    @Test
    void encirclingPutsSomeoneBehindTheEnemyAndTheGuardCoversTheLeader() {
        Vec3 foe = new Vec3(10, 64, 10);
        Vec3 leader = new Vec3(10, 64, 0);
        boolean behind = false;
        for (int i = 0; i < 6; i++) {
            Vec3 at = Formation.slot(Order.ENCIRCLE, i, 6, foe, leader, settings.squad(), 8);
            assertEquals(settings.squad().ringRadius(), at.distanceTo(foe), 1e-6);
            behind |= at.z > foe.z + 5;
        }
        assertTrue(behind);
        Vec3 guard = Formation.slot(Order.ADVANCE, 1, 6, foe, leader, settings.squad(), 8);
        assertTrue(guard.z < leader.z, "at the leader's back, away from the enemy");
    }

    @Test
    void namesComeFromTheIdAlone() {
        UUID id = new UUID(5, 77);
        assertEquals(SontaranNames.of(id), SontaranNames.of(new UUID(5, 77)));
        long different = java.util.stream.LongStream.range(0, 200).mapToObj(n -> SontaranNames.of(new UUID(n, n * 7919)))
                .distinct().count();
        assertTrue(different > 100, "only " + different + " names in 200");
    }
}
