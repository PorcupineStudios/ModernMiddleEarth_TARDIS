package com.porcupinestudios.tardisrb.block;

/**
 * A porthole that looks out of the police box (Kayla, 2026-12-09: "windows that link to the exterior's windows"),
 * {@code size} x {@code size} blocks: a riveted brass ring round a recess, its glass set back. While the TARDIS stands
 * landed, {@link com.porcupinestudios.tardisrb.door.Windows} puts a one-way Immersive Portals view in the recess of
 * the middle piece, as wide as the picture, showing the world outside the box on the matching side. In flight the
 * glass behind shows. {@code FACING} points into the room (the side you look in from).
 */
public class ExteriorWindowBlock extends PanelBlock {
    private final int size;

    public ExteriorWindowBlock(Properties properties, int size) {
        super(properties, size, size * size);
        this.size = size;
    }

    /** How many blocks across the picture is. */
    public int size() {
        return size;
    }
}
