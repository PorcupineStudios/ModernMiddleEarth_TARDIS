package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * How a room's quality (0-100) is scored ({@code ringrealms/room_quality/default.json}): its size and its decorations
 * (the {@code ringrealms:quality} block tag), each to a cap, plus the optional features of its type
 * ({@link RoomTypeDef#optional}). {@code levels} name the bands of the plaque screen's quality bar.
 *
 * @param perFloor points a floor block of size, up to {@code sizeMax}
 * @param perDecoration points a decoration block, up to {@code decorationMax}
 * @param levels the bands, lowest first: a band runs from its {@code from} to the next one's
 */
public record QualityDef(double perFloor, double sizeMax, double perDecoration, double decorationMax,
        List<Level> levels) {
    public static final QualityDef DEFAULT = new QualityDef(2, 30, 5, 40, List.of(new Level("Awful", 0),
            new Level("Poor", 20), new Level("Meh", 40), new Level("Good", 60), new Level("Great", 80)));

    public static final Codec<QualityDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("per_floor", DEFAULT.perFloor).forGetter(QualityDef::perFloor),
            Codec.DOUBLE.optionalFieldOf("size_max", DEFAULT.sizeMax).forGetter(QualityDef::sizeMax),
            Codec.DOUBLE.optionalFieldOf("per_decoration", DEFAULT.perDecoration).forGetter(QualityDef::perDecoration),
            Codec.DOUBLE.optionalFieldOf("decoration_max", DEFAULT.decorationMax).forGetter(QualityDef::decorationMax),
            Level.CODEC.listOf().optionalFieldOf("levels", DEFAULT.levels).forGetter(QualityDef::levels))
            .apply(i, QualityDef::new));

    /** A named band of the quality bar. */
    public record Level(String name, double from) {
        public static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Level::name),
                Codec.DOUBLE.fieldOf("from").forGetter(Level::from))
                .apply(i, Level::new));
    }

    /** The band a quality falls in. */
    public String level(double quality) {
        String out = levels.isEmpty() ? "" : levels.get(0).name();
        for (Level l : levels) {
            if (quality >= l.from()) {
                out = l.name();
            }
        }
        return out;
    }
}
