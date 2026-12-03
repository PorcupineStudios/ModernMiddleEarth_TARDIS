package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

/**
 * Builders putting up a blueprint: a Create schematic (a structure file, {@code file:<path>}) or a structure template
 * ({@code structure:<id>}), placed at {@code anchor} with a rotation and mirror. {@code next} is the next block of
 * the sorted list; {@code owed} the placements earned while nobody watched, put in place when the colony is next seen.
 */
public final class BuildOrder {
    public static final Codec<BuildOrder> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("source").forGetter(b -> b.source),
            BlockPos.CODEC.fieldOf("anchor").forGetter(b -> b.anchor),
            Codec.STRING.optionalFieldOf("rotation", "none").forGetter(b -> b.rotation),
            Codec.STRING.optionalFieldOf("mirror", "none").forGetter(b -> b.mirror),
            Codec.INT.optionalFieldOf("next", 0).forGetter(b -> b.next),
            Codec.DOUBLE.optionalFieldOf("owed", 0.0).forGetter(b -> b.owed),
            Codec.INT.optionalFieldOf("missing", 0).forGetter(b -> b.missing))
            .apply(i, BuildOrder::new));

    public final String source;
    public final BlockPos anchor;
    public final String rotation;
    public final String mirror;
    public int next;
    public double owed;
    /** Blocks skipped for want of the item, counted on the last pass. */
    public int missing;

    public BuildOrder(String source, BlockPos anchor, String rotation, String mirror, int next, double owed, int missing) {
        this.source = source;
        this.anchor = anchor;
        this.rotation = rotation;
        this.mirror = mirror;
        this.next = next;
        this.owed = owed;
        this.missing = missing;
    }
}
