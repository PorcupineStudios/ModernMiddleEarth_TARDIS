package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A work site type ({@code ringrealms/site/<id>.json}): a fenced area outside (a farm, orchard, forestry, ranch),
 * found by a fill over fences that ignores height and only looks at the floor. The best fitting type wins.
 *
 * @param name shown name
 * @param minArea fewest cells
 * @param maxArea most cells (the fill stops beyond, and the area doesn't count as fenced)
 * @param requires blocks on (or one above) the floor, and how many
 * @param rank its place in its tab (higher first)
 * @param cycleDays for farms: days a crop takes to ripen when unseen (seen crops grow by the game's own ticks)
 * @param yields per worked cell and cycle: items gathered (a farm reads its crop from the cells instead when
 *               {@code crop_from_cells} is set)
 * @param cropFromCells farms: yields come from the crops growing in the cells
 * @param category, description, icon, policies, minLevel as for rooms ({@link RoomTypeDef})
 * @param dig a quarry: its ground is dug for real ({@code sim/Quarry}) instead of yielding by the numbers
 * @param real how the site is worked for real (all its fields sit at the top level of the JSON): {@code dig} a
 *             quarry ({@code sim/Quarry}), {@code herd} a pasture's animals ({@code sim/Herds}), {@code fish} a
 *             fishery's water and {@code hive} an apiary's hives ({@code sim/Gather})
 * @param yieldPerk the colony modifier its yields are multiplied by (research perks and policies), {@code farm_yield}
 *                  unless set
 */
public record SiteTypeDef(String name, int minArea, int maxArea, List<RoomTypeDef.Requirement> requires, int rank,
        double cycleDays, List<Yield> yields, boolean cropFromCells, ResourceLocation category, String description,
        Optional<ResourceLocation> icon, List<ResourceLocation> policies, int minLevel, String yieldPerk,
        Real real) {
    public static final Codec<SiteTypeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(SiteTypeDef::name),
            Codec.INT.optionalFieldOf("min_area", 9).forGetter(SiteTypeDef::minArea),
            Codec.INT.optionalFieldOf("max_area", 1024).forGetter(SiteTypeDef::maxArea),
            RoomTypeDef.Requirement.CODEC.listOf().optionalFieldOf("requires", List.of())
                    .forGetter(SiteTypeDef::requires),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(SiteTypeDef::rank),
            Codec.DOUBLE.optionalFieldOf("cycle_days", 1.0).forGetter(SiteTypeDef::cycleDays),
            Yield.CODEC.listOf().optionalFieldOf("yields", List.of()).forGetter(SiteTypeDef::yields),
            Codec.BOOL.optionalFieldOf("crop_from_cells", false).forGetter(SiteTypeDef::cropFromCells),
            ResourceLocation.CODEC.optionalFieldOf("category", RoomTypeDef.WORK).forGetter(SiteTypeDef::category),
            Codec.STRING.optionalFieldOf("description", "").forGetter(SiteTypeDef::description),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(SiteTypeDef::icon),
            ResourceLocation.CODEC.listOf().optionalFieldOf("policies", List.of()).forGetter(SiteTypeDef::policies),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(SiteTypeDef::minLevel),
            Codec.STRING.optionalFieldOf("yield_perk", "farm_yield").forGetter(SiteTypeDef::yieldPerk),
            Real.MAP.forGetter(SiteTypeDef::real))
            .apply(i, SiteTypeDef::new));

    public Optional<Dig> dig() {
        return real.dig();
    }

    public Optional<Herd> herd() {
        return real.herd();
    }

    public Optional<Fish> fish() {
        return real.fish();
    }

    public Optional<Hive> hive() {
        return real.hive();
    }

    public Optional<Bridge> bridge() {
        return real.bridge();
    }

    /**
     * The ways a site is worked for real, and what else makes a site unlike a fenced field; read from the site's own
     * JSON object (a codec group holds 16 fields).
     */
    public record Real(Optional<Dig> dig, Optional<Herd> herd, Optional<Fish> fish, Optional<Hive> hive,
            Optional<Bridge> bridge) {
        public static final com.mojang.serialization.MapCodec<Real> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                Dig.CODEC.optionalFieldOf("dig").forGetter(Real::dig),
                Herd.CODEC.optionalFieldOf("herd").forGetter(Real::herd),
                Fish.CODEC.optionalFieldOf("fish").forGetter(Real::fish),
                Hive.CODEC.optionalFieldOf("hive").forGetter(Real::hive),
                Bridge.CODEC.optionalFieldOf("bridge").forGetter(Real::bridge))
                .apply(i, Real::new));
    }

    /**
     * A bridge ({@code world/BridgeScan}): not a fenced field but a deck of solid blocks over water joining land to
     * land; caravans' routes cross water on it. {@code min_area}/{@code max_area} count the deck's cells over water.
     *
     * @param maxClearance most blocks between the deck and the water under it
     */
    public record Bridge(int maxClearance) {
        public static final Codec<Bridge> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("max_clearance", 12).forGetter(Bridge::maxClearance))
                .apply(i, Bridge::new));
    }

    /**
     * A fishery: fishers catch from the site's water with the job's tool, each catch a roll of {@code loot_table}.
     *
     * @param lootTable what a catch is rolled from (vanilla fishing by default; treasure needs a real hook, so none)
     * @param catchesPerDay catches a fisher at speed 1 makes a day when nobody is watching
     * @param biteChance chance a body's cast brings something up
     * @param minWater water blocks the site must still hold for anything to bite
     */
    public record Fish(ResourceLocation lootTable, double catchesPerDay, double biteChance, int minWater) {
        public static final Codec<Fish> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("loot_table",
                        ResourceLocation.withDefaultNamespace("gameplay/fishing")).forGetter(Fish::lootTable),
                Codec.DOUBLE.optionalFieldOf("catches_per_day", 12.0).forGetter(Fish::catchesPerDay),
                Codec.DOUBLE.optionalFieldOf("bite_chance", 0.25).forGetter(Fish::biteChance),
                Codec.INT.optionalFieldOf("min_water", 9).forGetter(Fish::minWater))
                .apply(i, Fish::new));
    }

    /**
     * An apiary: beekeepers take from hives the bees have filled (honey level 5) and the hive starts again.
     *
     * @param gives what one full hive gives (vanilla shears give 3 honeycomb)
     * @param harvestsPerDay full hives a beekeeper at speed 1 empties a day when nobody is watching
     */
    public record Hive(java.util.Map<ResourceLocation, Integer> gives, double harvestsPerDay) {
        public static final Codec<Hive> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("gives",
                        java.util.Map.of(ResourceLocation.withDefaultNamespace("honeycomb"), 3)).forGetter(Hive::gives),
                Codec.DOUBLE.optionalFieldOf("harvests_per_day", 24.0).forGetter(Hive::harvestsPerDay))
                .apply(i, Hive::new));
    }

    /**
     * @param keep adults of each kind the butchers leave
     * @param breedUpTo herders breed a kind while it has fewer than this (babies count)
     * @param tendPerDay shearings, milkings and breedings a herder at speed 1 does a day when nobody is watching
     * @param slaughterPerDay animals a butcher at speed 1 slaughters a day when nobody is watching
     * @param collect what is gathered from living animals with a container (milk): by entity type
     */
    public record Herd(int keep, int breedUpTo, double tendPerDay, double slaughterPerDay, List<Collect> collect) {
        public static final Codec<Herd> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("keep", 4).forGetter(Herd::keep),
                Codec.INT.optionalFieldOf("breed_up_to", 12).forGetter(Herd::breedUpTo),
                Codec.DOUBLE.optionalFieldOf("tend_per_day", 24.0).forGetter(Herd::tendPerDay),
                Codec.DOUBLE.optionalFieldOf("slaughter_per_day", 6.0).forGetter(Herd::slaughterPerDay),
                Collect.CODEC.listOf().optionalFieldOf("collect", List.of()).forGetter(Herd::collect))
                .apply(i, Herd::new));
    }

    /** An animal gathered from: it takes {@code takes} from the stores and gives {@code gives}, once in {@code every_days}. */
    public record Collect(ResourceLocation entity, ResourceLocation takes, ResourceLocation gives, double everyDays) {
        public static final Codec<Collect> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("entity").forGetter(Collect::entity),
                ResourceLocation.CODEC.fieldOf("takes").forGetter(Collect::takes),
                ResourceLocation.CODEC.fieldOf("gives").forGetter(Collect::gives),
                Codec.DOUBLE.optionalFieldOf("every_days", 1.0).forGetter(Collect::everyDays))
                .apply(i, Collect::new));
    }

    /**
     * @param maxDepth layers dug below the floor
     * @param blocksPerDay blocks a worker at speed 1 digs a day when nobody is watching (owed work)
     * @param maxPerStep most owed blocks dug in one step (so a long absence doesn't stall the server)
     */
    public record Dig(int maxDepth, double blocksPerDay, int maxPerStep) {
        public static final Codec<Dig> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("max_depth", 24).forGetter(Dig::maxDepth),
                Codec.DOUBLE.optionalFieldOf("blocks_per_day", 48.0).forGetter(Dig::blocksPerDay),
                Codec.INT.optionalFieldOf("max_per_step", 256).forGetter(Dig::maxPerStep))
                .apply(i, Dig::new));
    }

    public record Yield(net.minecraft.resources.ResourceLocation item, double perCell) {
        public static final Codec<Yield> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceLocation.CODEC.fieldOf("item").forGetter(Yield::item),
                Codec.DOUBLE.fieldOf("per_cell").forGetter(Yield::perCell))
                .apply(i, Yield::new));
    }
}
