package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.CatwalkBlock;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.event.RoomEvent;
import com.porcupinestudios.tardisrb.progression.HullBlocks;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Adding rooms. A room needs the {@code tardis_rb:add_room} feature, a free place under the room cap (the
 * {@code room_cap} stat, which counts the console room), its own requirements and its cost. Rooms grow out from the
 * open ends of the console room's hallways (Aaron 2026-11-04, {@code interior.room_anchors}): slot 1 at the first
 * hallway, slot 2 at the second and so on round. Rooms have their real size (2026-12-10, empty shells up to
 * megastructures): each starts where the last room on its hallway ended, centred on the hallway, and one that would
 * overlap another room is pushed out along a corridor of its own (a spur). A room is turned to face along its
 * hallway, and an opening the size of the hallway is cut through its front wall (and the back wall of the room before
 * it). A service duct runs under every room and corridor along the hallway's middle, 2 wide and 2 deep under a
 * grating players can lift, so lines between rooms run unbroken (docs/plans/engine-room-and-rooms.md); nothing is
 * carried between rooms any other way.
 */
public final class Rooms {
    public static final ResourceLocation ADD_ROOM = TardisRB.id("add_room");
    public static final ResourceLocation ROOM_HISTORY = TardisRB.id("room_added");

    private Rooms() {}

    /** How many rooms (console room included) this TARDIS may have now. */
    public static int cap(TardisRecord tardis) {
        return (int) Unlocks.stat(tardis, "room_cap");
    }

