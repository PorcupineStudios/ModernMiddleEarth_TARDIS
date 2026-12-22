package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A caste of Zygon ({@code data/<ns>/tardis/zygon/caste/*.json}): hatchling, zygon, warrior and commander ship with the
 * mod, packs may add more. The look of a caste is {@code textures/entity/zygon/<caste path>.png} in its namespace; the
 * name is lang {@code zygon.<ns>.<path>}.
 *
 * @param health       health points
 * @param damage       what the sting does
 * @param speed        walking speed
 * @param armor        armour points
 * @param scale        size
 * @param infiltrates  whether it takes people and wears their form
 * @param discharge    the electric discharge, if it has one
 * @param fearsFire    whether it backs away from fire
 * @param signals      whether it marks its enemies for the Skarasen
 * @param leads        whether it can agree to a treaty and trades under one
 * @param growsInto    what it grows into after {@code growTicks}
 * @param naturalWeight how often one that spawns by itself is this caste, against the others
 */
public record ZygonCaste(double health, double damage, double speed, double armor, double scale, boolean infiltrates,
        Optional<Discharge> discharge, boolean fearsFire, boolean signals, boolean leads,
        Optional<ResourceLocation> growsInto, int growTicks, int naturalWeight) {

    /** A bolt from the hands: charged for {@code charge} ticks in plain sight, then it hits within {@code range}. */
    public record Discharge(float damage, double range, int charge, int cooldown) {
        static final Codec<Discharge> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("damage", 7f).forGetter(Discharge::damage),
                Codec.DOUBLE.optionalFieldOf("range", 10.0).forGetter(Discharge::range),
                Codec.INT.optionalFieldOf("charge", 30).forGetter(Discharge::charge),
                Codec.INT.optionalFieldOf("cooldown", 120).forGetter(Discharge::cooldown))
                .apply(i, Discharge::new));
    }

    public static final Codec<ZygonCaste> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("health", 30.0).forGetter(ZygonCaste::health),
            Codec.DOUBLE.optionalFieldOf("damage", 5.0).forGetter(ZygonCaste::damage),
            Codec.DOUBLE.optionalFieldOf("speed", 0.27).forGetter(ZygonCaste::speed),
            Codec.DOUBLE.optionalFieldOf("armor", 4.0).forGetter(ZygonCaste::armor),
            Codec.DOUBLE.optionalFieldOf("scale", 1.0).forGetter(ZygonCaste::scale),
            Codec.BOOL.optionalFieldOf("infiltrates", true).forGetter(ZygonCaste::infiltrates),
            Discharge.CODEC.optionalFieldOf("discharge").forGetter(ZygonCaste::discharge),
            Codec.BOOL.optionalFieldOf("fears_fire", true).forGetter(ZygonCaste::fearsFire),
            Codec.BOOL.optionalFieldOf("signals_skarasen", false).forGetter(ZygonCaste::signals),
            Codec.BOOL.optionalFieldOf("leads", false).forGetter(ZygonCaste::leads),
            ResourceLocation.CODEC.optionalFieldOf("grows_into").forGetter(ZygonCaste::growsInto),
            Codec.INT.optionalFieldOf("grow_ticks", 24000).forGetter(ZygonCaste::growTicks),
            Codec.INT.optionalFieldOf("natural_weight", 0).forGetter(ZygonCaste::naturalWeight))
            .apply(i, ZygonCaste::new));

    public static final ResourceLocation HATCHLING = TardisRB.id("hatchling");
    public static final ResourceLocation ZYGON = TardisRB.id("zygon");
    public static final ResourceLocation WARRIOR = TardisRB.id("warrior");
    public static final ResourceLocation COMMANDER = TardisRB.id("commander");

    private static final ZygonCaste DEFAULT =
            CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow();

    static final CodecJsonLoader<ZygonCaste> LOADER = new CodecJsonLoader<>("tardis/zygon/caste", CODEC);

    public static Map<ResourceLocation, ZygonCaste> all() {
        return LOADER.entries();
    }

    /** The caste's numbers (server side; a missing file gives a plain Zygon). */
    public static ZygonCaste of(ResourceLocation id) {
        return LOADER.entries().getOrDefault(id, DEFAULT);
    }
}
