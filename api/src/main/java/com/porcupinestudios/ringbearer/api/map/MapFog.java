package com.porcupinestudios.ringbearer.api.map;

/** How much of the world the ink map shows a player who hasn't been there (config {@code map.fog}). */
public enum MapFog {
    /** Unexplored land is black: no painted map, no chunks. */
    FULL,
    /** The painted world map everywhere; the block-by-block view only where the player has been. */
    SEMI,
    /** No fog: the painted map everywhere, and every chunk the client has seen. */
    NONE
}
