package com.porcupinestudios.stormlight.entity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.rig.RigDef;
import com.porcupinestudios.ringbearer.api.rig.RigPose;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.RigState;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The fauna rigs written by tools/fauna.py parse, and walking or hovering keeps every bone's pose finite. */
class FaunaRigTest {
    @ParameterizedTest
    @ValueSource(strings = {"axehound", "chasmfiend", "skyeel"})
    void rigParsesAndPosesStayFinite(String name) throws Exception {
        var json = JsonParser.parseString(Files.readString(
                Path.of("src/generated/resources/data/stormlight_archive/rig/" + name + ".json")));
        RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        RigState state = new RigState(sk);
        RigState.Body body = new RigState.Body();
        RigState.Ground flat = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;
        for (int i = 0; i < 300; i++) {
            body.age = i;
            body.z = -0.1 * i; // walking north
            body.vz = -0.1;
            body.walk = 1;
            body.tiltRoll = (float) Math.toRadians(-30 * Math.exp(-i * 0.1));
            state.tick(body, flat, null);
            RigPose pose = new RigPose(sk).pose(state, body, 0.5f, true);
            for (var m : pose.bones) {
                assertTrue(Float.isFinite(m.m30()) && Float.isFinite(m.m31()) && Float.isFinite(m.m00()),
                        name + ": a bone's pose went non-finite at tick " + i);
            }
        }
    }
}
