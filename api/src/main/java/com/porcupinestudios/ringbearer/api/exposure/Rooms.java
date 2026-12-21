package com.porcupinestudios.ringbearer.api.exposure;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Rooms keep out the weather (api/docs/exposure.md; data {@code data/<ns>/ringbearer/exposure/rooms.json}, every
 * namespace's file merged). The air a player stands in is flood-filled through every block air passes (air, plants,
 * torches, carpets) up to {@code max_volume} blocks and {@code max_radius} from them; what stops it is the room's
 * walls, floor and roof. Leaks: air under the open sky (a hole in the roof, counted once a column, {@code sky_weight}
 * times), and blocks air goes through though they bound the room (open doors and trapdoors, fences, bars, leaves:
 * {@code leaky}, counted {@code leak_weight} times). Running past the volume or radius, or more than {@code max_sky}
 * columns of open sky (or standing under it), is being outdoors. A room's shelter is 1 - {@code leak_gain} x its
 * leaks' share of its bounds; its walls' insulation is the mean of their blocks' ({@code walls}: wool, thatch and snow
 * warm, stone middling, glass poor); the heat sources inside it or in its walls ({@link #heatPower}, which a mod with
 * body temperature sets) warm all of it, by their power over the room's size. As Cold Sweat's hearth fills a roofed
 * room with its air, and RimWorld counts a room under 75% roof as outdoors. Moved from the LOTR port (2026-12-18).
 */
public final class Rooms {
    /** A scanned room: {@code open} is outdoors; walls, leaks and sky cells are counts of faces and cells. */
    public record Room(boolean open, int volume, int walls, int leaks, int sky, double insulation, double power,
            double shelter) {
        public static final Room OUTSIDE = new Room(true, 0, 0, 0, 0, 0, 0, 0);
    }

    private record Cached(long pos, long tick, Room room) {}

    static JsonObject data = new JsonObject();
    private static final Map<Block, Double> WALLS = new IdentityHashMap<>();
    private static final Map<Block, Boolean> LEAKY = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Cached> CACHE = new WeakHashMap<>();
    private static final Direction[] DIRS = Direction.values();

    /**
     * A heat source's power (its heat times its reach, 0 none) at a block: set by the mod that owns body temperature
     * (the LOTR port's survival code). Without one, rooms have no heat.
     */
    public static volatile ToDoubleFunction<BlockState> heatPower = st -> 0;

    private Rooms() {}

    /** Registers the data loader ({@code data/<ns>/ringbearer/exposure/rooms.json}). */
    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) ->
                e.addListener(new MergedJsonLoader("ringbearer/exposure", "rooms", Rooms::load)));
    }

    /** Uses these settings (the loader calls it; tests may too). */
    public static synchronized void load(JsonObject o) {
        data = o;
        WALLS.clear();
        LEAKY.clear();
        CACHE.clear();
    }

    /** A number from the rooms data, for mods that tune their own use of rooms there (e.g. {@code open_roof_pull}). */
    public static double num(String key, double def) {
        return GsonHelper.getAsDouble(data, key, def);
    }

    /** The room a player is in, scanned again when they move or every {@code rescan_ticks}. */
    public static Room of(ServerPlayer p) {
        BlockPos at = p.blockPosition().above(); // the head's block
        long now = p.serverLevel().getGameTime();
        Cached c = CACHE.get(p);
        if (c != null && c.pos == at.asLong() && now - c.tick < num("rescan_ticks", 100)) {
            return c.room;
        }
        Room r = scan(p.serverLevel(), at);
        CACHE.put(p, new Cached(at.asLong(), now, r));
        return r;
    }

    /** Flood-fills the air from a block and measures the room it is in. */
    public static Room scan(ServerLevel level, BlockPos start) {
        if (!passes(level, start, level.getBlockState(start))) {
            start = start.below();
            if (!passes(level, start, level.getBlockState(start))) {
                return Room.OUTSIDE;
            }
        }
        int maxVolume = (int) num("max_volume", 1500);
        double maxR2 = Math.pow(num("max_radius", 24), 2);
        int maxSky = (int) num("max_sky", 3);
        if (open(level, start)) { // standing under the open sky
            return Room.OUTSIDE;
        }
        LongOpenHashSet skyColumns = new LongOpenHashSet();
        LongOpenHashSet seen = new LongOpenHashSet();
        LongOpenHashSet bounds = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(start.asLong());
        queue.enqueue(start.asLong());
        int volume = 0;
        int walls = 0;
        int leaks = 0;
        int sky = 0;
        double insulation = 0;
        double power = 0;
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long cell = queue.dequeueLong();
            BlockPos here = BlockPos.of(cell);
            volume++;
            power += power(level.getBlockState(here));
            for (Direction d : DIRS) {
                n.setWithOffset(here, d);
                long key = n.asLong();
                if (seen.contains(key)) {
                    continue;
                }
                if (!level.isLoaded(n) || n.distSqr(start) > maxR2 || volume + queue.size() >= maxVolume) {
                    return Room.OUTSIDE;
                }
                BlockState st = level.getBlockState(n);
                if (passes(level, n, st)) {
                    seen.add(key);
                    if (open(level, n)) { // air under the open sky: a hole in the roof (once per column)
                        if (skyColumns.add(BlockPos.asLong(n.getX(), 0, n.getZ())) && ++sky > maxSky) {
                            return Room.OUTSIDE;
                        }
                        continue;
                    }
                    queue.enqueue(key);
                } else if (leaky(st)) {
                    leaks++;
                } else {
                    walls++;
                    insulation += wall(st);
                    if (bounds.add(key)) {
                        power += power(st);
                    }
                }
            }
        }
        double faces = Math.max(1, walls + leaks + sky);
        double leakShare = (leaks * num("leak_weight", 4) + sky * num("sky_weight", 8)) / faces;
        double shelter = Math.clamp(1 - leakShare * num("leak_gain", 3), 0, 1);
        return new Room(false, volume, walls, leaks, sky, walls == 0 ? 0 : insulation / walls, power, shelter);
    }

    /**
     * How far underground a place is (0-1): the solid blocks over the head up to the surface (looking up to
     * {@code underground_scan}), none counting under {@code underground_from} and fully at {@code underground_full}.
     * Rock overhead, not a house's roof: a one-block roof counts one; and shut in round about ({@link #enclosed}), so a
 * thick roof built over open ground is no cave. Caves, mines and Moria however large, which the
     * flood fill gives up on, are insulated by the earth round them.
     */
    public static double underground(ServerLevel level, BlockPos head) {
        int scan = (int) num("underground_scan", 24);
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                head.getX(), head.getZ());
        int solid = 0;
        BlockPos.MutableBlockPos m = head.mutable();
        for (int y = head.getY() + 1; y < Math.min(top, head.getY() + 1 + scan); y++) {
            m.setY(y);
            if (!passes(level, m, level.getBlockState(m))) {
                solid++;
            }
        }
        double from = num("underground_from", 2);
        double full = num("underground_full", 8);
        double cover = Math.clamp((solid - from) / Math.max(1, full - from), 0, 1);
        return cover == 0 ? 0 : cover * enclosed(level, head);
    }

    /**
     * How shut in by the earth a place is (0-1): the share of {@code underground_rays} level rays from the head that
     * meet a solid block, or run {@code underground_ray} blocks, before reaching air under the open sky. A thick roof
     * on open sides is no cave; a cave's mouth lets some of the outside in; a sealed bunker counts.
     */
    public static double enclosed(ServerLevel level, BlockPos head) {
        int rays = Math.max(1, (int) num("underground_rays", 8));
        double length = num("underground_ray", 16);
        int shut = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int k = 0; k < rays; k++) {
            double a = 2 * Math.PI * k / rays;
            double dx = Math.cos(a);
            double dz = Math.sin(a);
            boolean out = false;
            for (double d = 0.5; d <= length; d += 0.5) {
                m.set(head.getX() + 0.5 + dx * d, head.getY(), head.getZ() + 0.5 + dz * d);
                if (!level.isLoaded(m)) {
                    break;
                }
                if (!passes(level, m, level.getBlockState(m))) {
                    break; // the earth (or a wall)
                }
                if (open(level, m)) {
                    out = true;
                    break;
                }
            }
            shut += out ? 0 : 1;
        }
        return shut / (double) rays;
    }

    /** Whether a block of air has no roof over it (the heightmap, which follows each block placed, unlike sky light). */
    static boolean open(ServerLevel level, BlockPos pos) {
        return Exposure.open(level, pos);
    }

    /** Whether air passes through a block: no collision, or one no higher than {@code low_block} (carpets, plates). */
    static boolean passes(ServerLevel level, BlockPos pos, BlockState st) {
        if (st.isAir()) {
            return true;
        }
        if (!st.getFluidState().isEmpty() || leaky(st)) {
            return false;
        }
        var shape = st.getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= num("low_block", 0.25);
    }

    /** Whether a block lets the air out though it bounds the room: open doors and trapdoors, and {@code leaky}. */
    static boolean leaky(BlockState st) {
        if (st.hasProperty(BlockStateProperties.OPEN) && st.getValue(BlockStateProperties.OPEN)) {
            return true;
        }
        synchronized (Rooms.class) {
            return LEAKY.computeIfAbsent(st.getBlock(), b -> {
                for (JsonElement e : GsonHelper.getAsJsonArray(data, "leaky", new com.google.gson.JsonArray())) {
                    if (matches(e.getAsString(), b)) {
                        return true;
                    }
                }
                return false;
            });
        }
    }

    /** A wall block's insulation ({@code walls}, first match; {@code wall_default} otherwise). */
    static double wall(BlockState st) {
        synchronized (Rooms.class) {
            return WALLS.computeIfAbsent(st.getBlock(), b -> {
                for (var e : GsonHelper.getAsJsonObject(data, "walls", new JsonObject()).entrySet()) {
                    if (matches(e.getKey(), b)) {
                        return e.getValue().getAsDouble();
                    }
                }
                return num("wall_default", 1);
            });
        }
    }

    /** A heat source's power (its heat times its reach), or 0. */
    static double power(BlockState st) {
        return heatPower.applyAsDouble(st);
    }

    /** A pattern: #tag, or an id with * standing for any run of characters. */
    @SuppressWarnings("deprecation")
    static boolean matches(String pattern, Block b) {
        if (pattern.startsWith("#")) {
            return b.builtInRegistryHolder().is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(pattern.substring(1))));
        }
        String id = BuiltInRegistries.BLOCK.getKey(b).toString();
        return pattern.contains("*") ? glob(pattern, id) : pattern.equals(id);
    }

    /** The warmth a room's heat sources give all of it (C): power over the room's size, by its shelter. */
    public static double heat(Room r) {
        if (r.open() || r.power() == 0) {
            return 0;
        }
        double h = r.power() / Math.cbrt(Math.max(1, r.volume())) * num("room_heat", 0.6) * r.shelter();
        double cap = num("max_room_heat", 25);
        return Math.clamp(h, -cap, cap);
    }

    /** How far a room draws the air toward the shelter's temperature (0-1): its shelter and its walls. */
    public static double pull(Room r) {
        return r.open() ? 0 : r.shelter() * (1 - Math.exp(-r.insulation() * num("wall_k", 0.7)));
    }

    /** Whether an id matches a pattern where * stands for any run of characters. */
    public static boolean glob(String pattern, String id) {
        String[] parts = pattern.split("\\*", -1);
        int at = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (i == 0) {
                if (!id.startsWith(part)) {
                    return false;
                }
                at = part.length();
            } else if (i == parts.length - 1) {
                return id.length() - part.length() >= at && id.endsWith(part);
            } else {
                int k = id.indexOf(part, at);
                if (k < 0) {
                    return false;
                }
                at = k + part.length();
            }
        }
        return at == id.length();
    }
}
