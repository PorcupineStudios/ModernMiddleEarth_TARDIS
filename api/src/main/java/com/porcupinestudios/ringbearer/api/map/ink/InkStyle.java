package com.porcupinestudios.ringbearer.api.map.ink;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Optional;
import net.minecraft.util.ExtraCodecs;

/**
 * How the ink map looks: one style pack ({@code assets/<ns>/map_styles/<name>.json}, inheriting from
 * {@code "parent"}, see {@link StyleMerge}). Only the look lives here; what is drawn comes from the world's data, so
 * changing style redraws the same tiles. Every field has a default, so a style names only what it changes.
 *
 * @param paper    the sheet: its colour, how much of it shows through the land, grain
 * @param ink      outlines where the ground steps, the chunk grid, the fog colour
 * @param shading  slope light (Xaero-style 3D light, JourneyMap-style two-pass slope shading), height depth, occlusion
 * @param shadow   cast shadows from a low sun
 * @param water    water tint and how fast it darkens with depth
 * @param detail   at which zooms the block-by-block tiles fade in over a painted map
 * @param space    globes and star systems: the sheet behind them, orbit lines, how globes are lit
 * @param washes   colour washes over the block colours, keyed by biome id ({@code "minecraft:plains"}) or biome tag
 *                 ({@code "#minecraft:is_forest"}): {@code "#rrggbb"} or {@code "#rrggbb@0.4"} (strength)
 * @param concepts which ink marking draws each concept ({@code "waypoint": "ringbearer_api:pin"})
 * @param markings each marking's settings in this style, free-form JSON the marking reads
 */
