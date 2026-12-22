package com.porcupinestudios.tardisrb.creature.angel;

/** How an angel stands. It only changes while nobody sees it. */
public enum AngelPose {
    /** Hands over its eyes: a statue in mourning, and how angels move among their own kind. */
    WEEPING,
    /** Hands lowered, face calm, watching. */
    WATCHING,
    /** An arm out for you. */
    REACHING,
    /** At your face: fangs, claws. */
    SCREAMING;

    private static final AngelPose[] ALL = values();

    public static AngelPose of(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    /** Whether its eyes are uncovered: it can hold another angel, and get into the eye of whoever looks back. */
    public boolean eyesOpen() {
        return this != WEEPING;
    }
}
