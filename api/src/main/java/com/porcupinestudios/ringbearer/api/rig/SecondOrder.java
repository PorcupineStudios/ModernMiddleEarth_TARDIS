package com.porcupinestudios.ringbearer.api.rig;

/**
 * Second-order dynamics: a value that follows a target the way a mass on a spring and damper does, set by three numbers
 * an animator can read: {@code f} (how fast it responds, Hz), {@code zeta} (damping: 0 rings forever, under 1 overshoots
 * and settles, 1 and over settles without overshoot) and {@code r} (the start: 0 eases in, 1 follows at once, over 1
 * anticipates, under 0 starts the wrong way, like a heavy body winding up).
 * <p>
 * From t3ssel8r, "Giving Personality to Procedural Animations using Math" (2022,
 * https://www.youtube.com/watch?v=KPoeNZZ6H4s): the system {@code y + k1 y' + k2 y'' = x + k3 x'} with
 * {@code k1 = zeta / (pi f)}, {@code k2 = 1 / (2 pi f)^2}, {@code k3 = r zeta / (2 pi f)}, stepped by semi-implicit Euler
 * with {@code k2} clamped so a long step never blows up. Written here from the video's maths (no code copied). Pure
 * maths, unit-tested.
 */
public final class SecondOrder {
    /** A Minecraft tick, seconds. */
    public static final float TICK = 0.05f;

    private final float k1;
    private final float k2;
    private final float k3;
    private float xp;
    private float y;
    private float yd;
    private boolean started;

    public SecondOrder(float f, float zeta, float r) {
        float w = (float) (2 * Math.PI * Math.max(1e-3f, f));
        k1 = zeta / (float) (Math.PI * Math.max(1e-3f, f));
        k2 = 1 / (w * w);
        k3 = r * zeta / w;
    }

    /** Jumps to {@code x} at rest. */
    public void reset(float x) {
        xp = x;
        y = x;
        yd = 0;
        started = true;
    }

    /** One step of {@code dt} seconds toward {@code x}; returns the new value. */
    public float update(float x, float dt) {
        if (!started) {
            reset(x);
            return y;
        }
        float xd = (x - xp) / dt;
        xp = x;
        float k2s = Math.max(k2, Math.max(dt * dt / 2 + dt * k1 / 2, dt * k1)); // stays stable for any step
        y += dt * yd;
        yd += dt * (x + k3 * xd - y - k1 * yd) / k2s;
        return y;
    }

    /**
     * Moves the value by {@code d} without changing its speed or the target: for a value kept relative to something
     * that just jumped (the body's height over an entity that stepped up a ledge), so what is seen doesn't jump.
     */
    public void shift(float d) {
        y += d;
    }

    /** Adds {@code d} units a second to its speed: a push (a landing's weight) it then settles from. */
    public void kick(float d) {
        yd += d;
    }

    /** One tick toward {@code x}. */
    public float tick(float x) {
        return update(x, TICK);
    }

    public float value() {
        return y;
    }

    /** Speed, units a second. */
    public float speed() {
        return yd;
    }
}
