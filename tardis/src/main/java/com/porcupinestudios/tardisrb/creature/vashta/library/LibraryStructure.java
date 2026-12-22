package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * A Great Library: a domed hall on the ground and floors of rooms under it, one chunk to a room ({@link LibraryPlan}).
 * It goes deep enough that no valley opens it, or isn't built.
 */
public final class LibraryStructure extends Structure {
    public static final MapCodec<LibraryStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            Codec.intRange(5, 7).validate(n -> n % 2 == 1 ? com.mojang.serialization.DataResult.success(n)
                    : com.mojang.serialization.DataResult.error(() -> "size must be odd: " + n))
                    .optionalFieldOf("size", 5).forGetter(s -> s.size),
            Codec.intRange(2, 4).optionalFieldOf("floors", 3).forGetter(s -> s.floors),
            LibraryPalette.CODEC.optionalFieldOf("palette", LibraryPalette.DEFAULT).forGetter(s -> s.palette))
            .apply(i, LibraryStructure::new));
    /** The stairs from the hall turn once every this many blocks down, and must end at a corner. */
    static final int FLIGHT = 10;
    /** Ground kept over the top floor's ceiling. */
    private static final int COVER = 3;

    private final int size;
    private final int floors;
    private final LibraryPalette palette;

    public LibraryStructure(StructureSettings settings, int size, int floors, LibraryPalette palette) {
        super(settings);
        this.size = size;
        this.floors = floors;
        this.palette = palette;
    }

    public LibraryPalette palette() {
        return palette;
    }

    @Override
    public StructureType<?> type() {
        return LibraryContent.STRUCTURE.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        ChunkPos middle = ctx.chunkPos();
        // asked first because it is cheap: searching for a library otherwise measures land all over the world
        if (!ctx.validBiome().test(ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(middle.getMiddleBlockX()),
                QuartPos.fromBlock(ctx.chunkGenerator().getSeaLevel() + 8), QuartPos.fromBlock(middle.getMiddleBlockZ()),
                ctx.randomState().sampler()))) {
            return Optional.empty();
        }
        int top = 0;
        // the doors are south and west: neither may face a bank of earth
        for (int[] at : new int[][] {{8, 8}, {8, 17}, {-2, 8}}) {
            int x = middle.getMinBlockX() + at[0], z = middle.getMinBlockZ() + at[1];
            int ground = ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                    ctx.heightAccessor(), ctx.randomState());
            if (ground < ctx.chunkGenerator().getSeaLevel()) {
                return Optional.empty();
            }
            top = Math.max(top, ground);
        }
        int lowest = top;
        int half = size * 8;
        for (int x = -half; x <= half; x += 8) {
            for (int z = -half; z <= half; z += 8) {
                lowest = Math.min(lowest, ctx.chunkGenerator().getFirstOccupiedHeight(middle.getMiddleBlockX() + x,
                        middle.getMiddleBlockZ() + z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(),
                        ctx.randomState()));
            }
        }
        int depth = FLIGHT * 2;
        while (top - depth + LibraryPlan.HEIGHT - 1 + COVER > lowest) {
            depth += FLIGHT;
        }
        int base = top - depth;
        if (depth > FLIGHT * 3 || base - (floors - 1) * LibraryPlan.HEIGHT <= ctx.heightAccessor().getMinBuildHeight() + 8) {
            return Optional.empty();
        }
        long seed = ctx.random().nextLong();
        BlockPos door = new BlockPos(middle.getMiddleBlockX(), top, middle.getMiddleBlockZ());
        int surface = top;
        return Optional.of(new GenerationStub(door, b -> pieces(b, seed, middle, base, surface)));
    }

    /** All of a library's pieces: a room a chunk, and the hall. */
    void pieces(StructurePiecesBuilder b, long seed, ChunkPos middle, int base, int surface) {
        Library lib = new Library(seed, size, floors, new BlockPos(middle.getMinBlockX() - size / 2 * LibraryPlan.ROOM,
                base, middle.getMinBlockZ() - size / 2 * LibraryPlan.ROOM), surface);
        for (int f = 0; f < floors; f++) {
            for (int x = 0; x < size; x++) {
                for (int z = 0; z < size; z++) {
                    b.addPiece(new LibraryPiece(lib, new Cell(f, x, z)));
                }
            }
        }
        b.addPiece(new LibraryPiece(lib, null));
    }
}
