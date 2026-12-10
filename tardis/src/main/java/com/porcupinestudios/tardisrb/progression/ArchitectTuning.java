package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * The TARDIS Architect (docs/plans/tardis-architect.md, Kayla 2026-12-09): rooms on a top-down grid of square cells
 * {@code cell} blocks a side (walls on the cell lines, shared, so a room k cells across is k x cell + 1 blocks), the
 * grid's corner {@code grid_x}, {@code grid_z} from the console, and corridor tiles whose passage runs {@code lane}
 * blocks in from a cell's edge, as wide and high as the console room's hallways. Moving a room costs
 * {@code move_charge} per cell it covers; a new corridor tile costs {@code corridor_charge}. Rooms stay within
 * {@code reach} cells of the console. Both are paid in {@code energy} (artron: the TARDIS's own growth).
 */
public record ArchitectTuning(boolean enabled, int cell, int gridX, int gridZ, int lane, int moveCharge,
        int corridorCharge, int reach, ResourceLocation energy) {
    public static final ArchitectTuning DEFAULT = new ArchitectTuning(false, 8, -3, -5, 2, 2, 1, 60, Energy.ARTRON);
    public static final Codec<ArchitectTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(ArchitectTuning::enabled),
            Codec.intRange(6, 32).optionalFieldOf("cell", DEFAULT.cell).forGetter(ArchitectTuning::cell),
            Codec.INT.optionalFieldOf("grid_x", DEFAULT.gridX).forGetter(ArchitectTuning::gridX),
            Codec.INT.optionalFieldOf("grid_z", DEFAULT.gridZ).forGetter(ArchitectTuning::gridZ),
            Codec.intRange(1, 16).optionalFieldOf("lane", DEFAULT.lane).forGetter(ArchitectTuning::lane),
            Codec.intRange(0, 10000).optionalFieldOf("move_charge", DEFAULT.moveCharge)
                    .forGetter(ArchitectTuning::moveCharge),
            Codec.intRange(0, 10000).optionalFieldOf("corridor_charge", DEFAULT.corridorCharge)
                    .forGetter(ArchitectTuning::corridorCharge),
            Codec.intRange(4, 512).optionalFieldOf("reach", DEFAULT.reach).forGetter(ArchitectTuning::reach),
            ResourceLocation.CODEC.optionalFieldOf("energy", DEFAULT.energy).forGetter(ArchitectTuning::energy))
            .apply(i, ArchitectTuning::new));
}
