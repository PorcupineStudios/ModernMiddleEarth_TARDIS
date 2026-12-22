package com.porcupinestudios.tardisrb.creature.vashta.library;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;

/**
 * The layout of a Great Library, worked out from a seed: square floors of rooms, a maze of doorways on each, an open
 * atrium down the middle with the vault at its foot. Nothing of it is stored; ask again and it is the same. Knows no
 * Minecraft, so it can be tested on its own.
 */
public final class LibraryPlan {
    /** Blocks a room is wide and deep: one chunk, walls included. */
    public static final int ROOM = 16;
    /** Blocks a floor is high, its own floor and ceiling included. */
    public static final int HEIGHT = 8;
    /** Marked shelves in a room of stacks. */
    public static final int SHELVES = 4;

    /** What a room is for. */
    public enum Room { ATRIUM, VAULT, RETURNS, STAIRS, LANDING, STACKS, READING, NODE, LIGHTS, CAMP, ARCHIVE, NEST }

    /** Ways out of a room. {@code z} grows southward. */
    public enum Side {
        NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

        public final int dx;
        public final int dz;

        Side(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        public Side opposite() {
            return values()[(ordinal() + 2) % 4];
        }
    }

    /** A room's place: floor 0 is the top one. */
    public record Cell(int floor, int x, int z) {
        public Cell to(Side side) {
            return new Cell(floor, x + side.dx, z + side.dz);
        }

        /** As written over the doors: floor, column, row, such as {@code 2-B4}. */
        public String number() {
            return (floor + 1) + "-" + (char) ('A' + x) + (z + 1);
        }
    }

    /** A volume of the index: which marked shelf it stands on. */
    public record Volume(int index, Cell cell, int shelf) {
        public String number() {
            return cell.number() + "-" + (shelf + 1);
        }
    }

    /** The way to a room: which door to leave by, and how many rooms on it is. */
    public record Way(Side first, int rooms) {}

    private final long seed;
    private final int size;
    private final int floors;
    private final Room[] rooms;
    /** For each room, a bit for each side with a doorway. */
    private final int[] doors;
    private final List<Volume> volumes = new ArrayList<>();
    private final int[][] fromLights;
    private final int[][] fromNest;

    /**
     * @param size rooms along each side, odd, at least 5
     * @param floors at least 2
     */
    public LibraryPlan(long seed, int size, int floors) {
        if (size < 5 || size % 2 == 0 || floors < 2) {
            throw new IllegalArgumentException("a library of " + size + " rooms a side and " + floors + " floors");
        }
        this.seed = seed;
        this.size = size;
        this.floors = floors;
        rooms = new Room[size * size * floors];
        doors = new int[rooms.length];
        Random random = new Random(seed * 0x9E3779B97F4A7C15L + size * 31L + floors);
        Cell arrival = middle(0);
        for (int f = 0; f < floors; f++) {
            arrival = furnish(f, arrival, random);
        }
        fromLights = new int[floors][];
        fromNest = new int[floors][];
        for (int f = 0; f < floors; f++) {
            fromLights[f] = distances(find(f, Room.LIGHTS).orElseThrow());
            fromNest[f] = distances(find(f, Room.NEST).orElseThrow());
        }
    }

