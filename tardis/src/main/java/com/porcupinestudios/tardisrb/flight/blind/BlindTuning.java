package com.porcupinestudios.tardisrb.flight.blind;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The numbers of blind flight, from {@code data/<ns>/tardis/blind_flight/*.json} (the file {@code tardis_rb:settings},
 * whose comments say what each one does). Speeds are in blocks per second. Reloads with {@code /reload}.
 */
public record BlindTuning(double fullSpeed, int throttleNotches, double acceleration, double turnRate,
        long launchCharge, double chargePerSecond, int fixes, long fixCharge, double fixChargePerSecond,
        int landingRadius, int chartCell, int chartRadius) {

    static final BlindTuning DEFAULT = new BlindTuning(30, 4, 6, 15, 10, 1, 1, 15, 1, 12, 64, 256);
    static final Codec<BlindTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("full_speed", DEFAULT.fullSpeed).forGetter(BlindTuning::fullSpeed),
            Codec.intRange(1, 16).optionalFieldOf("throttle_notches", DEFAULT.throttleNotches)
                    .forGetter(BlindTuning::throttleNotches),
            Codec.DOUBLE.optionalFieldOf("acceleration", DEFAULT.acceleration).forGetter(BlindTuning::acceleration),
            Codec.DOUBLE.optionalFieldOf("turn_rate", DEFAULT.turnRate).forGetter(BlindTuning::turnRate),
            Codec.LONG.optionalFieldOf("launch_charge", DEFAULT.launchCharge).forGetter(BlindTuning::launchCharge),
            Codec.DOUBLE.optionalFieldOf("charge_per_second", DEFAULT.chargePerSecond)
                    .forGetter(BlindTuning::chargePerSecond),
            Codec.INT.optionalFieldOf("fixes", DEFAULT.fixes).forGetter(BlindTuning::fixes),
            Codec.LONG.optionalFieldOf("fix_charge", DEFAULT.fixCharge).forGetter(BlindTuning::fixCharge),
            Codec.DOUBLE.optionalFieldOf("fix_charge_per_second", DEFAULT.fixChargePerSecond)
                    .forGetter(BlindTuning::fixChargePerSecond),
            Codec.intRange(0, 32).optionalFieldOf("landing_radius", DEFAULT.landingRadius)
                    .forGetter(BlindTuning::landingRadius),
            Codec.intRange(16, 4096).optionalFieldOf("chart_cell", DEFAULT.chartCell).forGetter(BlindTuning::chartCell),
            Codec.intRange(0, 4096).optionalFieldOf("chart_radius", DEFAULT.chartRadius)
                    .forGetter(BlindTuning::chartRadius))
            .apply(i, BlindTuning::new));

    private static final CodecJsonLoader<BlindTuning> LOADER = new CodecJsonLoader<>("tardis/blind_flight", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static BlindTuning get() {
        BlindTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : DEFAULT;
    }
}
