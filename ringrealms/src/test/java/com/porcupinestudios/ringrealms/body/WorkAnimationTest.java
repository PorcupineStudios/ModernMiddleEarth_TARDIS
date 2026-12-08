package com.porcupinestudios.ringrealms.body;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Work animations: Blockbench files read, keyframes blended, and every job's animation shipped. */
class WorkAnimationTest {
    private static final Path RES = Path.of("src/main/resources");

    @Test
    void readsABlockbenchFile() {
        String json = "{\"format_version\":\"1.8.0\",\"animations\":{\"animation.colonist.wave\":{\"loop\":true,"
                + "\"animation_length\":2,\"bones\":{\"right_arm\":{\"rotation\":{\"0.0\":[0,0,0],"
                + "\"1.0\":{\"post\":[90,10,0]}}},\"leftArm\":{\"rotation\":[0,0,-20],\"position\":[0,1,0]},"
                + "\"tail\":{\"rotation\":[1,2,3]},\"head\":{\"rotation\":[\"math.sin(q.anim_time)\",0,0]}}}}}";
        List<String> warnings = new ArrayList<>();
        Map<String, WorkAnimation> m = WorkAnimation.parse(JsonParser.parseString(json).getAsJsonObject(), warnings);
        WorkAnimation a = m.get("wave");
        assertNotNull(a);
        assertTrue(a.loop());
        assertEquals(2, a.length(), 1e-6);
        assertArrayEquals(new float[] {45, 5, 0}, a.bones().get("rightarm").rotation().at(0.5f), 1e-4f);
        assertArrayEquals(new float[] {90, 10, 0}, a.bones().get("rightarm").rotation().at(1.7f), 1e-4f); // held
        assertArrayEquals(new float[] {0, 0, -20}, a.bones().get("leftarm").rotation().at(1.3f), 1e-4f);
        assertArrayEquals(new float[] {0, 1, 0}, a.bones().get("leftarm").position().at(0), 1e-4f);
        assertEquals(2, warnings.size(), "unknown bone and Molang: " + warnings);
        assertEquals(0.5f, a.time(2.5f), 1e-5f); // loops
    }

    @Test
    void playsOnceWhenNotLooping() {
        String json = "{\"animations\":{\"animation.bow\":{\"bones\":{\"body\":{\"rotation\":{\"0\":[0,0,0],"
                + "\"0.5\":[-20,0,0]}}}}}}";
        WorkAnimation a = WorkAnimation.parse(JsonParser.parseString(json).getAsJsonObject(), new ArrayList<>())
                .get("bow");
        assertEquals(0.5f, a.length(), 1e-6f); // from the last keyframe
        assertEquals(0.5f, a.time(3f), 1e-6f);
    }

    /** Every animation file parses cleanly, and every job names an animation that is shipped. */
    @Test
    void shippedAnimationsCoverEveryJob() throws IOException {
        Set<String> names = new HashSet<>();
        try (Stream<Path> files = Files.list(RES.resolve("assets/ringrealms/colonist_animations"))) {
            for (Path f : files.toList()) {
                List<String> warnings = new ArrayList<>();
                names.addAll(WorkAnimation.parse(JsonParser.parseString(Files.readString(f)).getAsJsonObject(),
                        warnings).keySet());
                assertTrue(warnings.isEmpty(), f + ": " + warnings);
            }
        }
        try (Stream<Path> jobs = Files.list(RES.resolve("data/ringrealms/ringrealms/job"))) {
            for (Path j : jobs.toList()) {
                JsonObject o = JsonParser.parseString(Files.readString(j)).getAsJsonObject();
                assertTrue(o.has("animation"), j + " has no animation");
                String anim = o.get("animation").getAsString();
                assertTrue(names.contains(anim.substring(anim.indexOf(':') + 1)), j + ": no animation " + anim);
            }
        }
    }
}
