package com.porcupinestudios.lotrport;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Each player's own screen settings (LOTR's client options for the alignment bar, compass and attack meter). */
public final class LotrClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ALWAYS_SHOW_ALIGNMENT = BUILDER
            .comment("Show the alignment bar (and compass) outside Middle-earth too.")
            .define("hud.alwaysShowAlignment", false);

    public static final ModConfigSpec.IntValue ALIGNMENT_X_OFFSET = BUILDER
            .comment("Move the alignment bar sideways from the top centre of the screen (GUI pixels).")
            .defineInRange("hud.alignmentXOffset", 0, -2000, 2000);

    public static final ModConfigSpec.IntValue ALIGNMENT_Y_OFFSET = BUILDER
            .comment("Move the alignment bar down from the top of the screen (GUI pixels).")
            .defineInRange("hud.alignmentYOffset", 0, -2000, 2000);

    public static final ModConfigSpec.BooleanValue FEMININE_RANKS = BUILDER
            .comment("Show the feminine form of faction ranks that have one (Lady for Lord...), as LOTR's option.")
            .define("hud.feminineRanks", false);

    public static final ModConfigSpec.BooleanValue ONSCREEN_COMPASS = BUILDER
            .comment("LOTR's on-screen compass in the top right corner while in Middle-earth.")
            .define("hud.onscreenCompass", true);

    public static final ModConfigSpec.BooleanValue COMPASS_EXTRA_INFO = BUILDER
            .comment("Show the biome above the compass and your coordinates below it.")
            .define("hud.compassExtraInfo", true);

    public static final ModConfigSpec.BooleanValue ATTACK_METER = BUILDER
            .comment("LOTR's attack meter (bottom right) while your melee wait runs.")
            .define("hud.attackMeter", true);

    public static final ModConfigSpec.BooleanValue DATE_SPLASH = BUILDER
            .comment("Show the Shire Reckoning date near the top of the screen each morning in Middle-earth, as LOTR did.")
            .define("hud.dateSplash", true);

    public static final ModConfigSpec.BooleanValue COMPAT_DH_FOG = BUILDER
            .comment("With Distant Horizons: where a region's look, a storm or the weather's fog closes the fog in,",
                    "DH's far terrain is fogged at the same distance (else it shows clear past the fog).")
            .define("compat.distantHorizonsFog", true);

    public static final ModConfigSpec.BooleanValue MAP_BORDERS = BUILDER
            .comment("Show borders (who holds the land, kingdoms) on the map at first; B toggles them on the map.")
            .define("map.borders", true);

    public static final ModConfigSpec.BooleanValue RACE_SKINS = BUILDER
            .comment("Draw players with their race's skin (player_race files) instead of their own.")
            .define("race.skins", true);

    public static final ModConfigSpec.BooleanValue RACE_OWN_SKINS = BUILDER
            .comment("Races with own_skin draw each player's own skin, converted to the race body (hair, hobbit feet,",
                    "elf ears), instead of the race's skin.")
            .define("race.ownSkins", true);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE = BUILDER
            .comment("Region looks (fog and colour filters per biome, assets/<ns>/atmosphere/*.json).")
            .define("atmosphere.enabled", true);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE_FOG = BUILDER
            .comment("Region fog distance and colour.")
            .define("atmosphere.fog", true);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE_FILTER = BUILDER
            .comment("Region colour filters over the screen.")
            .define("atmosphere.filters", true);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_STRENGTH = BUILDER
            .comment("Scale for all region looks: 0.5 = half as strong, 2 = twice.")
            .defineInRange("atmosphere.strength", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE_GRADE = BUILDER
            .comment("Region colour grading (saturation, contrast, warmth, vignette, glow) as a post-process shader.")
            .define("atmosphere.grading", true);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE_REDUCE_MOTION = BUILDER
            .comment("Reduce motion: no shimmer, film grain or pulsing in region looks and the Ring's look.")
            .define("atmosphere.reduceMotion", false);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_GRAIN = BUILDER
            .comment("Scale for film grain in region looks and the Ring's look: 0 = none, 2 = twice.")
            .defineInRange("atmosphere.grain", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_SMEAR = BUILDER
            .comment("Scale for the smear on sharp camera turns (the Ring's look, and any region look with 'smear'):",
                    "0 = none, 2 = twice as long. Reduce motion turns it off too.")
            .defineInRange("atmosphere.smear", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_SMEAR_FROM = BUILDER
            .comment("Camera turns slower than this (degrees a second) never smear, so small mouse movements stay steady.")
            .defineInRange("atmosphere.smearFrom", 180.0, 0.0, 2000.0);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_SMEAR_FULL = BUILDER
            .comment("Camera turns this fast (degrees a second) or faster get the full smear.")
            .defineInRange("atmosphere.smearFull", 720.0, 1.0, 4000.0);

    public static final ModConfigSpec.BooleanValue ATMOSPHERE_OVER_SHADER_PACKS = BUILDER
            .comment("With an Iris shader pack on, still draw the region looks and the Ring's look on top of it.")
            .define("atmosphere.overShaderPacks", true);

    public static final ModConfigSpec.DoubleValue ATMOSPHERE_SHADER_PACK_GRADING = BUILDER
            .comment("With an Iris shader pack on, scale for region colour grading (packs grade colour themselves).",
                    "The Ring's look is not scaled by this.")
            .defineInRange("atmosphere.shaderPackGrading", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue VFX_PARTICLES = BUILDER
            .comment("Atmosphere particles (fireflies, falling leaves, pollen, mist wisps, waterfall spray, storms):",
                    "0 = none, 1 = as written in the region looks, 2 = twice as many.")
            .defineInRange("vfx.particles", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue VFX_FALLS = BUILDER
            .comment("Spray and mist where waterfalls land, embers over lava, steam over magma.")
            .define("vfx.falls", true);

    public static final ModConfigSpec.BooleanValue VFX_MIST = BUILDER
            .comment("Valley mist (a height fog; drawn in the fog with a shader pack on).")
            .define("vfx.mist", true);

    public static final ModConfigSpec.BooleanValue VFX_SHAFTS = BUILDER
            .comment("Sun shafts through trees and past peaks (without a shader pack; packs have their own).")
            .define("vfx.shafts", true);

    public static final ModConfigSpec.BooleanValue VFX_AURORA = BUILDER
            .comment("Northern lights in the far north's night sky.")
            .define("vfx.aurora", true);

    public static final ModConfigSpec.BooleanValue WIND_PUSH = BUILDER
            .comment("Strong wind pushes you where you stand exposed to it (a gale on a pass, a blizzard).")
            .define("survival.windPush", true);

    public static final ModConfigSpec.BooleanValue VFX_SEASON_COLOURS = BUILDER
            .comment("Grass and leaves change colour with Middle-earth's seasons (data: season/colours.json).")
            .define("vfx.seasonColours", true);

    public static final ModConfigSpec.BooleanValue VFX_SEASON_GRADE = BUILDER
            .comment("A seasonal colour grade in Middle-earth: warm autumn light, a cold pale winter.")
            .define("vfx.seasonGrade", true);

    public static final ModConfigSpec.BooleanValue VFX_STORM_STYLE = BUILDER
            .comment("The storm look where you stand: a cool, dark grade, a low storm ceiling, lightning bolts and",
                    "flashes, rain veils on the horizon (stronger with a shader pack; data: weather/storm_style.json).")
            .define("vfx.stormStyle", true);

    public static final ModConfigSpec.BooleanValue VFX_CLOUD_SKY = BUILDER
            .comment("The simulated weather's clouds in the sky: every kind (cumulus, stratus, nimbostratus, cumulonimbus,",
                    "altocumulus, altostratus, cirrus...) at its real height out to the horizon, darker as it fills with water.",
                    "Replaces vanilla's clouds in Middle-earth.")
            .define("vfx.cloudSky", true);

    public static final ModConfigSpec.BooleanValue VFX_CLOUD_SHADER = BUILDER
            .comment("Draw the cloud sky with its own shader (clouds as lit volumes). Off, or under a shader pack, textured",
                    "sheets are drawn instead.")
            .define("vfx.cloudShader", true);

    public static final ModConfigSpec.IntValue VFX_CLOUD_RESOLUTION = BUILDER
            .comment("The cloud shader draws at 1/this of the screen's width and height (2: a quarter of the pixels).")
            .defineInRange("vfx.cloudResolution", 2, 1, 4);

    public static final ModConfigSpec.IntValue VFX_CLOUD_STEPS = BUILDER
            .comment("Steps through the low cloud for each pixel (more: smoother, slower).")
            .defineInRange("vfx.cloudSteps", 32, 8, 64);

    public static final ModConfigSpec.IntValue VFX_CLOUD_DETAIL = BUILDER
            .comment("Cloud sky detail: pieces each 26 km model cell is cut into across (more: softer edges, more to draw).")
            .defineInRange("vfx.cloudDetail", 4, 2, 8);

    public static final ModConfigSpec.IntValue VFX_CLOUD_RANGE_KM = BUILDER
            .comment("How far out the cloud sky is drawn, km (high cloud is seen ~400 km off).")
            .defineInRange("vfx.cloudRangeKm", 420, 120, 420);

    public static final ModConfigSpec.BooleanValue VFX_SKY_STORMS = BUILDER
            .comment("Storms you can see coming: the simulated weather's storms drawn in the sky where they are (cloud",
                    "towers, decks, rain curtains, lightning with thunder after its delay).")
            .define("vfx.skyStorms", true);

    public static final ModConfigSpec.BooleanValue VFX_STORMS = BUILDER
            .comment("Regional storms: rain becomes sandstorms in the deserts, blizzards on the high mountains, ash in Mordor.")
            .define("vfx.storms", true);

    public static final ModConfigSpec.BooleanValue RING_LOOK = BUILDER
            .comment("The wraith-world look while you wear a ring of power (assets/<ns>/ring_look/*.json).")
            .define("ring.look", true);

    public static final ModConfigSpec.DoubleValue RING_STRENGTH = BUILDER
            .comment("Scale for the Ring's look: 0.5 = half as strong, 2 = twice.")
            .defineInRange("ring.strength", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue SKY = BUILDER
            .comment("Middle-earth's own sky: LOTR's sun, moon, night sky and Earendil.")
            .define("sky.enabled", true);

    /** What the title screen shows behind its buttons. */
    public enum MenuBackdrop { MAP, PANORAMA }

    public static final ModConfigSpec.EnumValue<MenuBackdrop> MENU_BACKDROP = BUILDER
            .comment("Title screen backdrop: MAP is LOTR's (the Middle-earth map drifting from place to place, read from",
                    "the LOTR jar), PANORAMA the Shire panorama.")
            .defineEnum("menu.backdrop", MenuBackdrop.MAP);

    public static final ModConfigSpec.DoubleValue MENU_MAP_ZOOM = BUILDER
            .comment("Title screen map: GUI pixels per map pixel (bigger is closer).")
            .defineInRange("menu.mapZoom", 1.0, 0.25, 8.0);

    public static final ModConfigSpec.DoubleValue MENU_MAP_SPEED = BUILDER
            .comment("Title screen map: how fast it drifts, in map pixels a second (0 = still).")
            .defineInRange("menu.mapSpeed", 6.0, 0.0, 100.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private LotrClientConfig() {}
}
