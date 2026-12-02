package com.porcupinestudios.ringbearer.api.age;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Which age a moment is in, on a made-up timeline (test data only; no ages ship with the mods): deep time before the
 * world's first tick, a part of an age closed by a story event leaving its parent, an age begun by a story event, an
 * age with an end, and a timeline whose time runs at another rate.
 */
class AgesTest {
    private static final ResourceLocation LINE = ResourceLocation.fromNamespaceAndPath("test", "world");

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static Age age(OptionalLong start, OptionalLong end, Optional<ResourceLocation> parent) {
        return new Age(LINE, "", start, end, parent, 0, true, Optional.empty(), Map.of());
    }

    private static Map<ResourceLocation, Age> ages() {
        Map<ResourceLocation, Age> m = new LinkedHashMap<>();
        m.put(id("creation"), age(OptionalLong.of(-1000), OptionalLong.empty(), Optional.empty()));
        m.put(id("witch"), age(OptionalLong.of(100), OptionalLong.empty(), Optional.empty()));
        m.put(id("winter"), age(OptionalLong.of(150), OptionalLong.empty(), Optional.of(id("witch"))));
        m.put(id("golden"), age(OptionalLong.empty(), OptionalLong.empty(), Optional.empty()));
        m.put(id("dark"), age(OptionalLong.of(1000), OptionalLong.of(2000), Optional.empty()));
        return m;
    }

    private static String at(List<AgeState.Mark> marks, TimelineClock clock, long tick) {
        return Ages.pick(null, ages(), LINE, clock, marks, tick).map(ResourceLocation::getPath).orElse("none");
    }

    @Test
    void agesFollowTimeAndStory() {
        List<AgeState.Mark> marks = new ArrayList<>();
        TimelineClock same = TimelineClock.Linear.SAME;
        assertEquals("none", at(marks, same, -2000));
        assertEquals("creation", at(marks, same, -500)); // deep time
        assertEquals("witch", at(marks, same, 120));
        assertEquals("winter", at(marks, same, 200));
        marks.add(new AgeState.Mark(300, id("winter"), false)); // the winter ends by a story event
        marks.add(new AgeState.Mark(400, id("golden"), true)); // and a golden age begins by another
        assertEquals("winter", at(marks, same, 299));
        assertEquals("witch", at(marks, same, 350)); // the part ended: its parent is the age again
        assertEquals("golden", at(marks, same, 500));
        assertEquals("dark", at(marks, same, 1500));
        assertEquals("golden", at(marks, same, 2500)); // the dark age ended: the age before it, still open
    }

    @Test
    void aTimelineCanRunAtItsOwnRate() {
        TimelineClock fast = new TimelineClock.Linear(2.0, 0);
        assertEquals("creation", at(List.of(), fast, 49));
        assertEquals("witch", at(List.of(), fast, 50)); // timeline time 100 is game tick 50
        assertEquals(50, fast.gameTick(null, 100));
        assertEquals(100, fast.timelineTime(null, 50));
        TimelineClock offset = new TimelineClock.Linear(1.0, 1200);
        assertEquals("witch", at(List.of(), offset, -1080)); // timeline time 120: a world that starts in its timeline's year 1200
    }
}
