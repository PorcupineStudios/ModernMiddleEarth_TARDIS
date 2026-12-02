package com.porcupinestudios.lotrport.travel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Custom waypoint tuning: {@code data/<namespace>/custom_waypoint/settings.json}, reloaded with /reload. The defaults
 * are LOTR 1.7.10's.
 *
 * @param enabled whether players may make custom waypoints at all (operators always may)
 * @param base how many a player may have with no achievements (LOTR: 5)
 * @param achievementsPerExtra one more per this many achievements (LOTR: 5; 0 = never more)
 * @param minY lowest block y a waypoint may be made at (LOTR's config "Custom waypoint minimum y-level"; the default,
 *        -2048, is no limit)
 * @param maxNameLength longest name (LOTR's text box: 32)
 * @param unlockRange a waypoint shared with you opens once you come within this many blocks of it (LOTR: 1000)
 * @param middleEarthOnly waypoints may only be made in Middle-earth, as in LOTR
 */
public record CustomWaypointSettings(boolean enabled, int base, int achievementsPerExtra, int minY, int maxNameLength,
        double unlockRange, boolean middleEarthOnly) {
    public static final CustomWaypointSettings DEFAULT = new CustomWaypointSettings(true, 5, 5, -2048, 32, 1000, true);

    public static final Codec<CustomWaypointSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled()).forGetter(CustomWaypointSettings::enabled),
            Codec.INT.optionalFieldOf("base", DEFAULT.base()).forGetter(CustomWaypointSettings::base),
            Codec.INT.optionalFieldOf("achievements_per_extra", DEFAULT.achievementsPerExtra())
                    .forGetter(CustomWaypointSettings::achievementsPerExtra),
            Codec.INT.optionalFieldOf("min_y", DEFAULT.minY()).forGetter(CustomWaypointSettings::minY),
            Codec.INT.optionalFieldOf("max_name_length", DEFAULT.maxNameLength())
                    .forGetter(CustomWaypointSettings::maxNameLength),
            Codec.DOUBLE.optionalFieldOf("unlock_range", DEFAULT.unlockRange())
                    .forGetter(CustomWaypointSettings::unlockRange),
            Codec.BOOL.optionalFieldOf("middle_earth_only", DEFAULT.middleEarthOnly())
                    .forGetter(CustomWaypointSettings::middleEarthOnly))
            .apply(i, CustomWaypointSettings::new));
}
