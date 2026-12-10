package com.porcupinestudios.tardisrb.block;

/**
 * A window that looks out of the police box (Kayla, 2026-12-09: "windows that link to the exterior's windows" and
 * "the window should correspond to an exterior window. it needs to make logical sense"), drawn like one of the box's
 * own windows: {@code width} x {@code height} blocks, a pane per block. The box has two windows on each side, so a
 * room has a pair on each wall, each looking out of the box window on its own side. While the TARDIS stands landed,
 * {@link com.porcupinestudios.tardisrb.door.Windows} puts a one-way Immersive Portals view in the recess, as big as
 * the glass, showing the world outside the box on the matching side. In flight the glass behind shows. {@code FACING}
 * points into the room (the side you look in from).
 */
public class ExteriorWindowBlock extends PanelBlock {
    private final int width;
    private final int height;

    /** {@code width} must be odd (the view is centred on the middle column). */
    public ExteriorWindowBlock(Properties properties, int width, int height) {
        super(properties, width, width * height);
        this.width = width;
        this.height = height;
    }

    /** How many blocks across the picture is. */
    public int width() {
        return width;
    }

    /** How many blocks high the picture is. */
    public int height() {
        return height;
    }
}
