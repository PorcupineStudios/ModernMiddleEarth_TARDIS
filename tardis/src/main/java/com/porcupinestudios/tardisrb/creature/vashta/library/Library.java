package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Side;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * One Great Library in the world: its plan and where it stands. Everything about its rooms (lamps, marked shelves,
 * desks) follows from these few numbers.
 *
 * @param origin the north-west bottom corner of the top floor
 * @param surface the hall's floor
 */
public record Library(long seed, int size, int floors, BlockPos origin, int surface) {
    /** Where the lamps hang in a room. */
    private static final int[] LAMPS = {3, 8, 12};
    /** The marked shelves of a room of stacks, at eye height. */
    private static final int[][] MARKED = {{4, 3}, {11, 3}, {4, 12}, {11, 12}};
    private static final java.util.Map<Library, LibraryPlan> PLANS = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(16, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<Library, LibraryPlan> eldest) {
                    return size() > 32;
                }
            });

    static Library read(CompoundTag tag) {
        return new Library(tag.getLong("Seed"), tag.getInt("Size"), tag.getInt("Floors"),
                BlockPos.of(tag.getLong("Origin")), tag.getInt("Surface"));
    }

    void write(CompoundTag tag) {
        tag.putLong("Seed", seed);
        tag.putInt("Size", size);
        tag.putInt("Floors", floors);
        tag.putLong("Origin", origin.asLong());
        tag.putInt("Surface", surface);
    }

    public LibraryPlan plan() {
        return PLANS.computeIfAbsent(this, l -> new LibraryPlan(l.seed, l.size, l.floors));
    }

    /** Its own number, never 0; its hive's too. */
    public long id() {
        long id = origin.asLong() * 31 + seed;
        return id == 0 ? 1 : id;
    }

    /** The bottom north-west corner of a room. */
    public BlockPos corner(Cell c) {
        return origin.offset(c.x() * LibraryPlan.ROOM, -c.floor() * LibraryPlan.HEIGHT, c.z() * LibraryPlan.ROOM);
    }

    public BlockPos at(Cell c, int x, int y, int z) {
        return corner(c).offset(x, y, z);
    }

    /** The rooms, without the hall above. */
    public BoundingBox rooms() {
        return new BoundingBox(origin.getX(), origin.getY() - (floors - 1) * LibraryPlan.HEIGHT, origin.getZ(),
                origin.getX() + size * LibraryPlan.ROOM - 1, origin.getY() + LibraryPlan.HEIGHT - 1,
                origin.getZ() + size * LibraryPlan.ROOM - 1);
    }

    /** The room {@code pos} is in. */
    public Optional<Cell> cell(BlockPos pos) {
        if (!rooms().isInside(pos)) {
            return Optional.empty();
        }
        return Optional.of(new Cell(floors - 1 - (pos.getY() - rooms().minY()) / LibraryPlan.HEIGHT,
                (pos.getX() - origin.getX()) / LibraryPlan.ROOM, (pos.getZ() - origin.getZ()) / LibraryPlan.ROOM));
    }

    // ------------------------------------------------------------------ fixed things in the rooms

    public List<BlockPos> lamps(Cell c) {
        if (plan().room(c) == Room.ATRIUM) {
            // no ceiling to hang from: over the ring's doors, in the walls
            return IntStream.of(4, 11).boxed().flatMap(i -> java.util.stream.Stream.of(at(c, i, 5, 0), at(c, i, 5, 15),
                    at(c, 0, 5, i), at(c, 15, 5, i))).toList();
        }
        boolean stairs = plan().room(c) == Room.LANDING;
        return IntStream.of(LAMPS).boxed().flatMap(x -> IntStream.of(LAMPS).filter(z -> !(stairs && x == 8 && z < 12))
                .mapToObj(z -> at(c, x, 6, z))).toList();
    }

    public BlockPos shelf(LibraryPlan.Volume v) {
        return at(v.cell(), MARKED[v.shelf()][0], 2, MARKED[v.shelf()][1]);
    }

    static int[][] marked() {
        return MARKED;
    }

    /** What is written on a marked shelf, such as {@code 2-B4-3}; empty for a shelf that isn't one of them. */
    public Optional<String> shelfNumber(BlockPos pos) {
        return cell(pos).filter(c -> plan().room(c) == Room.STACKS).flatMap(c -> IntStream.range(0, MARKED.length)
                .filter(i -> at(c, MARKED[i][0], 2, MARKED[i][1]).equals(pos))
                .mapToObj(i -> c.number() + "-" + (i + 1)).findFirst());
    }

    public BlockPos core() {
        return at(plan().vault(), 8, 1, 8);
    }

    /** Where the saved wake up: before the core. */
    public BlockPos beforeCore() {
        return at(plan().vault(), 8, 1, 11);
    }

    /** The blocks of the vault's door. */
    public List<BlockPos> door() {
        Side s = plan().vaultDoor();
        int wall = s == Side.EAST || s == Side.SOUTH ? 15 : 0;
        return IntStream.of(7, 8).boxed().flatMap(i -> IntStream.rangeClosed(1, 3).mapToObj(y ->
                s.dx != 0 ? at(plan().vault(), wall, y, i) : at(plan().vault(), i, y, wall))).toList();
    }

    public static Direction direction(Side side) {
        return Direction.fromDelta(side.dx, 0, side.dz);
    }
}
