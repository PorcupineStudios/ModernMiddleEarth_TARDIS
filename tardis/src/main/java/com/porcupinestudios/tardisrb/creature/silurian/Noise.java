package com.porcupinestudios.tardisrb.creature.silurian;

/** Noise that fades: a value and the tick it was true; how loud it is now is worked out. */
record Noise(float value, long tick) {
    static final Noise NONE = new Noise(0, 0);

    float at(long now, int halfLife) {
        return value <= 0 ? 0 : (float) (value * Math.pow(0.5, Math.max(0, now - tick) / (double) halfLife));
    }

    Noise plus(float more, long now, int halfLife) {
        return new Noise(at(now, halfLife) + more, now);
    }

    /** How loud something of this weight is at a distance, for a listener that hears {@code radius} far. */
    static float heard(float weight, double distance, int radius) {
        return distance >= radius ? 0 : (float) (weight * (1 - distance / radius));
    }
}
