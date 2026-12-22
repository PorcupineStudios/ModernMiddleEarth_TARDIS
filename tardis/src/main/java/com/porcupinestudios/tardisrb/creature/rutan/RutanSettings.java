package com.porcupinestudios.tardisrb.creature.rutan;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Numbers for the Rutans, {@code data/<ns>/tardis/rutan/settings.json}, merged over namespaces.
 *
 * @param fire what heat and fire damage are multiplied by
 * @param honour what killing one is worth to the Sontarans
 */
public record RutanSettings(float health, float armour, float touch, float fire, int honour, Shock shock,
        Arrival arrival) {
    /**
     * The discharge.
     *
     * @param charge ticks it glows before it lets go
     * @param jumps how many more bodies it leaps to, each within {@code jumpRange} of the last
     * @param fade what each leap leaves of the damage
     * @param wet times this on a wet body; {@code metal} more for each piece of conducting armour
     * @param ground a conductor this near the target takes it all
     */
    public record Shock(float damage, double range, int charge, int cooldown, int jumps, double jumpRange, float fade,
            float wet, float metal, int ground) {
        static final Codec<Shock> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("damage").forGetter(Shock::damage),
                Codec.DOUBLE.fieldOf("range").forGetter(Shock::range),
                Codec.INT.fieldOf("charge").forGetter(Shock::charge),
                Codec.INT.fieldOf("cooldown").forGetter(Shock::cooldown),
                Codec.INT.fieldOf("jumps").forGetter(Shock::jumps),
                Codec.DOUBLE.fieldOf("jump_range").forGetter(Shock::jumpRange),
                Codec.FLOAT.fieldOf("fade").forGetter(Shock::fade), Codec.FLOAT.fieldOf("wet").forGetter(Shock::wet),
                Codec.FLOAT.fieldOf("metal").forGetter(Shock::metal),
                Codec.intRange(0, 8).fieldOf("ground").forGetter(Shock::ground)).apply(i, Shock::new));
    }

    /**
     * Lone scouts that come down with thunder.
     *
     * @param every ticks between rolls, each with this {@code chance} for one player of the world
     * @param most no more come while this many are loaded
     */
    public record Arrival(List<ResourceLocation> dimensions, int every, float chance, int near, int far, int most) {
        static final Codec<Arrival> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().fieldOf("dimensions").forGetter(Arrival::dimensions),
                Codec.intRange(1, 24000).fieldOf("every").forGetter(Arrival::every),
                Codec.floatRange(0, 1).fieldOf("chance").forGetter(Arrival::chance),
                Codec.INT.fieldOf("near").forGetter(Arrival::near), Codec.INT.fieldOf("far").forGetter(Arrival::far),
                Codec.INT.fieldOf("most").forGetter(Arrival::most)).apply(i, Arrival::new));
    }

    private static final Codec<RutanSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("health").forGetter(RutanSettings::health),
            Codec.FLOAT.fieldOf("armour").forGetter(RutanSettings::armour),
            Codec.FLOAT.fieldOf("touch").forGetter(RutanSettings::touch),
            Codec.FLOAT.fieldOf("fire").forGetter(RutanSettings::fire),
            Codec.INT.fieldOf("honour").forGetter(RutanSettings::honour),
            Shock.CODEC.fieldOf("shock").forGetter(RutanSettings::shock),
            Arrival.CODEC.fieldOf("arrival").forGetter(RutanSettings::arrival)).apply(i, RutanSettings::new));
    private static volatile RutanSettings now;

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new MergedJsonLoader("tardis/rutan",
                "settings", RutanSettings::read)));
    }

    private static void read(JsonObject json) {
        CODEC.parse(JsonOps.INSTANCE, json).ifSuccess(s -> now = s)
                .ifError(e -> TardisRB.LOG.error("[tardis/rutan] settings: {}", e.message()));
    }

    /** Server side only: loaded with the world's data, before anything ticks. */
    public static RutanSettings get() {
        RutanSettings s = now;
        if (s == null) {
            throw new IllegalStateException("Rutan settings asked for before the world's data loaded");
        }
        return s;
    }
}
