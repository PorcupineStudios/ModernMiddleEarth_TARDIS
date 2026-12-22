package com.porcupinestudios.stormlight.surge;

import java.util.Locale;

/**
 * The Surges built so far (docs/plans/radiant-ideals.md): each is one shared system, and orders that share it only set
 * numbers over it ({@link SurgeData}). The name in lower case is its data file, its unlock in the bond's data and its
 * key in a player's loadout. Transportation, Cohesion and Tension are not designed yet.
 */
public enum Surge {
    ADHESION, GRAVITATION, ABRASION, DIVISION, PROGRESSION, ILLUMINATION, TRANSFORMATION;

    public final String key = name().toLowerCase(Locale.ROOT);
}
