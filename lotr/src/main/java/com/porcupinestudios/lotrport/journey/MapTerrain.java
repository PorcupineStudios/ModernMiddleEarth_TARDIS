package com.porcupinestudios.lotrport.journey;

import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.lotrport.world.map.Roads;
import com.porcupinestudios.lotrport.road.RoadWorks;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * The land as Middle-earth's map has it, for routes: each biome's speed from {@code journey/terrain.json} (worked out
 * once per biome), slowed by the map's hilliness; roads from the road network; rivers where the map puts its river
 * biome; marked bridges from {@link Bridges}; road works ({@link RoadWorks}) whose tier is a route road. Nothing
 * here loads a chunk, so it can run off the server thread on a snapshot of the bridges and road works.
 */
public final class MapTerrain implements TerrainView {
    private final MiddleEarthMap map;
    private final Roads roads;
    private final double[] speeds;
    private final int river;
    private final double roughness;
    private final List<Bridges.Bridge> bridges;
    private final RoadWorks.Snapshot works;
    private final ResourceKey<Level> dimension;

    public MapTerrain(MiddleEarthMap map, Roads roads, TerrainData data, List<Bridges.Bridge> bridges) {
        this(map, roads, data, bridges, RoadWorks.Snapshot.EMPTY, com.porcupinestudios.lotrport.world.LotrDimensions.MIDDLE_EARTH);
    }

    /** With the road works (roads built or worn in after world generation) of {@code dimension}. */
    public MapTerrain(MiddleEarthMap map, Roads roads, TerrainData data, List<Bridges.Bridge> bridges,
            RoadWorks.Snapshot works, ResourceKey<Level> dimension) {
        this.works = works;
        this.dimension = dimension;
        this.map = map;
        this.roads = roads;
        this.river = map.riverBiome();
        this.roughness = Math.max(1, data.roughness());
        this.bridges = List.copyOf(bridges);
        List<MiddleEarthMap.Entry> biomes = map.biomes();
        this.speeds = new double[biomes.size()];
        for (int i = 0; i < biomes.size(); i++) {
            speeds[i] = data.speedOf(biomes.get(i).id());
        }
    }

    @Override
    public double speed(int x, int z) {
        int b = map.biomeIndexAt(x, z);
        double v = b >= 0 && b < speeds.length ? speeds[b] : 0;
        if (v <= 0 || b == river) {
            return b == river ? 1 : v;
        }
        return v / (1 + Math.max(0, map.variationAt(x, z)) / roughness);
    }

    @Override
    public boolean road(int x, int z) {
        return roads != null && roads.distance(x, z) <= roads.width() + 1 || works.road(dimension, x, z);
    }

    @Override
    public boolean river(int x, int z) {
        return river >= 0 && map.biomeIndexAt(x, z) == river;
    }

    @Override
    public int[] roadPoint(int cx, int cz, int half, int step) {
        if (roads == null) {
            return null;
        }
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        for (Roads.Segment sg : roads.near(cx, cz)) {
            double dx = sg.x2() - sg.x1();
            double dz = sg.z2() - sg.z1();
            double len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((cx + 0.5 - sg.x1()) * dx + (cz + 0.5 - sg.z1()) * dz)
                    / len));
            int px = (int) Math.floor(sg.x1() + t * dx);
            int pz = (int) Math.floor(sg.z1() + t * dz);
            double d = (double) (px - cx) * (px - cx) + (double) (pz - cz) * (pz - cz);
            if (d < bestD && Math.abs(px - cx) < half && Math.abs(pz - cz) < half) {
                bestD = d;
                best = new int[] {px, pz};
            }
        }
        return best;
    }

    @Override
    public List<int[]> bridgeEnds() {
        return bridges.stream().map(b -> new int[] {b.a().getX(), b.a().getZ(), b.b().getX(), b.b().getZ()})
                .toList();
    }

    @Override
    public boolean bridge(int x, int z) {
        for (Bridges.Bridge b : bridges) {
            if (b.covers(x, z)) {
                return true;
            }
        }
        return false;
    }
}