public record InkStyle(Paper paper, Ink ink, Shading shading, Shadow shadow, Water water, Detail detail,
        Space space, Map<String, String> washes,
        Map<String, String> concepts, Map<String, JsonElement> markings) {

    public static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(InkStyle::parseColor,
            c -> String.format("#%08x", c));

    static DataResult<Integer> parseColor(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        try {
            long v = Long.parseLong(h, 16);
            if (h.length() == 6) {
                return DataResult.success((int) (0xFF000000L | v));
            }
            if (h.length() == 8) {
                return DataResult.success((int) v);
            }
        } catch (NumberFormatException ignored) {
            // fall through
        }
        return DataResult.error(() -> "Not a colour (#rrggbb or #aarrggbb): " + s);
    }

    public record Paper(int color, float blend, float grain) {
        public static final Paper DEFAULT = new Paper(0xFFE5D4AC, 0.18f, 0.035f);
        public static final Codec<Paper> CODEC = RecordCodecBuilder.create(i -> i.group(
                COLOR.optionalFieldOf("color", DEFAULT.color).forGetter(Paper::color),
                Codec.floatRange(0, 1).optionalFieldOf("blend", DEFAULT.blend).forGetter(Paper::blend),
                Codec.floatRange(0, 1).optionalFieldOf("grain", DEFAULT.grain).forGetter(Paper::grain))
                .apply(i, Paper::new));
    }

    /**
     * @param line        outline colour
     * @param outlineStep a step of this many blocks or more is inked
     * @param outline     how dark the outline is (0 none, 1 solid)
     * @param grid        chunk grid strength (0 none)
     * @param fog         the colour of land nobody has explored, under full fog
     */
    public record Ink(int line, int outlineStep, float outline, float grid, int fog) {
        public static final Ink DEFAULT = new Ink(0xFF3A2618, 2, 0.75f, 0.06f, 0xFF000000);
        public static final Codec<Ink> CODEC = RecordCodecBuilder.create(i -> i.group(
                COLOR.optionalFieldOf("line", DEFAULT.line).forGetter(Ink::line),
                Codec.intRange(1, 64).optionalFieldOf("outline_step", DEFAULT.outlineStep).forGetter(Ink::outlineStep),
                Codec.floatRange(0, 1).optionalFieldOf("outline", DEFAULT.outline).forGetter(Ink::outline),
                Codec.floatRange(0, 1).optionalFieldOf("grid", DEFAULT.grid).forGetter(Ink::grid),
                COLOR.optionalFieldOf("fog", DEFAULT.fog).forGetter(Ink::fog))
                .apply(i, Ink::new));
    }

    /**
     * @param lightBase      light on flat ground facing away from the sun
     * @param light3d        added light for ground facing the sun (Xaero's 3D slopes); 0 turns it off
     * @param slopeMin       JourneyMap's slope range: smaller steps are flat
     * @param slopeMax       steps above it count as this
     * @param primaryDown    darkening for ground lower than the block to the north-west
     * @param primaryUp      brightening for ground higher than it
     * @param secondaryDown  the same against the blocks north and west
     * @param secondaryUp    the same against the blocks north and west
     * @param heightDepth    brightness per block above {@code depthReference} (Xaero's terrain depth)
     * @param depthReference the height where depth brightness is 1 (sea level)
     * @param depthMin       depth brightness lowest
     * @param depthMax       depth brightness highest
     * @param occlusion      how much ground walled in by higher ground darkens
     */
    public record Shading(float lightBase, float light3d, float slopeMin, float slopeMax, float primaryDown,
            float primaryUp, float secondaryDown, float secondaryUp, float heightDepth, int depthReference,
            float depthMin, float depthMax, float occlusion) {
        public static final Shading DEFAULT = new Shading(0.62f, 0.45f, 0.2f, 1.7f, 0.65f, 1.2f, 0.95f, 1.05f,
                0.012f, 63, 0.88f, 1.1f, 0.32f);
        private static final Codec<Float> F = Codec.floatRange(0, 8);
        public static final Codec<Shading> CODEC = RecordCodecBuilder.create(i -> i.group(
                F.optionalFieldOf("light_base", DEFAULT.lightBase).forGetter(Shading::lightBase),
                F.optionalFieldOf("light_3d", DEFAULT.light3d).forGetter(Shading::light3d),
                F.optionalFieldOf("slope_min", DEFAULT.slopeMin).forGetter(Shading::slopeMin),
                F.optionalFieldOf("slope_max", DEFAULT.slopeMax).forGetter(Shading::slopeMax),
                F.optionalFieldOf("primary_down", DEFAULT.primaryDown).forGetter(Shading::primaryDown),
                F.optionalFieldOf("primary_up", DEFAULT.primaryUp).forGetter(Shading::primaryUp),
                F.optionalFieldOf("secondary_down", DEFAULT.secondaryDown).forGetter(Shading::secondaryDown),
                F.optionalFieldOf("secondary_up", DEFAULT.secondaryUp).forGetter(Shading::secondaryUp),
                Codec.floatRange(0, 1).optionalFieldOf("height_depth", DEFAULT.heightDepth).forGetter(Shading::heightDepth),
                Codec.INT.optionalFieldOf("depth_reference", DEFAULT.depthReference).forGetter(Shading::depthReference),
                F.optionalFieldOf("depth_min", DEFAULT.depthMin).forGetter(Shading::depthMin),
                F.optionalFieldOf("depth_max", DEFAULT.depthMax).forGetter(Shading::depthMax),
                Codec.floatRange(0, 1).optionalFieldOf("occlusion", DEFAULT.occlusion).forGetter(Shading::occlusion))
                .apply(i, Shading::new));
    }

    /**
     * @param azimuth   where the sun stands, degrees clockwise from north (315 = north-west)
     * @param elevation its height above the horizon, degrees
     * @param strength  how dark a shadow is (0 turns shadows off)
     * @param reach     how far a shadow is traced, blocks (at most 32)
     */
    public record Shadow(float azimuth, float elevation, float strength, int reach) {
        public static final Shadow DEFAULT = new Shadow(315, 36, 0.32f, 32);
        public static final Codec<Shadow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 360).optionalFieldOf("azimuth", DEFAULT.azimuth).forGetter(Shadow::azimuth),
                Codec.floatRange(1, 90).optionalFieldOf("elevation", DEFAULT.elevation).forGetter(Shadow::elevation),
                Codec.floatRange(0, 1).optionalFieldOf("strength", DEFAULT.strength).forGetter(Shadow::strength),
                Codec.intRange(0, 32).optionalFieldOf("reach", DEFAULT.reach).forGetter(Shadow::reach))
                .apply(i, Shadow::new));
    }

    /**
     * @param tint      ink-wash water colour; empty = the biome's own water colour
     * @param alpha     how much the water colour covers the bottom
     * @param darken    darkening for each block of depth
     * @param maxDarken darkening at most
     */
    public record Water(Optional<Integer> tint, float alpha, float darken, float maxDarken) {
        public static final Water DEFAULT = new Water(Optional.of(0xFF5E7E92), 0.62f, 0.035f, 0.45f);
        public static final Codec<Water> CODEC = RecordCodecBuilder.create(i -> i.group(
                COLOR.optionalFieldOf("tint").forGetter(Water::tint),
                Codec.floatRange(0, 1).optionalFieldOf("alpha", DEFAULT.alpha).forGetter(Water::alpha),
                Codec.floatRange(0, 1).optionalFieldOf("darken", DEFAULT.darken).forGetter(Water::darken),
                Codec.floatRange(0, 1).optionalFieldOf("max_darken", DEFAULT.maxDarken).forGetter(Water::maxDarken))
                .apply(i, Water::new));
    }

    /**
     * @param fadeFrom below this zoom (a power of two of screen pixels per block) no tiles show over a painted map
     * @param fadeTo   from this zoom up they show fully
     */
    public record Detail(float fadeFrom, float fadeTo) {
        public static final Detail DEFAULT = new Detail(-6, -4);
        public static final Codec<Detail> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(-16, 8).optionalFieldOf("fade_from", DEFAULT.fadeFrom).forGetter(Detail::fadeFrom),
                Codec.floatRange(-16, 8).optionalFieldOf("fade_to", DEFAULT.fadeTo).forGetter(Detail::fadeTo))
                .apply(i, Detail::new));

        /** How much tiles show at a zoom, 0-1. */
        public float alpha(double zoom) {
            if (fadeTo <= fadeFrom) {
                return zoom >= fadeTo ? 1 : 0;
            }
            return (float) Math.max(0, Math.min(1, (zoom - fadeFrom) / (fadeTo - fadeFrom)));
        }
    }

    /**
     * @param sky        behind a globe or a star system
     * @param orbit      orbit lines' colour
     * @param ambient    a globe's light on its night side (0-1)
     * @param graticule  how strong the lines of longitude and latitude are on a globe (0 none)
     * @param minBody    smallest a body is drawn in a system, screen pixels
     */
    public record Space(int sky, int orbit, float ambient, float graticule, float minBody) {
        public static final Space DEFAULT = new Space(0xFFD8C59A, 0xFF5A4030, 0.35f, 0.18f, 5);
        public static final Codec<Space> CODEC = RecordCodecBuilder.create(i -> i.group(
                COLOR.optionalFieldOf("sky", DEFAULT.sky).forGetter(Space::sky),
                COLOR.optionalFieldOf("orbit", DEFAULT.orbit).forGetter(Space::orbit),
                Codec.floatRange(0, 1).optionalFieldOf("ambient", DEFAULT.ambient).forGetter(Space::ambient),
                Codec.floatRange(0, 1).optionalFieldOf("graticule", DEFAULT.graticule).forGetter(Space::graticule),
                Codec.floatRange(1, 64).optionalFieldOf("min_body", DEFAULT.minBody).forGetter(Space::minBody))
                .apply(i, Space::new));
    }

    public static final InkStyle DEFAULT = new InkStyle(Paper.DEFAULT, Ink.DEFAULT, Shading.DEFAULT, Shadow.DEFAULT,
            Water.DEFAULT, Detail.DEFAULT, Space.DEFAULT, Map.of(), Map.of(), Map.of());

    public static final Codec<InkStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            Paper.CODEC.optionalFieldOf("paper", Paper.DEFAULT).forGetter(InkStyle::paper),
            Ink.CODEC.optionalFieldOf("ink", Ink.DEFAULT).forGetter(InkStyle::ink),
            Shading.CODEC.optionalFieldOf("shading", Shading.DEFAULT).forGetter(InkStyle::shading),
            Shadow.CODEC.optionalFieldOf("shadow", Shadow.DEFAULT).forGetter(InkStyle::shadow),
            Water.CODEC.optionalFieldOf("water", Water.DEFAULT).forGetter(InkStyle::water),
            Detail.CODEC.optionalFieldOf("detail", Detail.DEFAULT).forGetter(InkStyle::detail),
            Space.CODEC.optionalFieldOf("space", Space.DEFAULT).forGetter(InkStyle::space),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("washes", Map.of()).forGetter(InkStyle::washes),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("concepts", Map.of()).forGetter(InkStyle::concepts),
            Codec.unboundedMap(Codec.STRING, ExtraCodecs.JSON).optionalFieldOf("markings", Map.of()).forGetter(InkStyle::markings))
            .apply(i, InkStyle::new));

    /** A wash: colour and strength (0-1), or empty if the value isn't one. */
    public static Optional<int[]> wash(String value) {
        String[] p = value.split("@", 2);
        DataResult<Integer> c = parseColor(p[0].trim());
        if (c.result().isEmpty()) {
            return Optional.empty();
        }
        float s = 0.5f;
        if (p.length == 2) {
            try {
                s = Float.parseFloat(p[1].trim());
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return Optional.of(new int[] {c.result().get(), Math.round(Math.max(0, Math.min(1, s)) * 255)});
    }
}
