package com.porcupinestudios.tardisrb.block;

/**
 * A big porthole that looks out of the police box (Kayla, 2026-12-09: "windows that link to the exterior's windows"),
 * 3 x 3 blocks: a riveted brass ring round a recess, its glass set back. While the TARDIS stands landed,
 * {@link com.porcupinestudios.tardisrb.door.Windows} puts a one-way Immersive Portals view in the recess of the
 * middle piece ({@link #MIDDLE}), showing the world outside the box on the matching side. In flight the lit glass
 * behind shows. {@code FACING} points into the room (the side you look in from).
 */
public class ExteriorWindowBlock extends PanelBlock {
    public static final int MIDDLE = 4;

    public ExteriorWindowBlock(Properties properties) {
        super(properties, 3, 9);
    }
}
