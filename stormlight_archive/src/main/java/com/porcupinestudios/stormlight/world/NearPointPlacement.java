package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Keeps a position only within {@code radius} blocks of a place ({@code stormlight_archive:near_point}): features of
 * one city, like Kholinar's windblades round the map's origin. Thins out over the outer {@code fade} blocks; none
 * closer than {@code exclude} (Kholinar's own windblades stand inside its walls).
 */
public class NearPointPlacement extends PlacementModifier {
    public static final MapCodec<NearPointPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(p -> p.x),
            Codec.INT.fieldOf("z").forGetter(p -> p.z),
            Codec.intRange(1, 100000).fieldOf("radius").forGetter(p -> p.radius),
            Codec.intRange(0, 100000).optionalFieldOf("fade", 0).forGetter(p -> p.fade),
            Codec.intRange(0, 100000).optionalFieldOf("exclude", 0).forGetter(p -> p.exclude)).apply(i, NearPointPlacement::new));
    public static PlacementModifierType<NearPointPlacement> TYPE;

    private final int x, z, radius, fade, exclude;

    public NearPointPlacement(int x, int z, int radius, int fade, int exclude) {
        this.exclude = exclude;
        this.x = x;
        this.z = z;
        this.radius = radius;
        this.fade = fade;
    }

    @Override
    public Stream<BlockPos> getPositions(PlacementContext ctx, RandomSource random, BlockPos pos) {
        double d = Math.hypot(pos.getX() - x, pos.getZ() - z);
        if (d > radius || d < exclude) {
            return Stream.empty();
        }
        double inner = radius - fade;
        if (d > inner && random.nextDouble() > (radius - d) / Math.max(1, fade)) {
            return Stream.empty();
        }
        return Stream.of(pos);
    }

    @Override
    public PlacementModifierType<?> type() {
        return TYPE;
    }
}
