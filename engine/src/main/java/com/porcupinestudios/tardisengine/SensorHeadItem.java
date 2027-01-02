package com.porcupinestudios.tardisengine;

import net.minecraft.world.item.Item;

/** A head for the sensor: what it reads. */
public final class SensorHeadItem extends Item {
    public final String reads;

    public SensorHeadItem(Properties p, String reads) {
        super(p);
        this.reads = reads;
    }
}
