package com.porcupinestudios.ringbearer.api.client.map;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * A dimension's painted map: the sheet drawn under the explored chunks (Middle-earth's, Roshar's), how its pixels
 * line up with blocks, its place names and the style its world is drawn in. A dimension with none gets plain paper.
 * Register with {@link MapAtlases#register}. Client side.
 */
public interface MapAtlas {
    ResourceKey<Level> dimension();

    Component title();

    /** The painted sheet, or empty for plain paper. */
    default Optional<ResourceLocation> texture() {
        return Optional.empty();
    }

    /** The sheet's size in map units (the texture is stretched to it). */
    default float width() {
        return 0;
    }

    default float height() {
        return 0;
    }

    /** Blocks per map unit. */
    default double blocksPerUnit() {
        return 1;
    }

    /** The map unit at block 0, 0. */
    default double originX() {
        return 0;
    }

    default double originZ() {
        return 0;
    }

    /** True if the world goes on round east and west, one sheet width a turn (Roshar). */
    default boolean wrapX() {
        return false;
    }

    /** The style this world is drawn in unless the player chose another (assets/<ns>/map_styles/<path>.json). */
    default ResourceLocation style() {
        return MapStyles.DEFAULT;
    }

    default List<MapLabel> labels() {
        return List.of();
    }

    /** The zoom range a player may use (powers of two, pixels per block). */
    default double minZoom() {
        return -6;
    }

    default double maxZoom() {
        return 3;
    }

    /** The zoom the map first opens at. */
    default double startZoom() {
        return 0;
    }

    /** A line shown for the block under the cursor where nothing explored says more (a biome from the world's map). */
    default Optional<Component> describe(int blockX, int blockZ) {
        return Optional.empty();
    }

    /**
     * This dimension as a planet, shown as a globe when zoomed out past the flat map. By default what a mod said with
     * {@link MapSystems#globe} (the TARDIS mod for its planets), else none.
     */
    default Optional<MapGlobe> globe() {
        return MapSystems.globeOf(dimension());
    }

    /** Whether this player may teleport by the map here; {@link #teleport} does it. */
    default boolean canTeleport() {
        return false;
    }

    default void teleport(int blockX, int blockZ) {
    }

    default double blockX(double unitX) {
        return (unitX - originX()) * blocksPerUnit();
    }

    default double blockZ(double unitZ) {
        return (unitZ - originZ()) * blocksPerUnit();
    }

    default double unitX(double blockX) {
        return blockX / blocksPerUnit() + originX();
    }

    default double unitZ(double blockZ) {
        return blockZ / blocksPerUnit() + originZ();
    }

    /** Blocks in one turn of the world east to west, or 0 if it doesn't wrap. */
    default double period() {
        return wrapX() ? width() * blocksPerUnit() : 0;
    }
}
