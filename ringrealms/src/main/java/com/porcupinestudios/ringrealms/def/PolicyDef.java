package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A policy ({@code ringrealms/policy/<id>.json}), Stellaris style. It takes {@code complexity} from what the colony's
 * level allows, and {@code points} from (negative) or into (positive) the colony's policy points: taking bad policies
 * pays for good ones.
 *
 * @param name shown name
 * @param description shown text
 * @param category the tab it sits in (labour, food, society, government, justice, military...)
 * @param complexity how much of the level's complexity it uses
 * @param points points it gives (positive) or costs (negative)
 * @param minLevel the colony level it needs
 * @param group only one policy of a group at once (governments)
 * @param modifiers named effects the systems read ({@code work_speed}, {@code food_use}, {@code rest_decay},
 *                  {@code recreation}, {@code social}, {@code safety}, {@code immigration}...), multiplied together
 *                  across policies; a missing one is 1
 * @param thought a thought every colonist holds while the policy is on, with mood scaled by their morality when
 *                {@code moral} is set (a good colonist hates executions, an evil one enjoys them)
 * @param justice how cases are judged while it is on: {@code owner} (by hand), {@code magistrate} (on evidence),
 *                {@code court} (a judge weighs it), {@code mob} (lynching)
 * @param punishments per crime, the punishment it sets (fine, prison, labour, exile, enslave, execute)
 * @param moralityPerDay how far it pushes every colonist's morality a day (negative toward evil)
 * @param market what it does to the colony's market (taking, gifts, barter, debasement)
 */
public record PolicyDef(String name, String description, String category, int complexity, int points, int minLevel,
        Optional<String> group, Map<String, Double> modifiers, Optional<ResourceLocation> thought, double moral,
        Optional<String> justice, Map<String, String> punishments, double moralityPerDay,
        Optional<MarketRules> market) {
    public static final Codec<PolicyDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(PolicyDef::name),
            Codec.STRING.optionalFieldOf("description", "").forGetter(PolicyDef::description),
            Codec.STRING.optionalFieldOf("category", "society").forGetter(PolicyDef::category),
            Codec.INT.optionalFieldOf("complexity", 1).forGetter(PolicyDef::complexity),
            Codec.INT.optionalFieldOf("points", 0).forGetter(PolicyDef::points),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(PolicyDef::minLevel),
            Codec.STRING.optionalFieldOf("group").forGetter(PolicyDef::group),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("modifiers", Map.of())
                    .forGetter(PolicyDef::modifiers),
            ResourceLocation.CODEC.optionalFieldOf("thought").forGetter(PolicyDef::thought),
            Codec.DOUBLE.optionalFieldOf("moral", 0.0).forGetter(PolicyDef::moral),
            Codec.STRING.optionalFieldOf("justice").forGetter(PolicyDef::justice),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("punishments", Map.of())
                    .forGetter(PolicyDef::punishments),
            Codec.DOUBLE.optionalFieldOf("morality_per_day", 0.0).forGetter(PolicyDef::moralityPerDay),
            MarketRules.CODEC.optionalFieldOf("market").forGetter(PolicyDef::market))
            .apply(i, PolicyDef::new));

    public static List<String> knownModifiers() {
        return List.of("work_speed", "food_use", "rest_decay", "recreation", "social", "safety", "immigration",
                "skill_gain", "beauty", "farm_yield", "research_speed", "cohesion", "crime", "acclimation");
    }
}
