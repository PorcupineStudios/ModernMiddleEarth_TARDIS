package com.porcupinestudios.lotrport.palantir;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.scry.ScrySettings;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * Palantír tuning, {@code data/<ns>/palantir/settings.json} (reloaded with /reload). Every field is optional.
 *
 * @param scry how stones see and how battles of wills go, at the top level of the file ({@link ScrySettings})
 * @param crafted how a crafted stone (one of a player's own, not one of the seven) serves in battle and draws the Eye
 * @param eye the Eye, which may seize a gaze (useful and dangerous in singleplayer)
 */
public record PalantirSettings(ScrySettings scry, Crafted crafted, Eye eye) {
    /**
     * A crafted stone's will, Eye chance and colour (the seven have theirs in {@code palantir_stone/*.json}).
     */
    public record Crafted(double will, double eyeChance, int color) {
        public static final Crafted DEFAULT = new Crafted(0.8, 1.5, 0x5A6478);
        public static final Codec<Crafted> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.05, 10).optionalFieldOf("will", 0.8).forGetter(Crafted::will),
                Codec.doubleRange(0, 100).optionalFieldOf("eye_chance", 1.5).forGetter(Crafted::eyeChance),
                StoneDef.COLOR.optionalFieldOf("color", 0x5A6478).forGetter(Crafted::color))
                .apply(i, Crafted::new));
    }

    /**
     * @param chance chance that the Eye seizes a gaze, times the stone's {@code eye_chance}
     * @param will the Eye's will
     * @param accuracy chance the Eye pushes on each pulse (else it pushes off the pulse)
     * @param spared players pledged to one of these factions are never seized
     * @param clarityTicks after beating the Eye, every vision is clear for this long
     */
    public record Eye(double chance, double will, double accuracy, List<ResourceLocation> spared, int clarityTicks) {
        public static final Eye DEFAULT = new Eye(0.08, 1.0, 0.7, List.of(), 6000);
        public static final Codec<Eye> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 0.08).forGetter(Eye::chance),
                Codec.DOUBLE.optionalFieldOf("will", 1.0).forGetter(Eye::will),
                Codec.doubleRange(0, 1).optionalFieldOf("accuracy", 0.7).forGetter(Eye::accuracy),
                ResourceLocation.CODEC.listOf().optionalFieldOf("spared_factions", List.of()).forGetter(Eye::spared),
                Codec.intRange(0, 1_000_000).optionalFieldOf("clarity_ticks", 6000).forGetter(Eye::clarityTicks))
                .apply(i, Eye::new));
    }

    public static final PalantirSettings DEFAULT = new PalantirSettings(ScrySettings.DEFAULT, Crafted.DEFAULT,
            Eye.DEFAULT);

    public static final Codec<PalantirSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            ScrySettings.MAP_CODEC.forGetter(PalantirSettings::scry),
            Crafted.CODEC.optionalFieldOf("crafted", Crafted.DEFAULT).forGetter(PalantirSettings::crafted),
            Eye.CODEC.optionalFieldOf("eye", Eye.DEFAULT).forGetter(PalantirSettings::eye))
            .apply(i, PalantirSettings::new));
}
