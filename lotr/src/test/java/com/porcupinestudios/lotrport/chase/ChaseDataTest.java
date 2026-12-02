package com.porcupinestudios.lotrport.chase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.lotrport.npc.chase.ChaseDef;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The goblin town chase's data reads, and its numbers hang together. */
class ChaseDataTest {
    @Test
    void goblinTownChaseReads() throws Exception {
        String json = Files.readString(Path.of("src/main/resources/data/lotr_port/chases/goblin_town.json"));
        ChaseDef def = ChaseDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        assertTrue(def.delves().stream().anyMatch(d -> d.getPath().equals("goblin_town")), "not in THE town");
        assertTrue(def.zones().contains("town") && def.zones().contains("throne"), "zones " + def.zones());
        assertTrue(def.exits().contains("back_door"), "the back door isn't a way out");
        assertTrue(def.start().afterBoss().stream().anyMatch(b -> b.getPath().equals("great_goblin")),
                "the king's death doesn't start it");
        assertFalse(def.pursuers().npcs().isEmpty(), "nobody hunts");
        assertTrue(def.spawn().minDistance() < def.spawn().maxDistance(), "spawn distances");
        assertTrue(def.spawn().ahead() >= 0 && def.spawn().ahead() <= 1, "ahead is a share");
        assertTrue(def.pursuers().waveIntervalMin() <= def.pursuers().waveInterval(), "wave intervals");
        assertTrue(def.pursuers().waveRamp() > 0 && def.pursuers().waveRamp() <= 1, "waves come slower");
        assertTrue(def.bridges().minDistance() < def.bridges().maxDistance(), "bridge distances");
        assertEquals(90f, def.bridges().swing().get(def.bridges().swing().size() - 1), 0.01f,
                "a cut bridge doesn't end hanging straight down");
        assertTrue(def.bridges().minLength() >= 2, "a bridge must have two halves");
    }
}
