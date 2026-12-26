package com.porcupinestudios.tardisrb.flight.blind;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Everything that shapes the vortex's {@link Currents}, in one file of its own ({@code data/<ns>/tardis/currents/},
 * the file {@code tardis_rb:vortex}, whose comment says what each number does), so an outside tuning tool can read and
 * write it. Reloads with {@code /reload}.
 */
public record CurrentTuning(List<CurrentTuning.Layer> layers, CurrentTuning.Broken broken, double wander,
        double wanderSeconds) {

    /** One pattern of currents; {@code chartedOnly}: the chart shows it only where the ship has flown. */
    public record Layer(double scale, double strength, boolean chartedOnly) {
        static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(16, 1 << 20).fieldOf("scale").forGetter(Layer::scale),
                Codec.DOUBLE.fieldOf("strength").forGetter(Layer::strength),
                Codec.BOOL.optionalFieldOf("charted_only", false).forGetter(Layer::chartedOnly))
                .apply(i, Layer::new));
    }

    /**
     * Patches where the currents don't close into loops: where smooth noise about {@code scale} blocks across is over
     * {@code above} (-1 to 1; the higher, the rarer), easing in over {@code edge}, the flow turns to run toward or away
     * from points instead of round them. {@code strength} 0 turns the patches off, 1 breaks their middles fully.
     */
    public record Broken(double scale, double above, double edge, double strength) {
        static final Broken DEFAULT = new Broken(1500, 0.3, 0.2, 1);
        static final Codec<Broken> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(16, 1 << 20).optionalFieldOf("scale", DEFAULT.scale).forGetter(Broken::scale),
                Codec.DOUBLE.optionalFieldOf("above", DEFAULT.above).forGetter(Broken::above),
                Codec.doubleRange(0.001, 2).optionalFieldOf("edge", DEFAULT.edge).forGetter(Broken::edge),
                Codec.doubleRange(0, 1).optionalFieldOf("strength", DEFAULT.strength).forGetter(Broken::strength))
                .apply(i, Broken::new));
    }

    static final CurrentTuning DEFAULT = new CurrentTuning(List.of(new Layer(1600, 4, false),
            new Layer(700, 3, true), new Layer(280, 1.5, true)), Broken.DEFAULT, 0.3, 25);
    static final Codec<CurrentTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Layer.CODEC.listOf().optionalFieldOf("layers", DEFAULT.layers).forGetter(CurrentTuning::layers),
            Broken.CODEC.optionalFieldOf("broken", DEFAULT.broken).forGetter(CurrentTuning::broken),
            Codec.DOUBLE.optionalFieldOf("wander", DEFAULT.wander).forGetter(CurrentTuning::wander),
            Codec.doubleRange(0.1, 1 << 20).optionalFieldOf("wander_seconds", DEFAULT.wanderSeconds)
                    .forGetter(CurrentTuning::wanderSeconds))
            .apply(i, CurrentTuning::new));

    private static final CodecJsonLoader<CurrentTuning> LOADER = new CodecJsonLoader<>("tardis/currents", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static CurrentTuning get() {
        CurrentTuning t = LOADER.entries().get(TardisRB.id("vortex"));
        return t != null ? t : DEFAULT;
    }
}
