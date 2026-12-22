package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * How an invasion goes: {@code data/<ns>/tardis/sontaran/campaign.json}, merged over namespaces (so another mod adds its
 * dimension to the list).
 *
 * @param dimensions where scouts land
 * @param firstDay no scouts before this day of the world
 * @param nightlyChance the chance, once a night, that a scout is sent while no campaign runs
 * @param restDays days of peace after a campaign ends, however it ends
 * @param near how close to a player a sphere comes down, blocks
 * @param far and how far
 * @param stages what lands, in order; each comes only if the one before got its report out
 */
public record CampaignPlan(boolean enabled, List<ResourceLocation> dimensions, int firstDay, float nightlyChance,
        int restDays, int near, int far, List<Stage> stages) {

    /**
     * One landing.
     *
     * @param delay ticks between the report before it and this landing
     * @param report ticks its spheres need to get a report out; 0 = the last stage, which sends none
     * @param spheres a list of ranks for each sphere
     * @param beamed squads that teleport in round the first sphere once it is open
     * @param vat soldiers the first sphere's clone vat is good for (0 = it brings none)
     * @param rutans Rutans that come down after the first sphere to fight its crew, and anyone else
     * @param emitter whether the first sphere sets up a cordolaine emitter
     */
    public record Stage(String name, int delay, int report, List<List<ResourceLocation>> spheres,
            List<List<ResourceLocation>> beamed, boolean emitter, int vat, int rutans) {
        static final Codec<Stage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Stage::name), Codec.INT.fieldOf("delay").forGetter(Stage::delay),
                Codec.INT.fieldOf("report").forGetter(Stage::report),
                ResourceLocation.CODEC.listOf().listOf().fieldOf("spheres").forGetter(Stage::spheres),
                ResourceLocation.CODEC.listOf().listOf().optionalFieldOf("beamed", List.of()).forGetter(Stage::beamed),
                Codec.BOOL.optionalFieldOf("emitter", false).forGetter(Stage::emitter),
                Codec.INT.optionalFieldOf("vat", 0).forGetter(Stage::vat),
                Codec.INT.optionalFieldOf("rutans", 0).forGetter(Stage::rutans)).apply(i, Stage::new));
    }

    public static final Codec<CampaignPlan> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("enabled").forGetter(CampaignPlan::enabled),
            ResourceLocation.CODEC.listOf().fieldOf("dimensions").forGetter(CampaignPlan::dimensions),
            Codec.INT.fieldOf("first_day").forGetter(CampaignPlan::firstDay),
            Codec.floatRange(0, 1).fieldOf("nightly_chance").forGetter(CampaignPlan::nightlyChance),
            Codec.INT.fieldOf("rest_days").forGetter(CampaignPlan::restDays),
            Codec.INT.fieldOf("near").forGetter(CampaignPlan::near), Codec.INT.fieldOf("far").forGetter(CampaignPlan::far),
            Stage.CODEC.listOf().fieldOf("stages").forGetter(CampaignPlan::stages)).apply(i, CampaignPlan::new));
}