    /** One floor. Returns where the stairs down from it arrive on the next. */
    private Cell furnish(int f, Cell arrival, Random random) {
        boolean last = f == floors - 1;
        Cell middle = middle(f);
        set(middle, last ? Room.VAULT : Room.ATRIUM);
        if (f > 0) {
            set(arrival, Room.LANDING);
        }
        if (last) {
            // the vault has one door, and the returns desk stands before it
            List<Side> sides = new ArrayList<>(List.of(Side.values()));
            Collections.shuffle(sides, random);
            Side side = sides.stream().filter(s -> room(middle.to(s)) == null).findFirst().orElseThrow();
            set(middle.to(side), Room.RETURNS);
            open(middle, side);
        }
        maze(f, arrival, last ? middle : null, random);
        int[] far = distances(arrival);
        List<Cell> free = new ArrayList<>();
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                Cell c = new Cell(f, x, z);
                if (room(c) == null) {
                    free.add(c);
                }
            }
        }
        Collections.shuffle(free, random);
        free.sort(Comparator.comparingInt((Cell c) -> far[at(c)]));
        // a node by the arrival; the lights and the way down as far off as the floor allows
        set(free.removeFirst(), Room.NODE);
        Cell stairs = null;
        if (!last) {
            // no corridor of stairs: the next floor needs this spot free, and its middle has a room to each side
            stairs = takeFar(free, random, c -> !adjacentToMiddle(c));
            set(stairs, Room.STAIRS);
        }
        set(takeFar(free, random, c -> true), Room.LIGHTS);
        set(takeFar(free, random, c -> true), Room.NEST);
        List<Cell> ends = new ArrayList<>(free.stream().filter(c -> Integer.bitCount(doors[at(c)]) == 1).toList());
        for (int n = 0; n < 2; n++) {
            Cell c = ends.isEmpty() ? free.get(random.nextInt(free.size())) : ends.removeFirst();
            free.remove(c);
            set(c, Room.ARCHIVE);
        }
        Collections.shuffle(free, random);
        set(free.removeFirst(), Room.CAMP);
        set(free.removeFirst(), Room.NODE);
        Cell shelved = free.stream().max(Comparator.comparingInt(c -> far[at(c)])).orElseThrow();
        free.remove(shelved);
        set(shelved, Room.STACKS);
        volumes.add(new Volume(f, shelved, random.nextInt(SHELVES)));
        for (Cell c : free) {
            set(c, random.nextInt(10) < 7 ? Room.STACKS : Room.READING);
        }
        return last ? null : new Cell(f + 1, stairs.x, stairs.z);
    }

    /** One of the farthest third of {@code free} (sorted, nearest first) that {@code fits}. */
    private static Cell takeFar(List<Cell> free, Random random, Predicate<Cell> fits) {
        List<Cell> good = free.stream().filter(fits).toList();
        Cell c = good.get(good.size() - 1 - random.nextInt(Math.max(1, good.size() / 3)));
        free.remove(c);
        return c;
    }

    private boolean adjacentToMiddle(Cell c) {
        return Math.abs(c.x - size / 2) + Math.abs(c.z - size / 2) == 1;
    }

    /** Doorways so that every room but {@code sealed} can be walked to, and some more so that there are ways round. */
    private void maze(int f, Cell from, Cell sealed, Random random) {
        boolean[] seen = new boolean[rooms.length];
        ArrayDeque<Cell> path = new ArrayDeque<>();
        path.push(from);
        seen[at(from)] = true;
        while (!path.isEmpty()) {
            Cell c = path.peek();
            List<Side> ways = new ArrayList<>();
            for (Side s : Side.values()) {
                Cell n = c.to(s);
                if (inside(n) && !n.equals(sealed) && !seen[at(n)]) {
                    ways.add(s);
                }
            }
            if (ways.isEmpty()) {
                path.pop();
                continue;
            }
            Side s = ways.get(random.nextInt(ways.size()));
            open(c, s);
            seen[at(c.to(s))] = true;
            path.push(c.to(s));
        }
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                Cell c = new Cell(f, x, z);
                for (Side s : List.of(Side.EAST, Side.SOUTH)) {
                    Cell n = c.to(s);
                    if (inside(n) && !c.equals(sealed) && !n.equals(sealed) && random.nextInt(4) == 0) {
                        open(c, s);
                    }
                }
            }
        }
    }

    private void open(Cell c, Side side) {
        doors[at(c)] |= 1 << side.ordinal();
        doors[at(c.to(side))] |= 1 << side.opposite().ordinal();
    }

    private void set(Cell c, Room room) {
        rooms[at(c)] = room;
    }

    private int at(Cell c) {
        return (c.floor * size + c.z) * size + c.x;
    }

    public boolean inside(Cell c) {
        return c.floor >= 0 && c.floor < floors && c.x >= 0 && c.x < size && c.z >= 0 && c.z < size;
    }

    /** Rooms to walk from {@code from} to each room of its floor; -1 where there is no way (the vault counts). */
    private int[] distances(Cell from) {
        int[] d = new int[rooms.length];
        Arrays.fill(d, -1);
        d[at(from)] = 0;
        ArrayDeque<Cell> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty()) {
            Cell c = next.poll();
            for (Side s : Side.values()) {
                if (door(c, s) && d[at(c.to(s))] < 0) {
                    d[at(c.to(s))] = d[at(c)] + 1;
                    next.add(c.to(s));
                }
            }
        }
        return d;
    }

    // ------------------------------------------------------------------ asking

    public long seed() {
        return seed;
    }

    public int size() {
        return size;
    }

    public int floors() {
        return floors;
    }

    public Cell middle(int floor) {
        return new Cell(floor, size / 2, size / 2);
    }

    public Cell vault() {
        return middle(floors - 1);
    }

    public Room room(Cell c) {
        return rooms[at(c)];
    }

    public boolean door(Cell c, Side side) {
        return (doors[at(c)] & 1 << side.ordinal()) != 0;
    }

    /** The one side of the vault that opens. */
    public Side vaultDoor() {
        return Arrays.stream(Side.values()).filter(s -> door(vault(), s)).findFirst().orElseThrow();
    }

    /** One volume a floor. */
    public List<Volume> volumes() {
        return Collections.unmodifiableList(volumes);
    }

    public Optional<Cell> find(int floor, Room room) {
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                Cell c = new Cell(floor, x, z);
                if (room(c) == room) {
                    return Optional.of(c);
                }
            }
        }
        return Optional.empty();
    }

    /** The shortest way between two rooms of one floor; empty if it is the same room or there is none. */
    public Optional<Way> way(Cell from, Cell to) {
        if (from.floor != to.floor || from.equals(to)) {
            return Optional.empty();
        }
        int[] d = distances(to);
        return Arrays.stream(Side.values()).filter(s -> door(from, s) && d[at(from.to(s))] >= 0)
                .min(Comparator.comparingInt(s -> d[at(from.to(s))])).map(s -> new Way(s, d[at(from.to(s))] + 1));
    }

    /** Rooms from the floor's lighting desk. */
    public int fromLights(Cell c) {
        return fromLights[c.floor][at(c)];
    }

    /** 0 beside the floor's nest, 1 as far from it as the floor goes. */
    public double farFromNest(Cell c) {
        int most = Arrays.stream(fromNest[c.floor]).max().orElse(1);
        return Math.max(0, fromNest[c.floor][at(c)]) / (double) Math.max(1, most);
    }

    /** A number of this room's own. */
    public long seed(Cell c) {
        return seed * 31 + at(c) * 0x5DEECE66DL + 11;
    }
}
