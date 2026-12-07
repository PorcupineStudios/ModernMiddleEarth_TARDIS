package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * A fenced work site (farm, forestry...). {@code cells} are the floor blocks inside the fence (packed positions);
 * {@code crop} is the crop block found growing most, for farms. {@code progress} is how far, in days, the current
 * unseen crop cycle has gone, and {@code carry} the part of an item not yet given.
 */
public final class Site {
    public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(s -> s.id),
            ResourceLocation.CODEC.fieldOf("type").forGetter(s -> s.type),
            BlockPos.CODEC.fieldOf("marker").forGetter(s -> s.marker),
            Codec.LONG.listOf().fieldOf("cells").forGetter(s -> s.cells),
            ResourceLocation.CODEC.optionalFieldOf("crop").forGetter(s -> Optional.ofNullable(s.crop)),
            Codec.DOUBLE.optionalFieldOf("progress", 0.0).forGetter(s -> s.progress),
            Codec.DOUBLE.optionalFieldOf("carry", 0.0).forGetter(s -> s.carry),
            Codec.INT.optionalFieldOf("worked_cells", 0).forGetter(s -> s.workedCells))
            .apply(i, Site::new));

    public final int id;
    public ResourceLocation type;
    public final BlockPos marker;
    public List<Long> cells;
    public ResourceLocation crop;
    public double progress;
    public double carry;
    /** Cells the farm's workers covered in the unseen cycle so far (the crops catch-up grows). */
    public int workedCells;

    public Site(int id, ResourceLocation type, BlockPos marker, List<Long> cells, Optional<ResourceLocation> crop,
            double progress, double carry, int workedCells) {
        this.id = id;
        this.type = type;
        this.marker = marker;
        this.cells = List.copyOf(cells);
        this.crop = crop.orElse(null);
        this.progress = progress;
        this.carry = carry;
        this.workedCells = workedCells;
    }

    private List<Long> boundsOf;
    private net.minecraft.world.level.levelgen.structure.BoundingBox bounds;

    /** The box around the site's cells and its plaque (worked out again when the cells change; not saved). */
    public net.minecraft.world.level.levelgen.structure.BoundingBox bounds() {
        if (bounds == null || boundsOf != cells) {
            net.minecraft.world.level.levelgen.structure.BoundingBox b =
                    new net.minecraft.world.level.levelgen.structure.BoundingBox(marker);
            for (long c : cells) {
                b.encapsulate(BlockPos.of(c));
            }
            bounds = b;
            boundsOf = cells;
        }
        return bounds;
    }

    public BlockPos cell(int i) {
        return BlockPos.of(cells.get(i));
    }
}
