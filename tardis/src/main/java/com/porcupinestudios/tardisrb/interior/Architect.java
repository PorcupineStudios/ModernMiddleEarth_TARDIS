package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.core.TardisRecord.Cell;
import com.porcupinestudios.tardisrb.core.TardisRecord.GridSpot;
import com.porcupinestudios.tardisrb.core.TardisRecord.PlacedRoom;
import com.porcupinestudios.tardisrb.progression.ArchitectTuning;
import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.progression.HullBlocks;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The TARDIS Architect (docs/plans/tardis-architect.md; Kayla 2026-12-09: "a Tardis-Architect UI that allows you to
 * rearrange rooms using a grid-based system"): checks and applies a new arrangement of an interior's rooms and
 * corridor tiles on the grid ({@link Grid}), moving each moved room with everything in it, and places newly bought
 * rooms on the grid by themselves. Needs the {@code tardis_rb:architect} feature and tuning {@code architect.enabled}.
 */
public final class Architect {
    public static final ResourceLocation FEATURE = TardisRB.id("architect");
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private Architect() {}

    public static boolean enabled() {
        return TardisContent.tuning().architect().enabled();
    }

    /**
     * One interior as the Architect sees it: its grid, the console room's box and cells, the hallway ports, the rooms
     * (with their sizes; empty if the room's data or template is gone), the cells of rooms placed before the grid
     * (by room index; they stay put unless moved) and the corridor tiles.
     */
    public record Scene(Grid.Geo geo, Optional<BoundingBox> console, Set<Cell> reserved, List<Grid.Port> ports,
            List<PlacedRoom> rooms, List<Optional<Vec3i>> sizes, Map<Integer, List<BoundingBox>> legacy,
            Set<Cell> tiles) {
        public Map<Integer, Set<Cell>> legacyCells() {
            Map<Integer, Set<Cell>> out = new HashMap<>();
            legacy.forEach((i, boxes) -> {
                Set<Cell> c = new HashSet<>();
                boxes.forEach(b -> c.addAll(Grid.covered(geo, b)));
                out.put(i, c);
            });
            return out;
        }
    }

    public static Scene scene(ServerLevel level, BlockPos origin, TardisRecord t) {
        MinecraftServer server = level.getServer();
        Grid.Geo g = Grid.geo(origin);
        Optional<BoundingBox> console = Grid.consoleBox(server, origin, Interiors.room(t));
        Set<Cell> reserved = Grid.reserved(g, console);
        List<Optional<Vec3i>> sizes = new ArrayList<>();
        Map<Integer, List<BoundingBox>> legacy = new HashMap<>();
        for (int i = 0; i < t.rooms().size(); i++) {
            PlacedRoom r = t.rooms().get(i);
            sizes.add(TardisContent.room(r.room()).flatMap(x -> Rooms.size(server, x)));
            if (r.grid().isEmpty()) {
                Optional<Rooms.Placement> at = Rooms.placement(server, origin, r);
                if (at.isPresent()) {
                    List<BoundingBox> boxes = new ArrayList<>(List.of(at.get().room()));
                    at.get().corridor().ifPresent(boxes::add);
                    legacy.put(i, boxes);
                }
            }
        }
        return new Scene(g, console, reserved, Grid.ports(g, reserved), List.copyOf(t.rooms()), sizes, legacy,
                Set.copyOf(t.corridors()));
    }

    /** A new arrangement: where each room goes (by index; empty keeps a room placed before the grid where it is). */
    public record Proposal(List<Optional<GridSpot>> spots, Set<Cell> tiles) {
        /** The arrangement standing now. */
        public static Proposal of(Scene s) {
            List<Optional<GridSpot>> spots = new ArrayList<>();
            s.rooms().forEach(r -> spots.add(r.grid()));
            return new Proposal(spots, s.tiles());
        }
    }

    /** Which rooms a proposal moves (placed elsewhere or turned; a room from before the grid put on it). */
    public static List<Integer> moved(Scene s, Proposal p) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < s.rooms().size(); i++) {
            if (p.spots().get(i).isPresent() && !p.spots().get(i).equals(s.rooms().get(i).grid())) {
                out.add(i);
            }
        }
        return out;
    }

    /** The charge a proposal costs: each moved room by the cells it covers, each new corridor tile. */
    public static long charge(Scene s, Proposal p) {
        ArchitectTuning a = TardisContent.tuning().architect();
        long charge = 0;
        for (int i : moved(s, p)) {
            Optional<Vec3i> size = s.sizes().get(i);
            if (size.isPresent()) {
                int[] f = Grid.footprint(s.geo(), size.get(), 0);
                charge += (long) a.moveCharge() * f[0] * f[1];
            }
        }
        for (Cell c : p.tiles()) {
            if (!s.tiles().contains(c)) {
                charge += a.corridorCharge();
            }
        }
        return charge;
    }

    /** The cells each room covers in a proposal (rooms before the grid that stay: the cells under them). */
    static Map<Integer, Set<Cell>> covers(Scene s, Proposal p) {
        Map<Integer, Set<Cell>> out = new HashMap<>();
        Map<Integer, Set<Cell>> legacy = s.legacyCells();
        for (int i = 0; i < s.rooms().size(); i++) {
            if (p.spots().get(i).isPresent() && s.sizes().get(i).isPresent()) {
                out.put(i, Grid.cells(s.geo(), p.spots().get(i).get(), s.sizes().get(i).get()));
            } else if (legacy.containsKey(i)) {
                out.put(i, legacy.get(i));
            }
        }
        return out;
    }

    /** What is wrong with a proposal (empty if it can be applied). */
    public static List<Component> problems(ServerLevel level, Scene s, Proposal p) {
        List<Component> out = new ArrayList<>();
        Grid.Geo g = s.geo();
        Map<Integer, Set<Cell>> covers = covers(s, p);
        Map<Cell, Integer> owner = new HashMap<>();
        for (Map.Entry<Integer, Set<Cell>> e : covers.entrySet()) {
            String name = name(s.rooms().get(e.getKey()).room());
            for (Cell c : e.getValue()) {
                boolean grid = p.spots().get(e.getKey()).isPresent();
                if (grid && (s.reserved().contains(c) || !g.inReach(c))) {
                    out.add(Component.translatableWithFallback("tardis_rb.architect.outside",
                            "%s is on the console room or outside the plot", name));
                    break;
                }
                Integer other = owner.put(c, e.getKey());
                if (other != null) {
                    out.add(Component.translatableWithFallback("tardis_rb.architect.overlap", "%s overlaps %s", name,
                            name(s.rooms().get(other).room())));
                    break;
                }
            }
        }
        for (Cell c : p.tiles()) {
            if (s.reserved().contains(c) || owner.containsKey(c) || !g.inReach(c)) {
                out.add(Component.translatableWithFallback("tardis_rb.architect.tile",
                        "A corridor at %s, %s runs into a room", c.x(), c.z()));
                break;
            }
        }
        // every room on the grid must be joined to the console room, through its doors (a room never leads on)
        Map<Cell, Set<Direction>> doors = doors(level.getServer(), s, p);
        Set<Cell> reached = new HashSet<>();
        ArrayDeque<Cell> todo = new ArrayDeque<>();
        Set<Integer> joined = new HashSet<>();
        for (Grid.Port port : s.ports()) {
            if (p.tiles().contains(port.cell())) {
                todo.add(port.cell());
            } else if (owner.containsKey(port.cell()) && Grid.door(doors, port.cell(), port.facing().getOpposite())) {
                join(owner.get(port.cell()), covers, doors, p.tiles(), joined, todo);
            }
        }
        while (!todo.isEmpty()) {
            Cell c = todo.poll();
            if (!reached.add(c)) {
                continue;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Cell n = new Cell(c.x() + d.getStepX(), c.z() + d.getStepZ());
                if (p.tiles().contains(n)) {
                    todo.add(n);
                } else if (owner.containsKey(n) && Grid.door(doors, n, d.getOpposite())) {
                    join(owner.get(n), covers, doors, p.tiles(), joined, todo);
                }
            }
        }
        for (int i = 0; i < s.rooms().size(); i++) {
            if (p.spots().get(i).isPresent() && !joined.contains(i)) {
                out.add(Component.translatableWithFallback("tardis_rb.architect.unjoined",
                        "%s isn't joined to the console room by a corridor", name(s.rooms().get(i).room())));
            }
        }
        for (Cell c : p.tiles()) {
            if (!reached.contains(c)) {
                out.add(Component.translatableWithFallback("tardis_rb.architect.loose",
                        "A corridor at %s, %s leads nowhere", c.x(), c.z()));
                break;
            }
        }
        // a corridor taken away must be empty of what players built in it
        Grid.Plan before = plan(level.getServer(), s, Proposal.of(s));
        Grid.Plan after = plan(level.getServer(), s, p);
        List<BoundingBox> solid = solid(level.getServer(), s, Proposal.of(s));
        for (long k : before.passage()) {
            if (after.passage().contains(k) || Grid.inside(solid, Grid.kx(k), Grid.kz(k))) {
                continue;
            }
            for (int dy = 1; dy <= g.height(); dy++) {
                if (!level.getBlockState(new BlockPos(Grid.kx(k), g.floorY() + dy, Grid.kz(k))).isAir()) {
                    Cell c = g.cellAt(Grid.kx(k), Grid.kz(k));
                    out.add(Component.translatableWithFallback("tardis_rb.architect.busy",
                            "Clear the corridor at %s, %s before taking it away", c.x(), c.z()));
                    return out;
                }
            }
        }
        return out;
    }

    /** A room reached: the tiles beyond its doors are reached too. */
    private static void join(int room, Map<Integer, Set<Cell>> covers, Map<Cell, Set<Direction>> doors, Set<Cell> tiles,
            Set<Integer> joined, ArrayDeque<Cell> todo) {
        if (!joined.add(room)) {
            return;
        }
        for (Cell c : covers.get(room)) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Cell n = new Cell(c.x() + d.getStepX(), c.z() + d.getStepZ());
                if (tiles.contains(n) && Grid.door(doors, c, d)) {
                    todo.add(n);
                }
            }
        }
    }

    private static String name(ResourceLocation id) {
        return Component.translatableWithFallback("tardis_rb.room_name." + id.getNamespace() + "." + id.getPath(),
                id.getPath()).getString();
    }

    /** Each room's box in a proposal (rooms before the grid that stay: their own boxes) plus the console room's. */
    static List<BoundingBox> solid(MinecraftServer server, Scene s, Proposal p) {
        List<BoundingBox> out = new ArrayList<>();
        s.console().ifPresent(out::add);
        for (int i = 0; i < s.rooms().size(); i++) {
            Optional<Vec3i> size = s.sizes().get(i);
            if (p.spots().get(i).isPresent() && size.isPresent()) {
                out.add(Grid.box(Grid.placement(s.geo(), p.spots().get(i).get(), size.get())));
            } else if (s.legacy().containsKey(i)) {
                out.addAll(s.legacy().get(i));
            }
        }
        return out;
    }

    public static Grid.Plan plan(MinecraftServer server, Scene s, Proposal p) {
        Map<Cell, BoundingBox> cells = new HashMap<>();
        Map<Cell, Set<Direction>> doors = doors(server, s, p);
        for (int i = 0; i < s.rooms().size(); i++) {
            Optional<Vec3i> size = s.sizes().get(i);
            if (p.spots().get(i).isPresent() && size.isPresent()) {
                GridSpot spot = p.spots().get(i).get();
                BoundingBox box = Grid.box(Grid.placement(s.geo(), spot, size.get()));
                Grid.cells(s.geo(), spot, size.get()).forEach(c -> cells.put(c, box));
            }
        }
        return Grid.plan(s.geo(), p.tiles(), cells, doors, s.ports(), solid(server, s, p));
    }

    /** The cells of the rooms a proposal puts on the grid, each to the walls of its room with doors. */
    static Map<Cell, Set<Direction>> doors(MinecraftServer server, Scene s, Proposal p) {
        Map<Cell, Set<Direction>> out = new HashMap<>();
        for (int i = 0; i < s.rooms().size(); i++) {
            Optional<Vec3i> size = s.sizes().get(i);
            Optional<Room> room = TardisContent.room(s.rooms().get(i).room());
            if (p.spots().get(i).isPresent() && size.isPresent() && room.isPresent()) {
                GridSpot spot = p.spots().get(i).get();
                Set<Direction> d = Rooms.doors(server, room.get(), Grid.rotation(spot.turns()));
                Grid.cells(s.geo(), spot, size.get()).forEach(c -> out.put(c, d));
            }
        }
        return out;
    }

    /**
     * Applies a proposal: checks it, takes the charge, lifts every moved room with what is in it and sets it down at
     * its new place (players inside go along), takes down corridors no longer wanted and builds the new ones.
     */
    public static Repairs.Outcome apply(ServerLevel level, BlockPos origin, TardisRecord t, Proposal p,
            Optional<ServerPlayer> player) {
        MinecraftServer server = level.getServer();
        if (!enabled()) {
            return fail("tardis_rb.architect.off", "The Architect is turned off");
        }
        Scene s = scene(level, origin, t);
        if (p.spots().size() != s.rooms().size()) {
            return fail("tardis_rb.architect.stale", "The rooms changed meanwhile; look again");
        }
        List<Component> problems = problems(level, s, p);
        if (!problems.isEmpty()) {
            return new Repairs.Outcome(Optional.of(problems.get(0)));
        }
        Optional<Component> unpaid = Repairs.pay(t, Cost.of(TardisContent.tuning().architect().energy(), charge(s, p)),
                player);
        if (unpaid.isPresent()) {
            return new Repairs.Outcome(unpaid);
        }
        // what stands comes to the themes it should be in first, so moved rooms and new corridors match
        Themes.restyle(level, origin, t);
        s = scene(level, origin, t);
        Proposal now = Proposal.of(s);
        Grid.Plan before = plan(server, s, now);
        List<Integer> moved = moved(s, p);
        // lift every moved room first (so rooms can swap places), then set them down
        List<Lifted> lifted = new ArrayList<>();
        for (int i : moved) {
            Optional<Vec3i> size = s.sizes().get(i);
            if (size.isEmpty()) {
                continue;
            }
            PlacedRoom r = s.rooms().get(i);
            BoundingBox box;
            int turns;
            List<BoundingBox> extra = new ArrayList<>();
            if (r.grid().isPresent()) {
                box = Grid.box(Grid.placement(s.geo(), r.grid().get(), size.get()));
                turns = r.grid().get().turns();
            } else {
                Rooms.Placement at = Rooms.placement(server, origin, r).orElseThrow();
                box = at.room();
                turns = Grid.turns(at.rotation());
                at.corridor().ifPresent(extra::add);          // its spur corridor goes
            }
            lifted.add(lift(level, i, box, turns));
            extra.forEach(b -> clear(level, b));
        }
        // the corridors that go, outside the rooms that stay
        List<PlacedRoom> rooms = new ArrayList<>(s.rooms());
        for (int i : moved) {
            rooms.set(i, rooms.get(i).on(p.spots().get(i).get()));
        }
        Proposal staying = new Proposal(keepOnly(s, now, moved), now.tiles());
        Grid.remove(level, s.geo(), before, plan(server, s, p), solid(server, s, staying));
        for (Lifted l : lifted) {
            GridSpot spot = p.spots().get(l.index()).get();
            Rooms.Placement at = Grid.placement(s.geo(), spot, s.sizes().get(l.index()).get());
            set(level, l, Grid.box(at), spot.turns());
        }
        Grid.Plan after = plan(server, s, p);
        List<BoundingBox> solid = solid(server, s, p);
        HullBlocks hull = corridorHull(t);
        // what stands still: the old corridors, except where moved rooms were lifted from or set down
        List<BoundingBox> shifted = new ArrayList<>();
        lifted.forEach(l -> shifted.add(l.from()));
        for (int i : moved) {
            shifted.add(Grid.box(Grid.placement(s.geo(), p.spots().get(i).get(), s.sizes().get(i).get())));
        }
        Grid.Plan standing = before.without(shifted);
        Grid.build(level, s.geo(), after, standing, hull, solid, floors(level, s, p));
        for (int i = 0; i < s.rooms().size(); i++) {
            Optional<Vec3i> size = s.sizes().get(i);
            if (p.spots().get(i).isPresent() && size.isPresent()) {
                Room room = TardisContent.room(s.rooms().get(i).room()).orElse(null);
                Rooms.Placement at = Grid.placement(s.geo(), p.spots().get(i).get(), size.get());
                BoundingBox b = Grid.box(at);
                Grid.wallUp(level, s.geo(), b, after, room == null ? hull
                        : Rooms.hull(room, Themes.applied(Themes.built(s.rooms().get(i)))));
            }
        }
        t.rearrange(rooms, p.tiles());
        return Repairs.Outcome.OK;
    }

    /** The proposal's spots for rooms that don't move; moved ones keep their old spot (or none). */
    private static List<Optional<GridSpot>> keepOnly(Scene s, Proposal now, List<Integer> moved) {
        List<Optional<GridSpot>> out = new ArrayList<>(now.spots());
        for (int i : moved) {
            out.set(i, Optional.empty());
        }
        return out;
    }

    private static Repairs.Outcome fail(String key, String fallback) {
        return new Repairs.Outcome(Optional.of(Component.translatableWithFallback(key, fallback)));
    }

    /** Whether a block in a room is the room's own floor (a shell's hull floor, or the template's own block). */
    static BiPredicate<BlockPos, BlockState> floors(ServerLevel level, Scene s, Proposal p) {
        return (pos, state) -> {
            for (int i = 0; i < s.rooms().size(); i++) {
                Optional<Vec3i> size = s.sizes().get(i);
                Optional<Room> room = TardisContent.room(s.rooms().get(i).room());
                if (p.spots().get(i).isEmpty() || size.isEmpty() || room.isEmpty()) {
                    continue;
                }
                Rooms.Placement at = Grid.placement(s.geo(), p.spots().get(i).get(), size.get());
                BlockPos local = at.local(pos);
                if (local.getX() < 0 || local.getZ() < 0 || local.getX() >= size.get().getX()
                        || local.getZ() >= size.get().getZ() || local.getY() != 0) {
                    continue;
                }
                Themes.Applied theme = Themes.applied(Themes.built(s.rooms().get(i)));
                if (room.get().shell().isPresent()) {
                    return state.is(Rooms.hull(room.get(), theme).floor().getBlock());
                }
                BlockState mine = theme.expected(level.getServer(), s.rooms().get(i).room(), room.get()).get(local);
                return mine != null && state.is(mine.getBlock());
            }
            return false;
        };
    }

    // ------------------------------------------------------------------ moving a room with what is in it

    private record Lifted(int index, StructureTemplate blocks, int turns, BoundingBox from, List<ServerPlayer> riders) {}

    private static Lifted lift(ServerLevel level, int index, BoundingBox box, int turns) {
        StructureTemplate blocks = new StructureTemplate();
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        blocks.fillFromWorld(level, min, new Vec3i(box.getXSpan(), box.getYSpan(), box.getZSpan()), true,
                Blocks.AIR);
        AABB aabb = AABB.of(box);
        List<ServerPlayer> riders = level.getEntitiesOfClass(ServerPlayer.class, aabb.inflate(0, 2, 0));
        for (Entity e : level.getEntitiesOfClass(Entity.class, aabb, e -> !(e instanceof Player))) {
            e.discard();
        }
        clear(level, box);
        return new Lifted(index, blocks, turns, box, riders);
    }

    /** Empties a box without dropping anything (containers are emptied first: what was in them moved already). */
    static void clear(ServerLevel level, BoundingBox box) {
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                box.maxZ())) {
            if (!level.getBlockState(p).isAir()) {
                BlockEntity be = level.getBlockEntity(p);
                if (be != null) {
                    Clearable.tryClear(be);
                }
                level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
            }
        }
    }

    private static void set(ServerLevel level, Lifted l, BoundingBox to, int turns) {
        Rotation rot = Grid.rotation(turns - l.turns());
        Vec3i s = l.blocks().getSize();
        BlockPos a = StructureTemplate.transform(BlockPos.ZERO, Mirror.NONE, rot, BlockPos.ZERO);
        BlockPos b = StructureTemplate.transform(new BlockPos(s.getX() - 1, 0, s.getZ() - 1), Mirror.NONE, rot,
                BlockPos.ZERO);
        BlockPos at = new BlockPos(to.minX() - Math.min(a.getX(), b.getX()), to.minY(),
                to.minZ() - Math.min(a.getZ(), b.getZ()));
        l.blocks().placeInWorld(level, at, at, new StructurePlaceSettings().setRotation(rot), level.getRandom(),
                Block.UPDATE_CLIENTS);
        Vec3 from = new Vec3(l.from().minX(), l.from().minY(), l.from().minZ());
        for (ServerPlayer p : l.riders()) {
            Vec3 rel = StructureTemplate.transform(p.position().subtract(from), Mirror.NONE, rot, BlockPos.ZERO);
            Vec3 dest = Vec3.atLowerCornerOf(at).add(rel);
            p.teleportTo(level, dest.x, dest.y, dest.z, p.getYRot() + 90 * Math.floorMod(turns - l.turns(), 4),
                    p.getXRot());
        }
    }

    // ------------------------------------------------------------------ new rooms

    /** Where a new room goes on the grid, and the corridor tiles to lay to join it. */
    public record Spot(GridSpot spot, Set<Cell> tiles) {}

    /**
     * The free spot nearest the console room for a room of {@code size}: next to a corridor tile, or at the end of the
     * shortest run of new tiles from a hallway port or a corridor, through free cells. A room never takes a port's own
     * cell (that cell is laid as corridor), so every hallway stays open for more rooms.
     */
    public static Optional<Spot> autoPlace(Scene s, Vec3i size) {
        return autoPlace(s, size, java.util.EnumSet.copyOf(Direction.Plane.HORIZONTAL.stream().toList()));
    }

    /** {@link #autoPlace(Scene, Vec3i)} for a room with doors in these walls (as its template stands). */
    public static Optional<Spot> autoPlace(Scene s, Vec3i size, Set<Direction> doors) {
        Grid.Geo g = s.geo();
        Proposal now = Proposal.of(s);
        Set<Cell> taken = new HashSet<>(s.reserved());
        covers(s, now).values().forEach(taken::addAll);
        taken.addAll(s.tiles());
        record Node(Cell cell, List<Cell> path) {}
        ArrayDeque<Node> todo = new ArrayDeque<>();
        Set<Cell> seen = new HashSet<>();
        for (Cell t : s.tiles()) {
            todo.add(new Node(t, List.of()));
            seen.add(t);
        }
        for (Grid.Port port : s.ports()) {
            if (!taken.contains(port.cell())) {
                // the port's cell becomes a corridor tile, so more rooms can join there later
                todo.add(new Node(port.cell(), List.of(port.cell())));
                seen.add(port.cell());
            }
        }
        int guard = 0;
        while (!todo.isEmpty() && guard++ < 20000) {
            Node n = todo.poll();
            Set<Cell> path = new LinkedHashSet<>(n.path());
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Cell next = new Cell(n.cell().x() + d.getStepX(), n.cell().z() + d.getStepZ());
                for (int turns : new int[] {0, 1, 2, 3}) {
                    Rotation rot = Grid.rotation(turns);
                    if (doors.stream().noneMatch(x -> rot.rotate(x) == d.getOpposite())) {
                        continue;                         // the wall against the corridor needs a door
                    }
                    int[] f = Grid.footprint(g, size, turns);
                    // the room beyond the node in direction d, its side against the node, nearest centred first
                    int span = d.getAxis() == Direction.Axis.X ? f[1] : f[0];
                    for (int k = 0; k < span; k++) {
                        int o = (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) + (span - 1) / 2;
                        if (o < 0 || o >= span) {
                            continue;
                        }
                        int sx = switch (d) {
                            case EAST -> next.x();
                            case WEST -> next.x() - f[0] + 1;
                            default -> next.x() - o;
                        };
                        int sz = switch (d) {
                            case SOUTH -> next.z();
                            case NORTH -> next.z() - f[1] + 1;
                            default -> next.z() - o;
                        };
                        GridSpot spot = new GridSpot(sx, sz, turns);
                        if (free(g, Grid.cells(g, spot, size), taken, path)) {
                            return Optional.of(new Spot(spot, path));
                        }
                    }
                }
                if (!seen.contains(next) && !taken.contains(next) && g.inReach(next)) {
                    seen.add(next);
                    List<Cell> p = new ArrayList<>(n.path());
                    p.add(next);
                    todo.add(new Node(next, p));
                }
            }
        }
        return Optional.empty();
    }

    private static boolean free(Grid.Geo g, Set<Cell> cells, Set<Cell> taken, Set<Cell> path) {
        for (Cell c : cells) {
            if (taken.contains(c) || path.contains(c) || !g.inReach(c)) {
                return false;
            }
        }
        return true;
    }

    /** Builds the corridors that {@code tiles} adds to what stands now (a newly bought room's run). */
    static void join(ServerLevel level, Scene before, TardisRecord t) {
        Scene after = scene(level, before.geo().origin(), t);
        Grid.Plan old = plan(level.getServer(), before, Proposal.of(before));
        Proposal p = Proposal.of(after);
        Grid.Plan now = plan(level.getServer(), after, p);
        Grid.build(level, after.geo(), now, old, corridorHull(t), solid(level.getServer(), after, p),
                floors(level, after, p));
    }

    /** Builds every corridor of a TARDIS again (a rebuilt interior). */
    static void rebuildCorridors(ServerLevel level, BlockPos origin, TardisRecord t) {
        Scene s = scene(level, origin, t);
        Proposal p = Proposal.of(s);
        Grid.build(level, s.geo(), plan(level.getServer(), s, p), Grid.Plan.NONE, corridorHull(t),
                solid(level.getServer(), s, p), floors(level, s, p));
    }

    /** What this TARDIS's corridors are built from: the tuning's hull in the theme they were built in. */
    static HullBlocks corridorHull(TardisRecord t) {
        return Themes.applied(Themes.builtCorridors(t)).hull(TardisContent.tuning().interior().hull());
    }
}
