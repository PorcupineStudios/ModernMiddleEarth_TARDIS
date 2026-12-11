package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.block.CatwalkBlock;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.core.TardisRecord.Cell;
import com.porcupinestudios.tardisrb.core.TardisRecord.GridSpot;
import com.porcupinestudios.tardisrb.progression.ArchitectTuning;
import com.porcupinestudios.tardisrb.progression.Hull;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The TARDIS Architect's grid (docs/plans/tardis-architect.md): the geometry of an interior's cells, where a room on a
 * cell stands, the console room's hallway ports, and the corridors built from tiles (passages along each tile's lane
 * with arms to every joined neighbour, a service duct under every arm, doorways where they meet a room).
 */
public final class Grid {
    private static final int FLAGS = Block.UPDATE_CLIENTS;

    private Grid() {}

    /**
     * One interior's grid: cell {@code (0, 0)} has its corner at {@code gx, gz} from the console ({@code origin}); the
     * deck's floor is at {@code floorY}; a corridor's passage is {@code width} wide from {@code lane} blocks into its
     * cell and {@code height} high, like the console room's hallways.
     */
    public record Geo(BlockPos origin, int cell, int gx, int gz, int floorY, int lane, int width, int height,
            int reach) {
        public BlockPos cellMin(Cell c) {
            return new BlockPos(origin.getX() + gx + cell * c.x(), floorY, origin.getZ() + gz + cell * c.z());
        }

        public Cell cellAt(int x, int z) {
            return new Cell(Math.floorDiv(x - origin.getX() - gx, cell), Math.floorDiv(z - origin.getZ() - gz, cell));
        }

        /** The first of the passage's two middle columns, from a cell's edge (the duct runs under it and the next). */
        public int duct() {
            return lane + (width - 2) / 2;
        }

        public boolean inReach(Cell c) {
            return Math.abs(c.x()) <= reach && Math.abs(c.z()) <= reach;
        }
    }

    public static Geo geo(BlockPos origin) {
        Tuning.Interior t = TardisContent.tuning().interior();
        ArchitectTuning a = TardisContent.tuning().architect();
        Tuning.Interior.Anchor anchor = t.roomAnchors().get(0);
        BlockPos lo = anchor.min();
        BlockPos hi = anchor.max();
        int width = Math.abs(anchor.facing().getAxis() == Direction.Axis.X ? hi.getZ() - lo.getZ()
                : hi.getX() - lo.getX()) + 1;
        return new Geo(origin, a.cell(), a.gridX(), a.gridZ(), origin.getY() + lo.getY() - 1, a.lane(), width,
                hi.getY() - lo.getY() + 1, a.reach());
    }

