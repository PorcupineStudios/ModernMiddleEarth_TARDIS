package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.border.BorderData;
import com.porcupinestudios.lotrport.border.Borders;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where a faction's word reaches: its land on the border map ({@link Borders}: the original map, colonies' claims,
 * conquest) and out past its edge as far as its {@code influence_range} (map pixels; Hobbits barely look past the
 * Shire, Rangers roam the whole North), plus wherever its people stand (within {@code npc_radius} blocks of one of its
 * NPCs, in any dimension: a Ranger visiting the TARDIS brings the Dúnedain's eyes with him). A faction that holds no
 * land on the border map (Gundabad, the Goblins) counts LOTR's control zones as its land.
 *
 * <p>A kill counts in full with a faction on its land or near its people, and out in its range fading to nothing at
 * the range's end ({@code influence.fade}; LOTR faded over 50 pixels round its control zones): {@link #multiplier}, used
 * by {@link FactionKills}. The alignment bar shows which applies (arrows on its land, circles near its people, arrows
 * faded by the strength out in its range). Land counts only in Middle-earth. Numbers: {@code
 * data/lotr_port/alignment/settings.json} ({@link AlignmentSettings}) and each faction's {@code influence_range}.
 */
public final class FactionInfluence {
    /** How a faction's influence reaches the player, weakest first. */
    public enum Reach {
        /** Off its land and far from its people: kills count only by its range's strength, if at all. */
        NONE,
        /** Near one of its NPCs, off its land. */
        NPC,
        /** On its land. */
        LAND
    }

    private FactionInfluence() {}

    public static void register() {
        AlignmentSettings.register();
    }

    public static AlignmentSettings settings() {
        return AlignmentSettings.get();
    }

    /**
     * How much of a kill's worth reaches a faction (LOTR's getControlZoneAlignmentMultiplier): all of it on its land
     * or near its people, its range's strength out past its land ({@link #rangeStrength}), else nothing.
     */
    public static float multiplier(ServerPlayer player, ResourceLocation faction) {
        if (reach(player, faction) != Reach.NONE) {
            return 1f;
        }
        return rangeStrength(player, faction);
    }

    public static Reach reach(ServerPlayer player, ResourceLocation faction) {
        AlignmentSettings s = settings();
        if (s.zoneKillsCount() && onLand(player, faction)) {
            return Reach.LAND;
        }
        if (s.npcKillsCount() && nearestNpc(player, faction).isPresent()) {
            return Reach.NPC;
        }
        return Reach.NONE;
    }

    /** On the faction's land, in Middle-earth. */
    public static boolean onLand(ServerPlayer player, ResourceLocation faction) {
        int pixel = pixelOf(player);
        return pixel >= 0 && distanceAt(player.server, pixel, faction).filter(d -> d == 0f).isPresent();
    }

    /**
     * Off its land, how much of a kill's worth still reaches the faction where the player stands: from its land's
     * edge out to its {@code influence_range}, fading to nothing there unless {@code influence.fade} is off. The bar's
     * faded arrows show it. 0 outside Middle-earth.
     */
    public static float rangeStrength(ServerPlayer player, ResourceLocation faction) {
        int pixel = pixelOf(player);
        if (pixel < 0 || !settings().zoneKillsCount()) {
            return 0f;
        }
        float s = strengthAt(player.server, pixel, faction);
        return s >= 1f ? 0f : s; // on its land is reach LAND, not range
    }

    /** The player's map pixel in Middle-earth, or -1 elsewhere. */
    private static int pixelOf(ServerPlayer player) {
        ServerLevel me = LotrDimensions.middleEarth(player.server);
        if (me == null || player.level() != me) {
            return -1;
        }
        return Borders.pixelOf(player.getX(), player.getZ());
    }

    /**
     * How much of a kill's worth reaches {@code faction} at a map pixel by its land alone (1 on it, its range's
     * strength past it, else 0).
     */
    public static float strengthAt(MinecraftServer server, int pixel, ResourceLocation faction) {
        Optional<Faction> f = Factions.get(server, faction);
        if (f.isEmpty()) {
            return 0f;
        }
        return distanceAt(server, pixel, faction).map(d -> InfluenceMath.strength(d, f.get().influenceRange(),
                settings().influence().fade())).orElse(0f);
    }

    /**
     * Map pixels from {@code pixel} to the faction's nearest land (0 on it), if within its influence range. Its land is
     * what it holds on the border map, or LOTR's control zones for a faction that holds none.
     */
    public static Optional<Float> distanceAt(MinecraftServer server, int pixel, ResourceLocation faction) {
        if (pixel < 0) {
            return Optional.empty();
        }
        Optional<Faction> f = Factions.get(server, faction);
        if (f.isEmpty()) {
            return Optional.empty();
        }
        int range = Math.max(0, f.get().influenceRange());
        Float d;
        if (landHolders(server).contains(faction)) {
            d = around(server, pixel).get(faction);
        } else {
            d = zoneDistance(faction, pixel);
        }
        return d != null && d <= range ? Optional.of(d) : Optional.empty();
    }

    /** Distance from a pixel to the edge of the faction's nearest LOTR control zone (0 inside), or null. */
    private static Float zoneDistance(ResourceLocation faction, int pixel) {
        FactionDef def = Factions.definitions().get(faction);
        if (def == null || def.controlZones().isEmpty()) {
            return null;
        }
        MiddleEarthMap map = MiddleEarthMap.get();
        double px = pixel % map.width() + 0.5;
        double pz = pixel / map.width() + 0.5;
        double nearest = Double.MAX_VALUE;
        for (FactionDef.MapArea z : def.controlZones()) {
            double dist = Math.hypot(px - z.x(), pz - z.z()) - z.radius();
            nearest = Math.min(nearest, Math.max(0, dist));
        }
        return (float) nearest;
    }

    // ------------------------------------------------------------------ the border map round a pixel

    private static final int CACHED_PIXELS = 256;
    /** Per map pixel, every holder within the widest range and its nearest land's distance. */
    private static final Map<Integer, Map<ResourceLocation, Float>> SCANS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Map<ResourceLocation, Float>> eldest) {
            return size() > CACHED_PIXELS;
        }
    };
    private static Set<ResourceLocation> holders = Set.of();
    private static MinecraftServer cachedServer;
    private static int cachedVersion = -1;
    private static Object cachedBase;
    private static int cachedRange = -1;

    /**
     * Every holder with land within the widest influence range of a pixel, and the distance to its nearest land.
     * Cached per pixel until the borders, the original map or the ranges change (a player crosses a pixel every 128
     * blocks).
     */
    static synchronized Map<ResourceLocation, Float> around(MinecraftServer server, int pixel) {
        validate(server);
        return SCANS.computeIfAbsent(pixel, p -> {
            MiddleEarthMap map = MiddleEarthMap.get();
            Borders borders = Borders.get(server);
            return InfluenceMath.nearest(map.width(), map.height(), p % map.width(), p / map.width(), cachedRange,
                    i -> borders.owner(i).orElse(null));
        });
    }

    /** Factions holding any land on the border map (the original map's and changes'). */
    static synchronized Set<ResourceLocation> landHolders(MinecraftServer server) {
        validate(server);
        return holders;
    }

    private static void validate(MinecraftServer server) {
        Borders borders = Borders.get(server);
        int range = widestRange();
        if (server != cachedServer || borders.version() != cachedVersion || BorderData.baseVersion() != cachedBase
                || range != cachedRange) {
            SCANS.clear();
            Set<ResourceLocation> h = new HashSet<>(BorderData.base().values());
            borders.changes().values().forEach(o -> o.ifPresent(h::add));
            holders = Set.copyOf(h);
            cachedServer = server;
            cachedVersion = borders.version();
            cachedBase = BorderData.baseVersion();
            cachedRange = range;
        }
    }

    /** The widest influence range of any faction or kingdom (how far a scan looks). */
    private static int widestRange() {
        AlignmentSettings.Influence s = settings().influence();
        int max = Math.max(s.defaultRange(), s.kingdomRange());
        for (FactionDef def : Factions.definitions().values()) {
            max = Math.max(max, def.influenceRange().orElse(0));
        }
        return Math.max(0, max);
    }

    // ------------------------------------------------------------------ people

    /** The nearest living NPC of the faction within npc_radius, in the player's own level. */
    public static Optional<LotrNpc> nearestNpc(ServerPlayer player, ResourceLocation faction) {
        int r = settings().npcRadius();
        return player.level().getEntitiesOfClass(LotrNpc.class, player.getBoundingBox().inflate(r),
                n -> n.isAlive() && FactionKills.factionOf(n).filter(faction::equals).isPresent()
                        && n.distanceTo(player) <= r)
                .stream().min(Comparator.comparingDouble(n -> n.distanceTo(player)));
    }

    /** The faction of the nearest faction NPC within npc_radius, if any. */
    public static Optional<ResourceLocation> nearestFaction(ServerPlayer player) {
        int r = settings().npcRadius();
        return player.level().getEntitiesOfClass(LotrNpc.class, player.getBoundingBox().inflate(r),
                n -> n.isAlive() && FactionKills.factionOf(n).isPresent() && n.distanceTo(player) <= r)
                .stream().min(Comparator.comparingDouble(n -> n.distanceTo(player)))
                .flatMap(FactionKills::factionOf);
    }
}
