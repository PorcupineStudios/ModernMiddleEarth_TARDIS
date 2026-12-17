package com.porcupinestudios.ringbearer.api.client.map;

/**
 * One way of drawing a thing on the map: a pin, a cross, an arrow, a storm front's barbs. Styles choose which marking
 * draws each concept ({@code "concepts": {"waypoint": "ringbearer_api:pin"}}) and tune it
 * ({@code "markings": {"ringbearer_api:pin": {"size": 5}}}, read with {@link MapContext#settings}). A theme adds its
 * own markings with {@link InkMarkings#register} and points its style's concepts at them.
 */
@FunctionalInterface
public interface InkMarking {
    /**
     * @param concept  what is drawn ({@code "waypoint"})
     * @param sx       screen position
     * @param color    the thing's own colour (a waypoint's), ARGB
     * @param rotation degrees clockwise from north, for things that face somewhere
     */
    void draw(MapContext ctx, String concept, float sx, float sy, int color, float rotation);
}
