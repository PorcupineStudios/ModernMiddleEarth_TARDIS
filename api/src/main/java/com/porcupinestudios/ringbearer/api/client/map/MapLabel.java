package com.porcupinestudios.ringbearer.api.client.map;

import net.minecraft.network.chat.Component;

/**
 * A place name on the map, at map units {@code x, z}, shown between two zooms (in the {@link MapAtlas}'s own zoom
 * steps, LOTR-style: powers of two of screen pixels per map unit) and brightest midway. A {@code dot} marks a city.
 */
public record MapLabel(Component name, float x, float z, float scale, float minZoom, float maxZoom, int color,
        boolean dot) {
}
