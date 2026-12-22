package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** One room of a Great Library, or its hall above ground. Saves only which library and which room. */
public final class LibraryPiece extends StructurePiece {
    /** Blocks of the hall above its floor. */
    static final int HALL = 14;
    /** Blocks the hall's steps and their footing reach out from it and down. */
    static final int APRON = 5;

    private final Library library;
    /** Null for the hall. */
    private final Cell cell;

    LibraryPiece(Library library, Cell cell) {
        super(LibraryContent.PIECE.get(), 0, box(library, cell));
        this.library = library;
        this.cell = cell;
        setOrientation(null);
    }

    public LibraryPiece(CompoundTag tag) {
        super(LibraryContent.PIECE.get(), tag);
        library = Library.read(tag);
        cell = tag.contains("Room") ? new Cell(tag.getIntArray("Room")[0], tag.getIntArray("Room")[1],
                tag.getIntArray("Room")[2]) : null;
        setOrientation(null);
    }

    private static BoundingBox box(Library l, Cell c) {
        if (c != null) {
            BlockPos at = l.corner(c);
            return new BoundingBox(at.getX(), at.getY(), at.getZ(), at.getX() + 15, at.getY() + LibraryPlan.HEIGHT - 1,
                    at.getZ() + 15);
        }
        BlockPos at = l.corner(l.plan().middle(0));
        return new BoundingBox(at.getX() - APRON, at.getY() + LibraryPlan.HEIGHT, at.getZ(), at.getX() + 15,
                l.surface() + HALL, at.getZ() + 15 + APRON);
    }

    public Library library() {
        return library;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        library.write(tag);
        if (cell != null) {
            tag.putIntArray("Room", new int[] {cell.floor(), cell.x(), cell.z()});
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        var palette = level.registryAccess().registryOrThrow(Registries.STRUCTURE).stream()
                .filter(LibraryStructure.class::isInstance).map(s -> ((LibraryStructure) s).palette()).findFirst()
                .orElse(LibraryPalette.DEFAULT);
        new LibraryRooms(library, palette, level, box, this::put).build(cell);
    }

    private void put(WorldGenLevel level, BlockState state, BlockPos at, BoundingBox box) {
        placeBlock(level, state, at.getX(), at.getY(), at.getZ(), box);
    }

    interface Put {
        void put(WorldGenLevel level, BlockState state, BlockPos at, BoundingBox box);
    }
}
