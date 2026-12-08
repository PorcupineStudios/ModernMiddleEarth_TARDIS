package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One station of the console ({@code tardis/station/<id>.json}, docs/plans/console-redesign.md): a panel with a fixed
 * set of {@code sockets} (where a control of one kind stands) and {@code tiers} that put controls in those sockets.
 * The layout is the same in every interior style; a style only gives each kind its model.
 * <ul>
 * <li>{@code panel} 0-5 (0 faces the door).</li>
 * <li>{@code sockets}: name -> {@code kind}, {@code u} (blocks right of the panel's middle), {@code v} (blocks up
 * the slope from the outer edge), {@code turn}, {@code scale}.</li>
 * <li>{@code tiers}: lowest first. The highest tier whose {@code requirements} hold is the station's tier now, worked
 * out from the TARDIS each time (nothing stored). Each maps socket -> control id; a socket may stay empty.</li>
 * </ul>
 */
public record Station(int panel, Map<String, Socket> sockets, List<Tier> tiers) {
    public static final Codec<Station> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 5).fieldOf("panel").forGetter(Station::panel),
            Codec.unboundedMap(Codec.STRING, Socket.CODEC).fieldOf("sockets").forGetter(Station::sockets),
            Tier.CODEC.listOf().optionalFieldOf("tiers", List.of()).forGetter(Station::tiers))
            .apply(i, Station::new));

    /** Where a control of one {@code kind} stands on the station's panel. */
    public record Socket(String kind, float u, float v, float turn, float scale) {
        public static final Codec<Socket> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Socket::kind),
                Codec.FLOAT.optionalFieldOf("u", 0F).forGetter(Socket::u),
                Codec.FLOAT.optionalFieldOf("v", 0.3F).forGetter(Socket::v),
                Codec.FLOAT.optionalFieldOf("turn", 0F).forGetter(Socket::turn),
                Codec.FLOAT.optionalFieldOf("scale", 1F).forGetter(Socket::scale))
                .apply(i, Socket::new));
    }

    /** One tier: when it applies and which control stands in which socket. */
    public record Tier(Optional<Condition> requirements, Map<String, ResourceLocation> controls) {
        public static final Codec<Tier> CODEC = RecordCodecBuilder.create(i -> i.group(
                Conditions.CODEC.optionalFieldOf("requirements").forGetter(Tier::requirements),
                Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).optionalFieldOf("controls", Map.of())
                        .forGetter(Tier::controls))
                .apply(i, Tier::new));
    }

    /** The station's tier now: the index of the highest tier whose requirements hold, or -1 if none does. */
    public int tier(ConditionContext context) {
        for (int t = tiers.size() - 1; t >= 0; t--) {
            if (tiers.get(t).requirements().map(r -> r.test(context)).orElse(true)) {
                return t;
            }
        }
        return -1;
    }
}
