package com.porcupinestudios.lotrport.palantir;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One of the seven seeing-stones, {@code data/<ns>/palantir_stone/<id>.json}. A stone item carries the id of the stone
 * it is ({@code lotr_port:palantir_stone} component). The seven are placed in the world (one each); crafted stones are
 * extra, each bound to its maker when first used, and take their numbers from the settings' {@code crafted}.
 *
 * @param name the stone's name (translation key, or plain text)
 * @param will how strongly the stone serves its user in a battle of wills (1 = an ordinary stone)
 * @param eyeChance how much likelier the Eye is to seize a gaze through this stone (1 = as likely as the settings say)
 * @param color the stone's glow in the vision, as 0xRRGGBB
 */
public record StoneDef(String name, double will, double eyeChance, int color) {
    /** A colour written as {@code "#RRGGBB"}. */
    public static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(StoneDef::parseColor,
            c -> String.format("#%06X", c));

    public static final Codec<StoneDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(StoneDef::name),
            Codec.doubleRange(0.05, 10).optionalFieldOf("will", 1.0).forGetter(StoneDef::will),
            Codec.doubleRange(0, 100).optionalFieldOf("eye_chance", 1.0).forGetter(StoneDef::eyeChance),
            COLOR.optionalFieldOf("color", 0x6E7FA8).forGetter(StoneDef::color))
            .apply(i, StoneDef::new));

    private static com.mojang.serialization.DataResult<Integer> parseColor(String s) {
        try {
            return com.mojang.serialization.DataResult.success(Integer.parseInt(s.replace("#", ""), 16) & 0xFFFFFF);
        } catch (NumberFormatException e) {
            return com.mojang.serialization.DataResult.error(() -> "not a colour: " + s);
        }
    }
}
