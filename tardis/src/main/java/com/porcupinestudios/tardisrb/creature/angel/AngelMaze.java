package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * The Maze of the Dead: catacombs under a broken stair, every statue in them an angel left to starve. Only the numbers
 * and a seed are kept; {@link AngelMazePiece} works the maze out again from them for each chunk.
 */
public class AngelMaze extends Structure {
    /**
     * @param cells corridors along each side (odd)
     * @param depth blocks from the lowest ground above it to its ceiling
     * @param angels the chance of an angel in a corridor (dead ends always hold one)
     * @param lights the chance of candles in one
     * @param fed the most an angel here has left (0-1)
     * @param loot what the chests in the middle hold
     */
    public record Shape(int cells, IntProvider depth, float angels, float lights, float fed,
            ResourceKey<LootTable> loot) {
        static final Codec<Integer> ODD = Codec.intRange(7, 25).validate(n -> n % 2 == 1
                ? com.mojang.serialization.DataResult.success(n)
                : com.mojang.serialization.DataResult.error(() -> "cells must be odd: " + n));
        public static final MapCodec<Shape> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ODD.fieldOf("cells").forGetter(Shape::cells),
                IntProvider.codec(4, 64).fieldOf("depth").forGetter(Shape::depth),
                Codec.floatRange(0, 1).fieldOf("angels").forGetter(Shape::angels),
                Codec.floatRange(0, 1).fieldOf("lights").forGetter(Shape::lights),
                Codec.floatRange(0, 1).fieldOf("fed").forGetter(Shape::fed),
                ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("loot").forGetter(Shape::loot))
                .apply(i, Shape::new));
    }

    public static final MapCodec<AngelMaze> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            Shape.CODEC.forGetter(m -> m.shape)).apply(i, AngelMaze::new));

    private final Shape shape;

    public AngelMaze(StructureSettings settings, Shape shape) {
        super(settings);
        this.shape = shape;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int half = AngelMazePiece.side(shape.cells()) / 2;
        BlockPos middle = c.chunkPos().getMiddleBlockPosition(0);
        // the stair comes down in the middle of the north side
        int doorZ = middle.getZ() - half + 2;
        int door = height(c, middle.getX(), doorZ);
        int low = door;
        for (int[] d : new int[][] {{0, 0}, {-half, -half}, {half, -half}, {-half, half}, {half, half}}) {
            low = Math.min(low, height(c, middle.getX() + d[0], middle.getZ() + d[1]));
        }
        int floor = low - shape.depth().sample(c.random()) - AngelMazePiece.HIGH;
        if (door <= c.chunkGenerator().getSeaLevel() || low < c.chunkGenerator().getSeaLevel() - 8
                || floor < c.heightAccessor().getMinBuildHeight() + 8) {
            return Optional.empty();
        }
        long seed = c.random().nextLong();
        BlockPos corner = new BlockPos(middle.getX() - half, floor, middle.getZ() - half);
        return Optional.of(new GenerationStub(new BlockPos(middle.getX(), door, doorZ),
                b -> b.addPiece(new AngelMazePiece(corner, door, seed, shape))));
    }

    /** The first free block above the ground there. */
    private static int height(GenerationContext c, int x, int z) {
        return c.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, c.heightAccessor(),
                c.randomState());
    }

    @Override
    public StructureType<?> type() {
        return AngelContent.MAZE.get();
    }
}