    /** Why this room can't be added now (ignoring its cost), or empty if it can. */
    public static Optional<Component> blocked(MinecraftServer server, TardisRecord tardis, ResourceLocation id,
            Optional<ServerPlayer> player) {
        Optional<Room> room = TardisContent.room(id);
        if (room.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.room.unknown", "There is no room %s",
                    id.toString()));
        }
        Unlocks.Result feature = Unlocks.check(server, tardis, ADD_ROOM, player);
        if (!feature.allowed()) {
            return Optional.of(feature.reason());
        }
        if (com.porcupinestudios.tardisrb.progression.Overrides.free(player)) {
            return Optional.empty();                                             // creative players and commands
        }
        if (tardis.roomCount() >= cap(tardis)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.room.cap",
                    "No space for another room (%s of %s); repair the room systems further", tardis.roomCount(),
                    cap(tardis)));
        }
        if (room.get().requirements().isPresent()
                && !room.get().requirements().get().test(Unlocks.context(server, tardis, player))) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.room.requirements",
                    "Something else has to come first"));
        }
        return Optional.empty();
    }

    /** Adds a room to the TARDIS's own interior, building the interior first if needed. */
    public static Repairs.Outcome add(MinecraftServer server, TardisRecord tardis, ResourceLocation id,
            Optional<ServerPlayer> player) {
        Optional<Component> blocked = blocked(server, tardis, id, player);
        if (blocked.isPresent()) {
            return new Repairs.Outcome(blocked);
        }
        Optional<Interiors.Home> home = Interiors.ensureHome(server, tardis);
        if (home.isEmpty()) {
            return new Repairs.Outcome(Optional.of(Component.translatableWithFallback("tardis_rb.room.no_interior",
                    "The interior can't be reached")));
        }
        return add(home.get().level(), home.get().origin(), tardis, id, player);
    }

    /** Adds a room to an interior whose origin is {@code origin} (game tests build one anywhere). */
    public static Repairs.Outcome add(ServerLevel level, BlockPos origin, TardisRecord tardis, ResourceLocation id,
            Optional<ServerPlayer> player) {
        MinecraftServer server = level.getServer();
        Optional<Component> blocked = blocked(server, tardis, id, player);
        if (blocked.isPresent()) {
            return new Repairs.Outcome(blocked);
        }
        Room room = TardisContent.room(id).orElseThrow();
        Optional<Vec3i> size = size(server, room);
        if (size.isEmpty()) {
            TardisRB.LOG.error("[rooms] template {} of room {} is missing", room.template(), id);
            return new Repairs.Outcome(Optional.of(Component.translatableWithFallback("tardis_rb.room.no_template",
                    "This room's building plan is missing")));
        }
        int slot = tardis.rooms().stream().mapToInt(TardisRecord.PlacedRoom::slot).max().orElse(0) + 1;
        // on the Architect's grid when it is on (the free spot nearest the console, with a corridor to it), else
        // along the hallways
        Optional<Architect.Scene> scene = Architect.enabled() ? Optional.of(Architect.scene(level, origin, tardis))
                : Optional.empty();
        Optional<Architect.Spot> spot = scene.flatMap(sc -> Architect.autoPlace(sc, size.get(),
                doors(level.getServer(), room)));
        Optional<TardisRecord.Layout> layout = scene.isPresent() ? Optional.empty()
                : layout(level, origin, tardis.rooms(), slot, size.get());
        if (spot.isEmpty() && layout.isEmpty()) {
            return new Repairs.Outcome(Optional.of(Component.translatableWithFallback("tardis_rb.room.no_space",
                    "There is no space along the hallways for a room this big")));
        }
        RoomEvent.Pre pre = NeoForge.EVENT_BUS.post(new RoomEvent.Pre(tardis, id, slot,
                TardisContent.get().cost(room.cost())));
        if (pre.isCanceled()) {
            return new Repairs.Outcome(Optional.of(Component.translatableWithFallback("tardis_rb.room.cancelled",
                    "The room wasn't added")));
        }
        Optional<Component> unpaid = Repairs.pay(tardis, pre.cost(), player);
        if (unpaid.isPresent()) {
            return new Repairs.Outcome(unpaid);
        }
        // what stands first comes to the theme it should be in, so the new room and its corridor match it
        Themes.restyle(level, origin, tardis);
        Themes.Applied theme = Themes.applied(Themes.wanted(tardis, Themes.room(id)));
        TardisRecord.PlacedRoom placed = (spot.isPresent()
                ? new TardisRecord.PlacedRoom(id, slot).on(spot.get().spot())
                : new TardisRecord.PlacedRoom(id, slot, layout)).in(theme.id());
        Placement at = placement(server, origin, placed).orElseThrow();
        if (spot.isPresent()) {
            Grid.buildRoom(level, id, room, at, theme);
            tardis.addRoom(placed);
            tardis.addCorridors(spot.get().tiles());
            Architect.join(level, scene.get(), tardis);
        } else {
            build(level, id, room, at, theme);
            tardis.addRoom(placed);
        }
        CompoundTag tag = new CompoundTag();
        tag.putUUID("tardis", tardis.id());
        tag.putString("room", id.toString());
        tag.putInt("slot", slot);
        tag.putInt("spur", at.spur());
        HistoryLog.get(server).append(new HistoryEntry(server.overworld().getGameTime(), ROOM_HISTORY,
                level.dimension(), Optional.of(at.corner()), tag));
        return Repairs.Outcome.OK;
    }

    /** Builds a TARDIS's recorded rooms again in an interior whose origin is {@code origin} (a rebuilt plot). */
    public static void rebuild(ServerLevel level, BlockPos origin, TardisRecord tardis) {
        for (TardisRecord.PlacedRoom placed : tardis.rooms()) {
            Optional<Room> room = TardisContent.room(placed.room());
            Optional<Placement> at = placement(level.getServer(), origin, placed);
            if (room.isEmpty() || at.isEmpty()) {
                TardisRB.LOG.error("[rooms] can't rebuild room {}: it or its template is gone", placed.room());
                continue;
            }
            Themes.Applied theme = Themes.applied(Themes.built(placed));
            if (placed.grid().isPresent()) {
                Grid.buildRoom(level, placed.room(), room.get(), at.get(), theme);
            } else {
                build(level, placed.room(), room.get(), at.get(), theme);
            }
        }
        Architect.rebuildCorridors(level, origin, tardis);
    }

    /** Rooms built by {@link #preview}, by console origin; not saved (a builder's tool, lost on restart). */
    private static final java.util.Map<BlockPos, List<TardisRecord.PlacedRoom>> PREVIEWS = new java.util.HashMap<>();

    /**
     * Builds a room along the hallways of a console room standing at {@code origin} without a TARDIS, a cost or a cap
     * ({@code /tardis room_preview}): for pack makers and builders to see how rooms and shells lay out. Calls for the
     * same origin chain on, as bought rooms would.
     */
    public static Optional<Component> preview(ServerLevel level, BlockPos origin, ResourceLocation id) {
        Optional<Room> room = TardisContent.room(id);
        Optional<Vec3i> size = room.flatMap(r -> size(level.getServer(), r));
        if (size.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.room.unknown", "There is no room %s",
                    id.toString()));
        }
        List<TardisRecord.PlacedRoom> rooms = PREVIEWS.computeIfAbsent(origin.immutable(), k -> new ArrayList<>());
        int slot = rooms.size() + 1;
        Optional<TardisRecord.Layout> layout = layout(level, origin, rooms, slot, size.get());
        if (layout.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.room.no_space",
                    "There is no space along the hallways for a room this big"));
        }
        TardisRecord.PlacedRoom placed = new TardisRecord.PlacedRoom(id, slot, layout);
        build(level, id, room.get(), placement(level.getServer(), origin, placed).orElseThrow(),
                Themes.applied(Themes.base()));
        rooms.add(placed);
        return Optional.empty();
    }

    /** A room's outer size: width across its hallway, height, depth along it (empty if its template is missing). */
    public static Optional<Vec3i> size(MinecraftServer server, Room room) {
        if (room.shell().isPresent()) {
            Room.Shell s = room.shell().get();
            return Optional.of(new Vec3i(s.width(), s.height(), s.depth()));
        }
        return room.template().flatMap(t -> server.getStructureManager().get(t)).map(StructureTemplate::getSize);
    }

    private static final java.util.Map<ResourceLocation, java.util.Set<Direction>> DOORS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The walls of a room corridors may come through, as its template stands (Kayla 2026-12-10: "rooms don't show which
     * faces have doors and hallways try to connect to rooms even dead-ending into walls"): the room's {@code doors},
     * else every wall of a shell, else each wall of a template whose inside is clear (air two high) behind the
     * corridor's lane, so a corridor never ends at the library's shelves. Read once per template.
     */
    public static java.util.Set<Direction> doors(MinecraftServer server, Room room) {
        if (room.doors().isPresent()) {
            java.util.Set<Direction> set = java.util.EnumSet.noneOf(Direction.class);
            set.addAll(room.doors().get());
            return set;
        }
        if (room.shell().isPresent() || room.template().isEmpty()) {
            return java.util.EnumSet.copyOf(Direction.Plane.HORIZONTAL.stream().toList());
        }
        return DOORS.computeIfAbsent(room.template().get(), id -> {
            java.util.Set<Direction> out = java.util.EnumSet.noneOf(Direction.class);
            server.getStructureManager().get(id).ifPresent(t -> {
                Vec3i s = t.getSize();
                Grid.Geo g = Grid.geo(BlockPos.ZERO);
                java.util.Set<BlockPos> solid = new java.util.HashSet<>();
                net.minecraft.nbt.CompoundTag tag = t.save(new net.minecraft.nbt.CompoundTag());
                net.minecraft.nbt.ListTag palette = tag.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
                for (net.minecraft.nbt.Tag b : tag.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    net.minecraft.nbt.CompoundTag c = (net.minecraft.nbt.CompoundTag) b;
                    String name = palette.getCompound(c.getInt("state")).getString("Name");
                    if (!name.equals("minecraft:air") && !name.equals("minecraft:structure_void")) {
                        net.minecraft.nbt.ListTag p = c.getList("pos", net.minecraft.nbt.Tag.TAG_INT);
                        solid.add(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)));
                    }
                }
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    boolean clear = true;
                    for (int l = g.lane(); l < g.lane() + g.width() && clear; l++) {
                        for (int y = 1; y <= 2 && clear; y++) {
                            BlockPos in = switch (d) {
                                case NORTH -> new BlockPos(l, y, 1);
                                case SOUTH -> new BlockPos(l, y, s.getZ() - 2);
                                case WEST -> new BlockPos(1, y, l);
                                default -> new BlockPos(s.getX() - 2, y, l);
                            };
                            clear = !solid.contains(in);
                        }
                    }
                    if (clear) {
                        out.add(d);
                    }
                }
            });
            return out;
        });
    }

    /** {@link #doors(MinecraftServer, Room)} as they face once the room is turned {@code rotation}. */
    public static java.util.Set<Direction> doors(MinecraftServer server, Room room, Rotation rotation) {
        java.util.Set<Direction> out = java.util.EnumSet.noneOf(Direction.class);
        doors(server, room).forEach(d -> out.add(rotation.rotate(d)));
        return out;
    }

    /** What a room's shell, corridor and duct are built from in {@code theme}. */
    public static HullBlocks hull(Room room, Themes.Applied theme) {
        return theme.hull(room);
    }

    /**
     * Where a room stands: its structure {@code corner} and {@code rotation} (local +z runs along the hallway,
     * {@code facing}), the hallway's opening ({@code width} x {@code height}, starting at local x {@code openX}, y 1),
     * its outer {@code size}, and the corridor before it ({@code spur} long, local z -spur to -1). The duct runs under
     * local x {@link #ductX()} and the next, from z -spur to the back wall.
     */
    public record Placement(BlockPos corner, Rotation rotation, Direction facing, int openX, int width, int height,
            Vec3i size, int spur) {
        /** A block of the room (local x, y, z in its template) in the world. */
        public BlockPos at(int x, int y, int z) {
            return corner.offset(StructureTemplate.transform(new BlockPos(x, y, z), Mirror.NONE, rotation,
                    BlockPos.ZERO));
        }

        /** A world position in the room's local x, y, z. */
        public BlockPos local(BlockPos pos) {
            return StructureTemplate.transform(pos.subtract(corner), Mirror.NONE, inverse(rotation), BlockPos.ZERO);
        }

        /** The first of the duct's two columns (local x). */
        public int ductX() {
            return openX + (width - 2) / 2;
        }

        /** The room itself, its duct included. */
        public BoundingBox room() {
            return box(0, -DUCT_DEPTH, 0, size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        }

        /** The corridor before the room, its walls and duct included (empty when there is none). */
        public Optional<BoundingBox> corridor() {
            return spur <= 0 ? Optional.empty()
                    : Optional.of(box(openX - 1, -DUCT_DEPTH, -spur, openX + width, height + 1, -1));
        }

        private BoundingBox box(int x0, int y0, int z0, int x1, int y1, int z1) {
            return BoundingBox.encapsulatingPositions(List.of(at(x0, y0, z0), at(x1, y1, z1))).orElseThrow();
        }

        /**
         * Whether a local cell is part of the bare hull the TARDIS built here: the duct's walls and floor, the
         * corridor's walls, floor and ceiling, and (for a shell) the shell's outer faces. Inside is the players' own.
         */
        public boolean hullCell(boolean shell, int x, int y, int z) {
            int d = ductX();
            if (width > 0 && y < 0 && y >= -DUCT_DEPTH && z >= -spur && z < size.getZ() && x >= d - 1 && x <= d + 2) {
                return y == -DUCT_DEPTH || x == d - 1 || x == d + 2;
            }
            if (z < 0 && z >= -spur && x >= openX - 1 && x <= openX + width && y >= 0 && y <= height + 1) {
                return x == openX - 1 || x == openX + width || y == 0 || y == height + 1;
            }
            if (!shell || x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ()) {
                return false;
            }
            return x == 0 || y == 0 || z == 0 || x == size.getX() - 1 || y == size.getY() - 1
                    || z == size.getZ() - 1;
        }
    }

    /** How far the duct reaches under the floor: 2 deep inside, a floor under that. */
    public static final int DUCT_DEPTH = 3;

    static Rotation inverse(Rotation r) {
        return switch (r) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> r;
        };
    }

    /** Where slot {@code slot} (1 and up) of a room saved without a layout stands (rooms from before 2026-12-10). */
    public static Placement placement(BlockPos origin, int slot, int roomWidth) {
        Tuning.Interior t = TardisContent.tuning().interior();
        int n = t.roomAnchors().size();
        return placement(origin, Math.floorMod(slot - 1, n), 1 + Math.max(0, slot - 1) / n * t.roomStep(), 0,
                new Vec3i(roomWidth, 5, t.roomStep()));
    }

    /** Where a placed room stands (empty if its room or template is gone). */
    public static Optional<Placement> placement(MinecraftServer server, BlockPos origin,
            TardisRecord.PlacedRoom placed) {
        if (placed.grid().isPresent()) {
            return TardisContent.room(placed.room()).flatMap(r -> size(server, r))
                    .map(size -> Grid.placement(Grid.geo(origin), placed.grid().get(), size));
        }
        if (placed.layout().isPresent()) {
            TardisRecord.Layout l = placed.layout().get();
            return Optional.of(placement(origin, l.anchor(), l.along(), l.spur(), l.size()));
        }
        Tuning.Interior t = TardisContent.tuning().interior();
        int n = t.roomAnchors().size();
        return TardisContent.room(placed.room()).flatMap(r -> size(server, r)).map(size -> placement(origin,
                Math.floorMod(placed.slot() - 1, n), 1 + Math.max(0, placed.slot() - 1) / n * t.roomStep(), 0, size));
    }

    /**
     * Where a room of {@code size} stands on hallway {@code anchor}, its front wall {@code along} blocks past the
     * hallway's open end, after a corridor {@code spur} long.
     */
    public static Placement placement(BlockPos origin, int anchorIndex, int along, int spur, Vec3i size) {
        List<Tuning.Interior.Anchor> anchors = TardisContent.tuning().interior().roomAnchors();
        Tuning.Interior.Anchor anchor = anchors.get(Math.floorMod(anchorIndex, anchors.size()));
        Direction f = anchor.facing();
        Rotation rotation = switch (f) {
            case NORTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.CLOCKWISE_90;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        // the room's local +x in the world, and the hallway's last cell furthest that way back (its first)
        BlockPos side = StructureTemplate.transform(new BlockPos(1, 0, 0), Mirror.NONE, rotation, BlockPos.ZERO);
        BlockPos lo = anchor.min();
        BlockPos hi = anchor.max();
        int width = Math.abs(f.getAxis() == Direction.Axis.X ? hi.getZ() - lo.getZ() : hi.getX() - lo.getX()) + 1;
        int height = hi.getY() - lo.getY() + 1;
        BlockPos first = new BlockPos(side.getX() < 0 ? hi.getX() : lo.getX(), lo.getY(),
                side.getZ() < 0 ? hi.getZ() : lo.getZ());
        int openX = Math.max(0, (size.getX() - width) / 2);
        BlockPos front = origin.offset(first).relative(f, along);
        BlockPos corner = front.subtract(StructureTemplate.transform(new BlockPos(openX, 1, 0), Mirror.NONE, rotation,
                BlockPos.ZERO));
        return new Placement(corner, rotation, f, openX, width, height, size, spur);
    }

    /**
     * Where the next room goes: on its slot's hallway if there is space there (where the last room on it ended, pushed
     * out along a spur as far as it takes not to overlap anything), else on the next hallway round. Empty if no
     * hallway has space inside the plot.
     */
    static Optional<TardisRecord.Layout> layout(ServerLevel level, BlockPos origin, List<TardisRecord.PlacedRoom> rooms,
            int slot, Vec3i size) {
        MinecraftServer server = level.getServer();
        Tuning.Interior t = TardisContent.tuning().interior();
        int n = t.roomAnchors().size();
        List<BoundingBox> taken = new ArrayList<>();
        server.getStructureManager().get(t.room()).ifPresent(r -> {
            BlockPos c = origin.offset(Interiors.offset(r));
            taken.add(BoundingBox.fromCorners(c, c.offset(r.getSize()).offset(-1, -1, -1)));
        });
        int[] ends = new int[n];
        java.util.Arrays.fill(ends, 1);
        for (TardisRecord.PlacedRoom placed : rooms) {
            Optional<Placement> at = placement(server, origin, placed);
            if (at.isEmpty()) {
                continue;
            }
            taken.add(at.get().room());
            at.get().corridor().ifPresent(taken::add);
            int anchor = placed.layout().map(TardisRecord.Layout::anchor).orElse(Math.floorMod(placed.slot() - 1, n));
            int along = placed.layout().map(TardisRecord.Layout::along)
                    .orElse(1 + Math.max(0, placed.slot() - 1) / n * t.roomStep());
            ends[Math.floorMod(anchor, n)] = Math.max(ends[Math.floorMod(anchor, n)], along + at.get().size().getZ());
        }
        int reach = t.plotSpacing() / 2 - 2;
        for (int k = 0; k < n; k++) {
            int anchor = Math.floorMod(slot - 1 + k, n);
            for (int spur = 0; ends[anchor] + spur < reach; spur++) {
                Placement at = placement(origin, anchor, ends[anchor] + spur, spur, size);
                List<BoundingBox> mine = new ArrayList<>(List.of(at.room()));
                at.corridor().ifPresent(mine::add);
                if (!inside(level, origin, reach, mine)) {
                    break;
                }
                boolean corridorBlocked = at.corridor().map(c -> taken.stream().anyMatch(c::intersects)).orElse(false);
                if (corridorBlocked) {
                    break;                                  // a longer corridor would run through it too
                }
                if (taken.stream().noneMatch(at.room()::intersects)) {
                    return Optional.of(new TardisRecord.Layout(anchor, ends[anchor] + spur, spur, size));
                }
            }
        }
        return Optional.empty();
    }

    private static boolean inside(ServerLevel level, BlockPos origin, int reach, List<BoundingBox> boxes) {
        for (BoundingBox b : boxes) {
            if (b.minX() < origin.getX() - reach || b.maxX() > origin.getX() + reach
                    || b.minZ() < origin.getZ() - reach || b.maxZ() > origin.getZ() + reach
                    || b.minY() < level.getMinBuildHeight() || b.maxY() >= level.getMaxBuildHeight()) {
                return false;
            }
        }
        return true;
    }

    /** Builds a room where {@code at} says: its template or shell, its corridor, the openings and the duct. */
    static void build(ServerLevel level, ResourceLocation id, Room room, Placement at, Themes.Applied theme) {
        HullBlocks hull = hull(room, theme);
        if (room.shell().isPresent()) {
            shell(level, at, hull);
        } else {
            theme.place(level, id, room, at, Block.UPDATE_CLIENTS);
        }
        BlockState wall = hull.wall();
        BlockState floor = hull.floor();
        BlockState ceiling = hull.ceiling();
        for (int z = -at.spur(); z < 0; z++) {                  // the spur corridor, open at both ends
            for (int x = at.openX() - 1; x <= at.openX() + at.width(); x++) {
                for (int y = 0; y <= at.height() + 1; y++) {
                    boolean side = x == at.openX() - 1 || x == at.openX() + at.width();
                    BlockState s = y == 0 ? floor : y == at.height() + 1 ? ceiling : side ? wall
                            : Blocks.AIR.defaultBlockState();
                    level.setBlock(at.at(x, y, z), s, Block.UPDATE_CLIENTS);
                }
            }
        }
        // the openings: this room's front wall, and what is before the corridor (the room before it, or the hallway)
        for (int x = at.openX(); x < at.openX() + at.width(); x++) {
            for (int y = 1; y <= at.height(); y++) {
                level.setBlock(at.at(x, y, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(at.at(x, y, -at.spur() - 1), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        duct(level, at, hull);
    }

    /** An empty shell: floor, walls and ceiling one block thick, lit every {@code light_spacing} blocks. */
    static void shell(ServerLevel level, Placement at, HullBlocks hull) {
        Vec3i s = at.size();
        int sp = hull.lightSpacing();
        BlockState wall = hull.wall();
        BlockState floor = hull.floor();
        BlockState ceiling = hull.ceiling();
        BlockState light = hull.light();
        int mx = s.getX() / 2;
        int mz = s.getZ() / 2;
        for (int x = 0; x < s.getX(); x++) {
            for (int z = 0; z < s.getZ(); z++) {
                boolean edgeX = x == 0 || x == s.getX() - 1;
                boolean edgeZ = z == 0 || z == s.getZ() - 1;
                boolean lit = Math.floorMod(x - mx, sp) == 0 && Math.floorMod(z - mz, sp) == 0;
                level.setBlock(at.at(x, 0, z), floor, Block.UPDATE_CLIENTS);
                level.setBlock(at.at(x, s.getY() - 1, z), lit && !edgeX && !edgeZ ? light : ceiling,
                        Block.UPDATE_CLIENTS);
                if (!edgeX && !edgeZ) {
                    continue;
                }
                // lights along the walls: every light_spacing blocks across, from 3 up, every light_spacing up
                boolean column = !(edgeX && edgeZ) && Math.floorMod(edgeX ? z - mz : x - mx, sp) == 0;
                for (int y = 1; y < s.getY() - 1; y++) {
                    boolean wallLit = column && y >= 3 && Math.floorMod(y - 3, sp) == 0;
                    level.setBlock(at.at(x, y, z), wallLit ? light : wall, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /**
     * The service duct under a room and its corridor: 2 wide (local x {@link Placement#ductX()} and the next), 2 deep
     * under a grating at floor level, walls and a floor of {@code duct_wall}; open at both ends so it carries on into
     * the hallway's duct before it and the next room's after it.
     */
    private static void duct(ServerLevel level, Placement at, HullBlocks hull) {
        int d = at.ductX();
        BlockState wall = hull.ductWall();
        BlockState grating = hull.grating();
        Direction across = at.facing().getClockWise();
        for (int z = -at.spur(); z < at.size().getZ(); z++) {
            for (int x = d - 1; x <= d + 2; x++) {
                boolean inner = x == d || x == d + 1;
                for (int y = -DUCT_DEPTH; y < 0; y++) {
                    level.setBlock(at.at(x, y, z), inner && y > -DUCT_DEPTH ? Blocks.AIR.defaultBlockState() : wall,
                            Block.UPDATE_CLIENTS);
                }
                if (inner) {
                    BlockPos p = at.at(x, 0, z);
                    BlockState g = grating;
                    if (g.getBlock() instanceof CatwalkBlock) {
                        // framed along the duct's sides only: it runs on into the next duct at both ends
                        BlockPos other = at.at(x == d ? d + 1 : d, 0, z);
                        Direction toOther = Direction.getNearest(other.getX() - p.getX(), 0, other.getZ() - p.getZ());
                        g = g.setValue(CatwalkBlock.PART, CatwalkBlock.part(p));
                        for (Direction dir : Direction.Plane.HORIZONTAL) {
                            g = g.setValue(CatwalkBlock.side(dir), dir.getAxis() == across.getAxis() && dir != toOther);
                        }
                    }
                    level.setBlock(p, g, Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
