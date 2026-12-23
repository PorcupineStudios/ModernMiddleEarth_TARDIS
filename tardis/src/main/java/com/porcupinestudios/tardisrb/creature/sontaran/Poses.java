package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran.Gesture;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.util.Mth;

/** How far a Sontaran is into each pose, eased a little every client tick so poses blend instead of snapping. */
public final class Poses {
    private static final float EASE = 0.22f;

    private static final class Weight {
        private float now;
        private float before;

        void towards(boolean on) {
            before = now;
            now += ((on ? 1 : 0) - now) * EASE;
        }

        float at(float partial) {
            float t = Mth.lerp(partial, before, now);
            return t * t * (3 - 2 * t);
        }
    }

    private final Map<Gesture, Weight> gestures = new EnumMap<>(Gesture.class);
    private final Weight stunned = new Weight();
    private final Weight aiming = new Weight();

    Poses() {
        for (Gesture g : Gesture.values()) {
            gestures.put(g, new Weight());
        }
    }

    void tick(Sontaran s) {
        stunned.towards(s.isStunned());
        aiming.towards(s.isAiming() && !s.isStunned());
        Gesture now = s.isStunned() ? Gesture.NONE : s.gesture();
        gestures.forEach((g, w) -> w.towards(g == now));
    }

    public float gesture(Gesture g, float partial) {
        return gestures.get(g).at(partial);
    }

    public float stunned(float partial) {
        return stunned.at(partial);
    }

    public float aiming(float partial) {
        return aiming.at(partial);
    }
}
