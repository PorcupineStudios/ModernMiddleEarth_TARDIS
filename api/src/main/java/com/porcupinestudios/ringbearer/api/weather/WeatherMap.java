package com.porcupinestudios.ringbearer.api.weather;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * The ground a world's weather model sees ({@link Terrain}): a map of heights and biomes in pixels of
 * {@link #blocksPerPixel()} blocks, from block {@link #originX()}, {@link #originZ()}. Middle-earth answers from its
 * bundled map (lotr {@code world/map/MiddleEarthMap}), Roshar from its own ({@code stormlight_archive} {@code RosharMap}).
 * Read once when the model is built and by the wind near the ground ({@link TerrainWind}); thread safe.
 */
public interface WeatherMap {
    /** Pixels east-west. */
    int width();

    /** Pixels north-south. */
    int height();

    int blocksPerPixel();

    /** Block x of the map's west edge. */
    int originX();

    /** Block z of the map's north edge. */
    int originZ();

    /** The ground's height (block y) at a block, as the terrain is generated from. */
    double heightAt(int x, int z);

    /** The biome at a block as an index into {@link #biomes()}, or -1. */
    int biomeAt(int x, int z);

    /** The map's biomes by index. */
    List<ResourceLocation> biomes();

    double seaLevel();

    /** Volcanoes that pour ash into the air (block x, z): Mount Doom. None by default. */
    default List<double[]> volcanoes() {
        return List.of();
    }

    /**
     * Blocks round the world east to west when the map loops (Roshar), else 0: storm walls ({@link StormWalls}) and
     * distances wrap with it. The grid model itself does not wrap: its edges are open sea far from play.
     */
    default int circumference() {
        return 0;
    }

    /**
     * Where a world column is on this map, in the map's own blocks ({x, z}, the model's coordinates). The same place
     * unless the world isn't laid out as the map is: Roshar's world is a cube-sphere while its map (and so its weather
     * model) is latitude and longitude. {@link Weathers}' lookups by level and position go through this.
     */
    default double[] toModel(double x, double z) {
        return new double[] {x, z};
    }

    /**
     * A horizontal vector of the model at a world column ({u east, v south} on the map, a wind) as it lies in the
     * world. The same unless {@link #toModel} turns the ground there.
     */
    default double[] toWorldVector(double x, double z, double u, double v) {
        return new double[] {u, v};
    }
}
