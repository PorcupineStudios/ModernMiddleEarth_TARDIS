package com.porcupinestudios.tardisrb.interior;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Hull;
import com.porcupinestudios.tardisrb.progression.HullBlocks;
import com.porcupinestudios.tardisrb.progression.InteriorVersion;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.RoomTheme;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Room and corridor themes (Kayla 2026-12-17; data {@code tardis/theme/}, {@link RoomTheme}). Every room template and
 * the hull are built in the base theme's blocks (tuning {@code interior.base_theme}, {@code tardis_rb:standard}); a
 * theme swaps each block that fills one of the base theme's slots for its own block of that slot as it is placed, and
 * may replace a whole room ({@code rooms}) or the whole hull ({@code hull}) with its own design.
 * <p>
 * Which theme dresses a part of a TARDIS (a room: {@link #room}, the corridors: {@link #CORRIDORS}) is asked per part,
 * like the console's styles ({@code console/ConsoleStyles}): registered resolvers first (a patchwork resolver can
 * answer each part differently), else the console room version's {@code theme}, else the base theme. What each part
 * was last built in is kept (a placed room's {@code theme}, the corridors' in module data); when the answer changes,
 * {@link #restyle} swaps the built blocks over in place, leaving the players' own.
 */
public final class Themes {
    /** Answers the theme of one part of a TARDIS, or empty to leave it to the next resolver. */
    @FunctionalInterface
    public interface Resolver {
        Optional<ResourceLocation> theme(TardisRecord tardis, String part);
    }

    /** The part name of the Architect's corridors (and the hallway stubs and the ducts under grid rooms). */
    public static final String CORRIDORS = "corridors";
    /** Where a TARDIS keeps the theme its corridors were built in ({@code corridors}). */
    public static final String MODULE = "tardis_rb:themes";

    private static final List<Resolver> RESOLVERS = new CopyOnWriteArrayList<>();
    private static final Map<ResourceLocation, Applied> APPLIED = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<BlockPos, BlockState>> TEMPLATES = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile int generation = -1;

    private Themes() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            TEMPLATES.clear();
            APPLIED.clear();
        });
    }

    /** Adds a resolver; the first one registered that answers wins. */
    public static void register(Resolver resolver) {
        RESOLVERS.add(resolver);
    }

    /** The part name of an added room. */
    public static String room(ResourceLocation room) {
        return "room/" + room;
    }

    /** The base theme: the one the templates and the hull are built in. */
    public static ResourceLocation base() {
        return TardisContent.tuning().interior().baseTheme();
    }

    /** The theme a part of this TARDIS should be in now. */
    public static ResourceLocation wanted(TardisRecord tardis, String part) {
        for (Resolver r : RESOLVERS) {
            Optional<ResourceLocation> t = r.theme(tardis, part);
            if (t.isPresent()) {
                return t.get();
            }
        }
        return Interiors.version(tardis).flatMap(InteriorVersion::theme).orElse(base());
    }

    /** The theme a placed room was built in (rooms from before themes: the base theme). */
    public static ResourceLocation built(TardisRecord.PlacedRoom placed) {
        return placed.theme().orElse(base());
    }

    /** The theme the corridors of this TARDIS were built in. */
    public static ResourceLocation builtCorridors(TardisRecord tardis) {
        String s = tardis.moduleData(MODULE).getString(CORRIDORS);
        ResourceLocation id = s.isEmpty() ? null : ResourceLocation.tryParse(s);
        return id == null ? base() : id;
    }

    private static void setBuiltCorridors(TardisRecord tardis, ResourceLocation theme) {
        CompoundTag tag = tardis.moduleData(MODULE);
        tag.putString(CORRIDORS, theme.toString());
        tardis.setModuleData(MODULE, tag);
    }

    /** A theme worked out (its parents, its slots against the base theme's), read once per data reload. */
    public static Applied applied(ResourceLocation id) {
        int now = TardisContent.get().generation();
        if (now != generation) {
            APPLIED.clear();
            generation = now;
        }
        return APPLIED.computeIfAbsent(id, Applied::new);
    }

    /** Every hull block of every theme (what regenerating may replace as the interior's own). */
    public static Set<Block> allHullBlocks() {
        Set<Block> out = new HashSet<>(applied(base()).hull(TardisContent.tuning().interior().hull()).blocks());
        for (ResourceLocation id : TardisContent.get().themes().keySet()) {
            out.addAll(applied(id).hull(TardisContent.tuning().interior().hull()).blocks());
        }
        return out;
    }

    /** One theme, ready to swap blocks. */
    public static final class Applied {
        private final ResourceLocation id;
        /** Base block -> this theme's state and the properties the theme's state sets itself. */
        private final Map<Block, Target> swaps = new HashMap<>();
        private final Map<ResourceLocation, ResourceLocation> rooms = new LinkedHashMap<>();
        private final Optional<Hull> hull;
        private final Map<ResourceLocation, Map<BlockPos, BlockState>> expected = new ConcurrentHashMap<>();

        private record Target(BlockState state, Set<Property<?>> fixed) {}

        Applied(ResourceLocation id) {
            this.id = id;
            Map<ResourceLocation, RoomTheme> all = TardisContent.get().themes();
            // the chain: this theme, its parent, ..., (cycles stop)
            List<RoomTheme> chain = new ArrayList<>();
            Set<ResourceLocation> seen = new HashSet<>();
            for (ResourceLocation at = id; at != null && seen.add(at) && all.containsKey(at); ) {
                RoomTheme t = all.get(at);
                chain.add(t);
                at = t.parent().orElse(null);
            }
            Map<String, String> slots = new LinkedHashMap<>();
            Optional<Hull> h = Optional.empty();
            for (int i = chain.size() - 1; i >= 0; i--) {                  // parents first, children override
                slots.putAll(chain.get(i).blocks());
                rooms.putAll(chain.get(i).rooms());
                h = chain.get(i).hull().isPresent() ? chain.get(i).hull() : h;
            }
            this.hull = h;
            if (id.equals(base())) {
                return;                                                     // the base theme swaps nothing
            }
            Map<String, String> baseSlots = Optional.ofNullable(all.get(base())).map(RoomTheme::blocks)
                    .orElse(Map.of());
            slots.forEach((slot, value) -> {
                String from = baseSlots.get(slot);
                if (from == null) {
                    warn("theme " + id + ": slot " + slot + " is not one of the base theme's");
                    return;
                }
                Optional<BlockStateParser.BlockResult> a = parse(from);
                Optional<BlockStateParser.BlockResult> b = parse(value);
                if (a.isEmpty() || b.isEmpty()) {
                    warn("theme " + id + ": slot " + slot + " names an unknown block (" + from + " -> " + value + ")");
                    return;
                }
                if (a.get().blockState().getBlock() != b.get().blockState().getBlock()
                        || !b.get().properties().isEmpty()) {
                    swaps.put(a.get().blockState().getBlock(),
                            new Target(b.get().blockState(), Set.copyOf(b.get().properties().keySet())));
                }
            });
        }

        public ResourceLocation id() {
            return id;
        }

        /** This theme's block for a base block (properties carried over), or the block itself if it fills no slot. */
        public BlockState swap(BlockState state) {
            Target t = swaps.get(state.getBlock());
            if (t == null) {
                return state;
            }
            BlockState out = t.state();
            for (Property<?> p : state.getProperties()) {
                if (!t.fixed().contains(p) && out.hasProperty(p)) {
                    out = copy(state, out, p);
                }
            }
            return out;
        }

        /** What shells, corridors and ducts are built from: the theme's own hull as given, else {@code base} swapped. */
        public HullBlocks hull(Hull base) {
            if (hull.isPresent()) {
                return HullBlocks.of(hull.get());
            }
            return swapped(base);
        }

        /** A room's hull: the shell's own (swapped), else the theme's hull. */
        public HullBlocks hull(Room room) {
            return room.shell().flatMap(Room.Shell::hull).map(this::swapped)
                    .orElseGet(() -> hull(TardisContent.tuning().interior().hull()));
        }

        private HullBlocks swapped(Hull base) {
            HullBlocks b = HullBlocks.of(base);
            return new HullBlocks(swap(b.wall()), swap(b.floor()), swap(b.ceiling()), swap(b.light()),
                    b.lightSpacing(), swap(b.ductWall()), swap(b.grating()));
        }

        /**
         * The structure this theme builds a template room from: its own design for the room ({@code rooms}), when it
         * has one the size of the room's template, else the room's template (swapped as placed).
         */
        public Optional<ResourceLocation> custom(MinecraftServer server, ResourceLocation roomId, Room room) {
            ResourceLocation own = rooms.get(roomId);
            if (own == null || room.template().isEmpty()) {
                return Optional.empty();
            }
            Optional<Vec3i> mine = server.getStructureManager().get(own).map(StructureTemplate::getSize);
            Optional<Vec3i> theirs = server.getStructureManager().get(room.template().get())
                    .map(StructureTemplate::getSize);
            if (mine.isEmpty() || !mine.equals(theirs)) {
                warn("theme " + id + ": room " + roomId + " -> " + own + (mine.isEmpty() ? " is missing"
                        : " is " + mine.get().toShortString() + ", not the room's size"));
                return Optional.empty();
            }
            return Optional.of(own);
        }

        /** Places a template room in this theme. */
        public void place(ServerLevel level, ResourceLocation roomId, Room room, Rooms.Placement at, int flags) {
            Optional<ResourceLocation> own = custom(level.getServer(), roomId, room);
            Optional<ResourceLocation> template = own.isPresent() ? own : room.template();
            template.flatMap(t -> level.getServer().getStructureManager().get(t)).ifPresent(t -> {
                StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(at.rotation());
                if (own.isEmpty() && !swaps.isEmpty()) {
                    settings.addProcessor(new ThemeProcessor(id));
                }
                t.placeInWorld(level, at.corner(), at.corner(), settings, level.getRandom(), flags);
            });
        }

        /** Each block a template room is built with in this theme, by local position (unturned; air left out). */
        public Map<BlockPos, BlockState> expected(MinecraftServer server, ResourceLocation roomId, Room room) {
            return expected.computeIfAbsent(roomId, k -> {
                Optional<ResourceLocation> own = custom(server, roomId, room);
                if (own.isPresent()) {
                    return states(server, own.get());
                }
                if (room.template().isEmpty()) {
                    return Map.of();
                }
                Map<BlockPos, BlockState> out = new HashMap<>();
                states(server, room.template().get()).forEach((p, s) -> out.put(p, swap(s)));
                return out;
            });
        }
    }

    // ------------------------------------------------------------------ restyling what stands

    /**
     * Brings every part of this TARDIS's interior to the theme it should be in ({@link #wanted}): the blocks a room or
     * corridor was built with in its old theme become the new theme's, in place; blocks players placed or changed stay.
     * Cheap when nothing changed. Called before rooms are added or moved, and after regenerating.
     */
    public static void restyle(ServerLevel level, BlockPos origin, TardisRecord tardis) {
        MinecraftServer server = level.getServer();
        List<TardisRecord.PlacedRoom> rooms = new ArrayList<>(tardis.rooms());
        boolean changed = false;
        for (int i = 0; i < rooms.size(); i++) {
            TardisRecord.PlacedRoom placed = rooms.get(i);
            Optional<Room> room = TardisContent.room(placed.room());
            Optional<Rooms.Placement> at = Rooms.placement(server, origin, placed);
            if (room.isEmpty() || at.isEmpty()) {
                continue;
            }
            ResourceLocation from = built(placed);
            ResourceLocation to = wanted(tardis, room(placed.room()));
            if (from.equals(to)) {
                continue;
            }
            restyleRoom(level, placed, room.get(), at.get(), applied(from), applied(to));
            rooms.set(i, placed.in(to));
            changed = true;
        }
        if (changed) {
            tardis.rearrange(rooms, new LinkedHashSet<>(tardis.corridors()));
        }
        ResourceLocation from = builtCorridors(tardis);
        ResourceLocation to = wanted(tardis, CORRIDORS);
        if (!from.equals(to)) {
            restyleCorridors(level, origin, tardis, applied(from), applied(to));
            setBuiltCorridors(tardis, to);
        }
    }

    /** One room: its template's blocks (or its theme's own design), and its hull cells (shell, spur corridor, duct). */
    static void restyleRoom(ServerLevel level, TardisRecord.PlacedRoom placed, Room room, Rooms.Placement at,
            Applied from, Applied to) {
        MinecraftServer server = level.getServer();
        if (room.template().isPresent()) {
            Map<BlockPos, BlockState> was = from.expected(server, placed.room(), room);
            Map<BlockPos, BlockState> now = to.expected(server, placed.room(), room);
            Set<BlockPos> cells = new HashSet<>(was.keySet());
            cells.addAll(now.keySet());
            for (BlockPos local : cells) {
                BlockState a = was.get(local);
                BlockState b = now.get(local);
                if (a != null && b != null && a == b) {
                    continue;
                }
                BlockPos pos = at.at(local.getX(), local.getY(), local.getZ());
                BlockState have = level.getBlockState(pos);
                if (a == null ? !have.isAir() : !have.is(a.getBlock())) {
                    continue;                                           // a player's block, or theirs to keep
                }
                level.setBlock(pos, b == null ? Blocks.AIR.defaultBlockState() : b.rotate(at.rotation()),
                        Block.UPDATE_CLIENTS);
            }
        }
        List<BlockState> fromParts = from.hull(room).parts();
        List<BlockState> toParts = to.hull(room).parts();
        boolean shell = room.shell().isPresent();
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(at.room());
        at.corridor().ifPresent(boxes::add);
        for (BoundingBox box : boxes) {
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                    box.maxZ())) {
                BlockPos local = at.local(pos);
                if (!at.hullCell(shell, local.getX(), local.getY(), local.getZ())
                        && !(local.getY() == 0 && local.getX() >= at.ductX() && local.getX() <= at.ductX() + 1
                        && at.width() > 0)) {
                    continue;
                }
                swapPart(level, pos, fromParts, toParts);
            }
        }
    }

    /** The Architect's corridors: each corridor cell, the hallway stubs, and the ducts under rooms on the grid. */
    static void restyleCorridors(ServerLevel level, BlockPos origin, TardisRecord tardis, Applied from, Applied to) {
        Hull hull = TardisContent.tuning().interior().hull();
        List<BlockState> fromParts = from.hull(hull).parts();
        List<BlockState> toParts = to.hull(hull).parts();
        Grid.Geo g = Grid.geo(origin);
        int lo = g.floorY() - Rooms.DUCT_DEPTH;
        int hi = g.floorY() + g.height() + 1;
        Set<BlockPos> done = new HashSet<>();
        for (TardisRecord.Cell c : tardis.corridors()) {
            BlockPos m = g.cellMin(c);
            for (BlockPos pos : BlockPos.betweenClosed(m.getX(), lo, m.getZ(), m.getX() + g.cell(), hi,
                    m.getZ() + g.cell())) {
                if (done.add(pos.immutable())) {
                    swapPart(level, pos, fromParts, toParts);
                }
            }
        }
        for (Grid.Port p : Grid.ports(g, Grid.reserved(g, Grid.consoleBox(level.getServer(), origin,
                Interiors.room(tardis))))) {
            for (long[] s : p.stub()) {
                for (BlockPos pos : BlockPos.betweenClosed((int) s[0] - 1, lo, (int) s[1] - 1, (int) s[0] + 1, hi,
                        (int) s[1] + 1)) {
                    if (done.add(pos.immutable())) {
                        swapPart(level, pos, fromParts, toParts);
                    }
                }
            }
        }
        // the ducts carried under rooms on the grid (and their grating in the room's floor)
        for (TardisRecord.PlacedRoom placed : tardis.rooms()) {
            if (placed.grid().isEmpty()) {
                continue;
            }
            Rooms.placement(level.getServer(), origin, placed).ifPresent(at -> {
                BoundingBox b = Grid.box(at);
                for (BlockPos pos : BlockPos.betweenClosed(b.minX(), lo, b.minZ(), b.maxX(), g.floorY(), b.maxZ())) {
                    if (pos.getY() == g.floorY()) {
                        BlockState have = level.getBlockState(pos);
                        if (have.is(fromParts.get(5).getBlock())) {
                            level.setBlock(pos, carry(have, toParts.get(5)), Block.UPDATE_CLIENTS);
                        }
                    } else if (done.add(pos.immutable())) {
                        swapPart(level, pos, fromParts, toParts);
                    }
                }
            });
        }
    }

    /** Swaps a block that is one of the old hull's parts for the same part of the new hull. */
    private static void swapPart(ServerLevel level, BlockPos pos, List<BlockState> from, List<BlockState> to) {
        BlockState have = level.getBlockState(pos);
        if (have.isAir()) {
            return;
        }
        for (int k = 0; k < from.size(); k++) {
            if (have.is(from.get(k).getBlock())) {
                if (from.get(k).getBlock() != to.get(k).getBlock() || from.get(k) != to.get(k)) {
                    level.setBlock(pos, carry(have, to.get(k)), Block.UPDATE_CLIENTS);
                }
                return;
            }
        }
    }

    /** {@code to} with the properties of {@code have} it shares (a catwalk's frame sides, a stair's facing). */
    static BlockState carry(BlockState have, BlockState to) {
        BlockState out = to;
        for (Property<?> p : have.getProperties()) {
            if (out.hasProperty(p)) {
                out = copy(have, out, p);
            }
        }
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.setValue(p, from.getValue(p));
    }

    // ------------------------------------------------------------------ helpers

    static Optional<BlockStateParser.BlockResult> parse(String state) {
        try {
            return Optional.of(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false));
        } catch (CommandSyntaxException e) {
            return Optional.empty();
        }
    }

    /** A template's block states by local position (air and structure voids left out), read once. */
    public static Map<BlockPos, BlockState> states(MinecraftServer server, ResourceLocation id) {
        return TEMPLATES.computeIfAbsent(id, k -> {
            Map<BlockPos, BlockState> out = new HashMap<>();
            server.getStructureManager().get(k).ifPresent(s -> {
                CompoundTag tag = s.save(new CompoundTag());
                ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                BlockState[] byIndex = new BlockState[palette.size()];
                for (int i = 0; i < palette.size(); i++) {
                    byIndex[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i));
                }
                for (Tag b : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) b;
                    ListTag p = c.getList("pos", Tag.TAG_INT);
                    BlockState state = byIndex[c.getInt("state")];
                    if (!state.isAir() && !state.is(Blocks.STRUCTURE_VOID)) {
                        out.put(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)), state);
                    }
                }
            });
            return Map.copyOf(out);
        });
    }

    private static void warn(String message) {
        if (WARNED.add(message)) {
            TardisRB.LOG.warn("[themes] {}", message);
        }
    }
}
