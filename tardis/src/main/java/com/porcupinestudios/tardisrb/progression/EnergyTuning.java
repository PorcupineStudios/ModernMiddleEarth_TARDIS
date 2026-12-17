package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * The TARDIS's energies at work (docs/plans/tardis-energy.md, Kayla 2026-12-09). {@code artron}: what flying makes.
 * {@code rift}: the rifts in the world and how a landed TARDIS absorbs them.
 */
public record EnergyTuning(Artron artron, Rift rift) {
    public static final EnergyTuning DEFAULT = new EnergyTuning(Artron.DEFAULT, Rift.DEFAULT);

    /**
     * Artron is made while flying (Kayla: "energy called Artron that the Tardis actually generates during flight"):
     * {@code per_kinetic} artron for every kinetic energy flight burns (hops, jumps, the vortex, piloting), plus
     * {@code per_second} for each second in flight (the vortex or piloted). Both x (1 + the {@code artron_gain} stat).
     */
    public record Artron(double perKinetic, double perSecond) {
        public static final Artron DEFAULT = new Artron(0, 0);
        public static final Codec<Artron> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1000).optionalFieldOf("per_kinetic", DEFAULT.perKinetic)
                        .forGetter(Artron::perKinetic),
                Codec.doubleRange(0, 1000).optionalFieldOf("per_second", DEFAULT.perSecond)
                        .forGetter(Artron::perSecond))
                .apply(i, Artron::new));
    }

    /**
     * Rifts (Kayla: "energy the Tardis has to absorb from Rifts"): every {@code spawn_interval} ticks each player in a
     * listed dimension ({@code dimensions}, empty = any but the TARDIS's own) has {@code spawn_chance} of a rift opening
     * {@code spawn_min}..{@code spawn_max} blocks away on the surface, unless {@code max_near} are already within
     * {@code spawn_max}. A rift holds {@code energy_min}..{@code energy_max} and closes after {@code lifetime} ticks or
     * when drained. A landed TARDIS with the {@code tardis_rb:rift_scoop} feature, its box within {@code reach} (+ the
     * {@code rift_reach} stat) blocks, draws {@code absorb_per_second} x (1 + {@code rift_absorb} stat) a second into
     * its rift store.
     */
    public record Rift(boolean enabled, List<ResourceLocation> dimensions, int spawnInterval, double spawnChance,
            int spawnMin, int spawnMax, int maxNear, long energyMin, long energyMax, int lifetime, double reach,
            double absorbPerSecond) {
        public static final Rift DEFAULT = new Rift(false, List.of(), 1200, 0.05, 48, 160, 1, 200, 800, 72000, 12,
                5);
        public static final Codec<Rift> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Rift::enabled),
                ResourceLocation.CODEC.listOf().optionalFieldOf("dimensions", DEFAULT.dimensions)
                        .forGetter(Rift::dimensions),
                Codec.intRange(20, 1 << 20).optionalFieldOf("spawn_interval", DEFAULT.spawnInterval)
                        .forGetter(Rift::spawnInterval),
                Codec.doubleRange(0, 1).optionalFieldOf("spawn_chance", DEFAULT.spawnChance)
                        .forGetter(Rift::spawnChance),
                Codec.intRange(0, 4096).optionalFieldOf("spawn_min", DEFAULT.spawnMin).forGetter(Rift::spawnMin),
                Codec.intRange(1, 4096).optionalFieldOf("spawn_max", DEFAULT.spawnMax).forGetter(Rift::spawnMax),
                Codec.intRange(0, 64).optionalFieldOf("max_near", DEFAULT.maxNear).forGetter(Rift::maxNear),
                Codec.LONG.optionalFieldOf("energy_min", DEFAULT.energyMin).forGetter(Rift::energyMin),
                Codec.LONG.optionalFieldOf("energy_max", DEFAULT.energyMax).forGetter(Rift::energyMax),
                Codec.intRange(20, Integer.MAX_VALUE).optionalFieldOf("lifetime", DEFAULT.lifetime)
                        .forGetter(Rift::lifetime),
                Codec.doubleRange(0, 256).optionalFieldOf("reach", DEFAULT.reach).forGetter(Rift::reach),
                Codec.doubleRange(0, 1 << 20).optionalFieldOf("absorb_per_second", DEFAULT.absorbPerSecond)
                        .forGetter(Rift::absorbPerSecond))
                .apply(i, Rift::new));
    }

    public static final Codec<EnergyTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Artron.CODEC.optionalFieldOf("artron", Artron.DEFAULT).forGetter(EnergyTuning::artron),
            Rift.CODEC.optionalFieldOf("rift", Rift.DEFAULT).forGetter(EnergyTuning::rift))
            .apply(i, EnergyTuning::new));
}
