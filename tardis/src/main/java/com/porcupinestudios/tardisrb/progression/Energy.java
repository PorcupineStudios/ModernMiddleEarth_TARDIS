package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A kind of energy the TARDIS keeps (Kayla 2026-12-09: "rework all of the costs ... to cost energy"): one store per
 * kind on the record, filled and spent by name. Data {@code tardis/energy/<id>.json}, so new kinds (Stormlight,
 * palantir light) are a file: {@code name}, {@code colour} (0xRRGGBB for the bars), {@code cap_stat} (the stat that
 * caps the store), {@code order} (where its bar sits). Shipped: kinetic (from Create SU, drained by flight), artron
 * (made by flying, pays for growth), rift (absorbed from rifts, pays for the top tiers).
 */
public record Energy(String name, int colour, String capStat, int order) {
    public static final ResourceLocation KINETIC = ResourceLocation.fromNamespaceAndPath("tardis_rb", "kinetic");
    public static final ResourceLocation ARTRON = ResourceLocation.fromNamespaceAndPath("tardis_rb", "artron");
    public static final ResourceLocation RIFT = ResourceLocation.fromNamespaceAndPath("tardis_rb", "rift");

    public static final Codec<Energy> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Energy::name),
            Codec.INT.optionalFieldOf("colour", 0xFFFFFF).forGetter(Energy::colour),
            Codec.STRING.fieldOf("cap_stat").forGetter(Energy::capStat),
            Codec.INT.optionalFieldOf("order", 0).forGetter(Energy::order))
            .apply(i, Energy::new));

    /** The kinds in bar order. */
    public static List<Map.Entry<ResourceLocation, Energy>> ordered() {
        return TardisContent.get().energies().entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceLocation, Energy> e) -> e.getValue().order())
                        .thenComparing(e -> e.getKey().toString()))
                .toList();
    }

    /** The kind's name, or its id when no file defines it. */
    public static String nameOf(ResourceLocation id) {
        Energy e = TardisContent.get().energies().get(id);
        return e == null ? id.getPath() : e.name();
    }
}