    public static Rotation rotation(int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static int turns(Rotation r) {
        return switch (r) {
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 2;
            case COUNTERCLOCKWISE_90 -> 3;
            default -> 0;
        };
    }

    /** How many cells a room of {@code size} covers across x and z, turned {@code turns} quarter turns. */
    public static int[] footprint(Geo g, Vec3i size, int turns) {
        int fx = Math.max(1, Math.ceilDiv(size.getX() - 1, g.cell()));
        int fz = Math.max(1, Math.ceilDiv(size.getZ() - 1, g.cell()));
        return Math.floorMod(turns, 2) == 1 ? new int[] {fz, fx} : new int[] {fx, fz};
    }

    public static Set<Cell> cells(Geo g, GridSpot spot, Vec3i size) {
        int[] f = footprint(g, size, spot.turns());
        Set<Cell> out = new HashSet<>();
        for (int x = 0; x < f[0]; x++) {
            for (int z = 0; z < f[1]; z++) {
                out.add(new Cell(spot.x() + x, spot.z() + z));
            }
        }
        return out;
    }

    /** Where a room of {@code size} stands on {@code spot}: its corner is the spot's cell corner, turned in place. */
    public static Rooms.Placement placement(Geo g, GridSpot spot, Vec3i size) {
        Rotation rot = rotation(spot.turns());
        BlockPos a = StructureTemplate.transform(BlockPos.ZERO, Mirror.NONE, rot, BlockPos.ZERO);
        BlockPos b = StructureTemplate.transform(new BlockPos(size.getX() - 1, 0, size.getZ() - 1), Mirror.NONE, rot,
                BlockPos.ZERO);
        BlockPos min = g.cellMin(new Cell(spot.x(), spot.z()));
        BlockPos corner = min.offset(-Math.min(a.getX(), b.getX()), 0, -Math.min(a.getZ(), b.getZ()));
        return new Rooms.Placement(corner, rot, Direction.NORTH, 0, 0, 0, size, 0);
    }

    /** A room's blocks in the world: its box, from the duct's floor under it up to its ceiling. */
    public static BoundingBox box(Rooms.Placement at) {
        Vec3i s = at.size();
        return BoundingBox.encapsulatingPositions(List.of(at.at(0, -Rooms.DUCT_DEPTH, 0),
                at.at(s.getX() - 1, s.getY() - 1, s.getZ() - 1))).orElseThrow();
    }

    /** Builds a bare room on its grid spot: its template, or the shell's hull. */
    public static void buildRoom(ServerLevel level, Room room, Rooms.Placement at) {
        if (room.shell().isPresent()) {
            Rooms.shell(level, at, Rooms.hull(room));
        } else {
            room.template().flatMap(t -> level.getServer().getStructureManager().get(t)).ifPresent(t ->
                    t.placeInWorld(level, at.corner(), at.corner(),
                            new StructurePlaceSettings().setRotation(at.rotation()), level.getRandom(), FLAGS));
        }
    }

    // ------------------------------------------------------------------ the console room: its cells and ports

    /** The console room's box in the world (from the console room template in use). */
    public static Optional<BoundingBox> consoleBox(MinecraftServer server, BlockPos origin) {
        return consoleBox(server, origin, TardisContent.tuning().interior().room());
    }

    /** The box of console room {@code room} in the world. */
    public static Optional<BoundingBox> consoleBox(MinecraftServer server, BlockPos origin,
            net.minecraft.resources.ResourceLocation room) {
        return server.getStructureManager().get(room).map(r -> {
            BlockPos c = origin.offset(Interiors.offset(r));
            return BoundingBox.fromCorners(c, c.offset(r.getSize()).offset(-1, -1, -1));
        });
    }

    /** The cells under the console room (no room or corridor may use them). */
    public static Set<Cell> reserved(Geo g, Optional<BoundingBox> console) {
        Set<Cell> out = new HashSet<>();
        console.ifPresent(b -> out.addAll(covered(g, b)));
        return out;
    }

    /** Every cell a box touches (walls on a cell line count for the cells on both sides). */
    public static Set<Cell> covered(Geo g, BoundingBox b) {
        Set<Cell> out = new HashSet<>();
        Cell lo = g.cellAt(b.minX(), b.minZ());
        Cell hi = g.cellAt(b.maxX(), b.maxZ());
        for (int x = lo.x(); x <= hi.x(); x++) {
            for (int z = lo.z(); z <= hi.z(); z++) {
                BlockPos m = g.cellMin(new Cell(x, z));
                // a box ending exactly on a cell's first line only shares that wall: the cell is still free
                if (m.getX() == b.maxX() || m.getZ() == b.maxZ()) {
                    continue;
                }
                out.add(new Cell(x, z));
            }
        }
        return out;
    }

    /**
     * Where a console room's hallway comes out on the grid: the first {@code cell} past the console room's cells, the
     * way the hallway leads ({@code facing}), and the {@code stub} that carries the hallway's passage on to that
     * cell's edge (2D block columns x, z).
     */
    public record Port(int anchor, Direction facing, Cell cell, List<long[]> stub) {}

    public static List<Port> ports(Geo g, Set<Cell> reserved) {
        List<Port> out = new ArrayList<>();
        List<Tuning.Interior.Anchor> anchors = TardisContent.tuning().interior().roomAnchors();
        for (int i = 0; i < anchors.size(); i++) {
            Tuning.Interior.Anchor a = anchors.get(i);
            Direction f = a.facing();
            BlockPos lo = g.origin().offset(a.min());
            BlockPos hi = g.origin().offset(a.max());
            // the hallway's last cells, then on until the cell is free
            int step = f.getAxisDirection().getStep();
            boolean alongX = f.getAxis() == Direction.Axis.X;
            int start = alongX ? (step > 0 ? hi.getX() : lo.getX()) : (step > 0 ? hi.getZ() : lo.getZ());
            int lat0 = alongX ? lo.getZ() : lo.getX();
            int lat1 = alongX ? hi.getZ() : hi.getX();
            int pos = start + step;
            Cell cell = alongX ? g.cellAt(pos, lat0) : g.cellAt(lat0, pos);
            int guard = 0;
            while (reserved.contains(cell) && guard++ < 1024) {
                pos += step;
                cell = alongX ? g.cellAt(pos, lat0) : g.cellAt(lat0, pos);
            }
            BlockPos m = g.cellMin(cell);
            int edge = alongX ? (step > 0 ? m.getX() : m.getX() + g.cell()) : (step > 0 ? m.getZ() : m.getZ() + g.cell());
            List<long[]> stub = new ArrayList<>();
            for (int p = start + step; p != edge; p += step) {
                for (int l = lat0; l <= lat1; l++) {
                    stub.add(alongX ? new long[] {p, l} : new long[] {l, p});
                }
            }
            out.add(new Port(i, f, cell, stub));
        }
        return out;
    }

    // ------------------------------------------------------------------ corridors

    /**
     * What the corridors are made of, as block columns (x, z packed): {@code passage} (open, floor under, ceiling
     * over, except where it cuts a room's wall), {@code duct} (grating at floor level, open 2 deep under it),
     * {@code walls} (wall columns either side), {@code lights} (ceiling lights), and {@code roomDuct}: the duct carried
     * across a room from each doorway to its far wall.
     */
    public record Plan(Set<Long> passage, Set<Long> duct, Set<Long> walls, Set<Long> lights, Set<Long> roomDuct) {
        public static final Plan NONE = new Plan(Set.of(), Set.of(), Set.of(), Set.of(), Set.of());

        /** This plan without the columns inside {@code boxes}. */
        public Plan without(List<BoundingBox> boxes) {
            return new Plan(drop(passage, boxes), drop(duct, boxes), drop(walls, boxes), drop(lights, boxes),
                    drop(roomDuct, boxes));
        }

        private static Set<Long> drop(Set<Long> keys, List<BoundingBox> boxes) {
            Set<Long> out = new HashSet<>();
            for (long k : keys) {
                if (!inside(boxes, kx(k), kz(k))) {
                    out.add(k);
                }
            }
            return out;
        }

        public Set<Long> all() {
            Set<Long> out = new HashSet<>(passage);
            out.addAll(duct);
            out.addAll(walls);
            out.addAll(lights);
            return out;
        }
    }

    public static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    public static int kx(long k) {
        return (int) (k >> 32);
    }

    public static int kz(long k) {
        return (int) k;
    }

    /**
     * The corridors for these tiles, joining rooms ({@code roomCells}: each covered cell to its room's box) and the
     * console room's ports. A corridor goes into a room only through a wall with a door ({@code roomDoors}: each
     * covered cell to the walls of its room that have one, as placed; missing: every wall). {@code solid} are the boxes
     * no corridor wall may go into (rooms, the console room).
     */
    public static Plan plan(Geo g, Set<Cell> tiles, Map<Cell, BoundingBox> roomCells,
            Map<Cell, Set<Direction>> roomDoors, List<Port> ports, List<BoundingBox> solid) {
        Set<Long> passage = new HashSet<>();
        Set<Long> duct = new HashSet<>();
        Set<Long> lights = new HashSet<>();
        Set<Long> roomDuct = new HashSet<>();
        int c = g.cell();
        int l0 = g.lane();
        int l1 = g.lane() + g.width() - 1;
        int d0 = g.duct();
        int d1 = d0 + 1;
        for (Cell t : tiles) {
            BlockPos m = g.cellMin(t);
            int x0 = m.getX();
            int z0 = m.getZ();
            fill(passage, x0 + l0, z0 + l0, x0 + l1, z0 + l1);
            fill(duct, x0 + d0, z0 + d0, x0 + d1, z0 + d1);
            lights.add(key(x0 + d0, z0 + d0));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Cell n = new Cell(t.x() + d.getStepX(), t.z() + d.getStepZ());
                boolean port = ports.stream().anyMatch(p -> p.cell().equals(t) && p.facing() == d.getOpposite());
                boolean door = roomCells.containsKey(n) && door(roomDoors, n, d.getOpposite());
                if (!tiles.contains(n) && !door && !port) {
                    continue;
                }
                switch (d) {
                    case NORTH -> {
                        fill(passage, x0 + l0, z0, x0 + l1, z0 + l0 - 1);
                        fill(duct, x0 + d0, z0, x0 + d1, z0 + d1);
                    }
                    case SOUTH -> {
                        fill(passage, x0 + l0, z0 + l1 + 1, x0 + l1, z0 + c);
                        fill(duct, x0 + d0, z0 + d0, x0 + d1, z0 + c);
                    }
                    case WEST -> {
                        fill(passage, x0, z0 + l0, x0 + l0 - 1, z0 + l1);
                        fill(duct, x0, z0 + d0, x0 + d1, z0 + d1);
                    }
                    default -> {
                        fill(passage, x0 + l1 + 1, z0 + l0, x0 + c, z0 + l1);
                        fill(duct, x0 + d0, z0 + d0, x0 + c, z0 + d1);
                    }
                }
                BoundingBox room = roomCells.get(n);
                if (room != null) {
                    int edge = switch (d) {
                        case NORTH -> z0;
                        case SOUTH -> z0 + c;
                        case WEST -> x0;
                        default -> x0 + c;
                    };
                    across(roomDuct, d, d.getAxis() == Direction.Axis.Z ? x0 + d0 : z0 + d0, edge, room);
                }
            }
        }
        for (Port p : ports) {
            boolean used = tiles.contains(p.cell())
                    || roomCells.containsKey(p.cell()) && door(roomDoors, p.cell(), p.facing().getOpposite());
            if (!used || p.stub().isEmpty()) {
                continue;
            }
            for (long[] s : p.stub()) {
                passage.add(key((int) s[0], (int) s[1]));
            }
            boolean alongX = p.facing().getAxis() == Direction.Axis.X;
            int lat = alongX ? (int) p.stub().get(0)[1] : (int) p.stub().get(0)[0];
            int mid = (g.width() - 2) / 2;
            for (long[] s : p.stub()) {
                int l = alongX ? (int) s[1] : (int) s[0];
                if (l == lat + mid || l == lat + mid + 1) {
                    duct.add(key((int) s[0], (int) s[1]));
                }
            }
            BoundingBox room = roomCells.get(p.cell());
            if (room != null) {
                long[] last = p.stub().get(p.stub().size() - 1);
                int edge = (alongX ? (int) last[0] : (int) last[1]) + p.facing().getAxisDirection().getStep();
                across(roomDuct, p.facing(), lat + mid, edge, room);
                for (int l = lat; l < lat + g.width(); l++) {          // the doorway in the room's wall
                    passage.add(alongX ? key(edge, l) : key(l, edge));
                }
                duct.add(alongX ? key(edge, lat + mid) : key(lat + mid, edge));
                duct.add(alongX ? key(edge, lat + mid + 1) : key(lat + mid + 1, edge));
            }
        }
        Set<Long> walls = new HashSet<>();
        for (long k : passage) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long n = key(kx(k) + dx, kz(k) + dz);
                    if (!passage.contains(n) && !inside(solid, kx(n), kz(n))) {
                        walls.add(n);
                    }
                }
            }
        }
        return new Plan(passage, duct, walls, lights, roomDuct);
    }

    /** Whether the room on {@code cell} has a door in its wall facing {@code face}. */
    public static boolean door(Map<Cell, Set<Direction>> roomDoors, Cell cell, Direction face) {
        Set<Direction> d = roomDoors.get(cell);
        return d == null || d.contains(face);
    }

    /** The cells of every room on the grid, each to the walls of its room that have doors (as placed). */
    public static Map<Cell, Set<Direction>> roomDoors(Geo g, MinecraftServer server,
            List<TardisRecord.PlacedRoom> rooms) {
        Map<Cell, Set<Direction>> out = new HashMap<>();
        for (TardisRecord.PlacedRoom r : rooms) {
            Optional<com.porcupinestudios.tardisrb.progression.Room> room = TardisContent.room(r.room());
            Optional<Vec3i> size = room.flatMap(x -> Rooms.size(server, x));
            if (r.grid().isEmpty() || size.isEmpty()) {
                continue;
            }
            Set<Direction> doors = Rooms.doors(server, room.get(), rotation(r.grid().get().turns()));
            for (Cell c : cells(g, r.grid().get(), size.get())) {
                out.put(c, doors);
            }
        }
        return out;
    }

    /** The duct's two columns ({@code lat} and the next) carried from a room's wall at {@code edge} to its far wall. */
    private static void across(Set<Long> out, Direction d, int lat, int edge, BoundingBox room) {
        boolean alongZ = d.getAxis() == Direction.Axis.Z;
        int far = switch (d) {
            case NORTH -> room.minZ();
            case SOUTH -> room.maxZ();
            case WEST -> room.minX();
            default -> room.maxX();
        };
        int step = d.getAxisDirection().getStep();
        for (int p = edge; p != far + step; p += step) {
            out.add(alongZ ? key(lat, p) : key(p, lat));
            out.add(alongZ ? key(lat + 1, p) : key(p, lat + 1));
        }
    }

    private static void fill(Set<Long> out, int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                out.add(key(x, z));
            }
        }
    }

    static boolean inside(List<BoundingBox> boxes, int x, int z) {
        for (BoundingBox b : boxes) {
            if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Builds what {@code plan} has and {@code before} (what is standing already) doesn't, so what players put in
     * standing corridors stays. Where a passage cuts a room's wall ({@code solid}) only the doorway is opened.
     * {@code roomFloor} says whether a block in a room is the room's own floor, which the room's duct may replace with
     * grating (a player's floor stays).
     */
    public static void build(ServerLevel level, Geo g, Plan plan, Plan before, Hull hull, List<BoundingBox> solid,
            BiPredicate<BlockPos, BlockState> roomFloor) {
        BlockState wall = Hull.state(hull.wall());
        BlockState floor = Hull.state(hull.floor());
        BlockState ceiling = Hull.state(hull.ceiling());
        BlockState light = Hull.state(hull.light());
        BlockState ductWall = Hull.state(hull.ductWall());
        BlockState air = Blocks.AIR.defaultBlockState();
        int y = g.floorY();
        int h = g.height();
        for (long k : plan.walls()) {
            if (before.walls().contains(k)) {
                continue;
            }
            for (int dy = 0; dy <= h + 1; dy++) {
                level.setBlock(new BlockPos(kx(k), y + dy, kz(k)), wall, FLAGS);
            }
        }
        for (long k : plan.passage()) {
            if (before.passage().contains(k)) {
                continue;
            }
            boolean inRoom = inside(solid, kx(k), kz(k));
            if (!inRoom) {
                level.setBlock(new BlockPos(kx(k), y, kz(k)), floor, FLAGS);
                level.setBlock(new BlockPos(kx(k), y + h + 1, kz(k)), plan.lights().contains(k) ? light : ceiling,
                        FLAGS);
            }
            for (int dy = 1; dy <= h; dy++) {
                level.setBlock(new BlockPos(kx(k), y + dy, kz(k)), air, FLAGS);
            }
        }
        Set<Long> ducts = new HashSet<>(plan.duct());
        ducts.addAll(plan.roomDuct());
        Set<Long> standing = new HashSet<>(before.duct());
        standing.addAll(before.roomDuct());
        Set<Long> fresh = new HashSet<>(ducts);
        fresh.removeAll(standing);
        for (long k : fresh) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long n = key(kx(k) + dx, kz(k) + dz);
                    // not into a duct that is there already (the console room's own, which this one carries on)
                    if (!ducts.contains(n) && !(level.getBlockState(new BlockPos(kx(n), y, kz(n))).getBlock()
                            instanceof CatwalkBlock)) {
                        for (int dy = 1; dy <= Rooms.DUCT_DEPTH; dy++) {
                            level.setBlock(new BlockPos(kx(n), y - dy, kz(n)), ductWall, FLAGS);
                        }
                    }
                }
            }
        }
        for (long k : fresh) {
            level.setBlock(new BlockPos(kx(k), y - 1, kz(k)), air, FLAGS);
            level.setBlock(new BlockPos(kx(k), y - 2, kz(k)), air, FLAGS);
            level.setBlock(new BlockPos(kx(k), y - 3, kz(k)), ductWall, FLAGS);
            BlockPos top = new BlockPos(kx(k), y, kz(k));
            boolean corridor = plan.duct().contains(k) && !inside(solid, kx(k), kz(k));
            boolean doorway = plan.duct().contains(k) && plan.passage().contains(k);
            if (corridor || doorway || roomFloor.test(top, level.getBlockState(top))) {
                level.setBlock(top, grating(hull, top, ducts), FLAGS);
            }
        }
    }

    /** The duct's grating at {@code p}, framed on the sides where the duct ends. */
    static BlockState grating(Hull hull, BlockPos p, Set<Long> ducts) {
        BlockState g = Hull.state(hull.grating());
        if (g.getBlock() instanceof CatwalkBlock) {
            g = g.setValue(CatwalkBlock.PART, CatwalkBlock.part(p));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                g = g.setValue(CatwalkBlock.side(d), !ducts.contains(key(p.getX() + d.getStepX(),
                        p.getZ() + d.getStepZ())));
            }
        }
        return g;
    }

    /**
     * Takes down what an old plan built and the new one doesn't (outside rooms and the console room), from the duct's
     * floor to the ceiling.
     */
    public static void remove(ServerLevel level, Geo g, Plan old, Plan now, List<BoundingBox> solid) {
        Set<Long> keep = now.all();
        Set<Long> oldDuct = new HashSet<>(old.duct());
        for (long k : old.duct()) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    oldDuct.add(key(kx(k) + dx, kz(k) + dz));
                }
            }
        }
        Set<Long> gone = old.all();
        gone.addAll(oldDuct);
        for (long k : gone) {
            if (keep.contains(k) || inside(solid, kx(k), kz(k))) {
                continue;
            }
            for (int dy = -Rooms.DUCT_DEPTH; dy <= g.height() + 1; dy++) {
                BlockPos p = new BlockPos(kx(k), g.floorY() + dy, kz(k));
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                }
            }
        }
    }

    /**
     * Closes a room's wall where a corridor no longer meets it: at every cell's lane along its sides, an open doorway
     * that isn't one now is walled up with the hull's wall.
     */
    public static void wallUp(ServerLevel level, Geo g, BoundingBox room, Plan plan, Hull hull) {
        BlockState wall = Hull.state(hull.wall());
        int y = g.floorY();
        List<long[]> lanes = new ArrayList<>();
        for (int x = room.minX(); x <= room.maxX(); x++) {
            lanes.add(new long[] {x, room.minZ()});
            lanes.add(new long[] {x, room.maxZ()});
        }
        for (int z = room.minZ(); z <= room.maxZ(); z++) {
            lanes.add(new long[] {room.minX(), z});
            lanes.add(new long[] {room.maxX(), z});
        }
        for (long[] w : lanes) {
            int x = (int) w[0];
            int z = (int) w[1];
            boolean onX = x == room.minX() || x == room.maxX();
            // only at the passage's lane of a cell
            int along = onX ? z : x;
            int base = onX ? g.origin().getZ() + g.gz() : g.origin().getX() + g.gx();
            int off = Math.floorMod(along - base, g.cell());
            if (off < g.lane() || off >= g.lane() + g.width() || plan.passage().contains(key(x, z))) {
                continue;
            }
            for (int dy = 1; dy <= g.height(); dy++) {
                BlockPos p = new BlockPos(x, y + dy, z);
                if (level.getBlockState(p).isAir()) {
                    level.setBlock(p, wall, FLAGS);
                }
            }
        }
    }

    /** Every room on the grid, by cell, with its box (for {@link #plan}). */
    public static Map<Cell, BoundingBox> roomCells(Geo g, MinecraftServer server, List<TardisRecord.PlacedRoom> rooms) {
        Map<Cell, BoundingBox> out = new HashMap<>();
        for (TardisRecord.PlacedRoom r : rooms) {
            if (r.grid().isEmpty()) {
                continue;
            }
            Optional<Vec3i> size = TardisContent.room(r.room()).flatMap(x -> Rooms.size(server, x));
            if (size.isEmpty()) {
                continue;
            }
            BoundingBox box = box(placement(g, r.grid().get(), size.get()));
            for (Cell c : cells(g, r.grid().get(), size.get())) {
                out.put(c, box);
            }
        }
        return out;
    }
}
