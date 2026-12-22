package com.porcupinestudios.stormlight.radiant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** The numbers every order shares: {@code data/stormlight_archive/radiant/settings.json}. */
public record RadiantSettings(Bonding bonding, Light light, Blade blade, Plate plate, Squire squire, Deed deed,
        Trials trials) {

    /** @param interest what draws a spren near; {@code after_betrayal} multiplies it for each spren killed */
    public record Bonding(double interest, double afterBetrayal, double lapseStep, double maxStrain, int lapseStanding,
            int idealStanding) {
        static final Bonding DEFAULT = new Bonding(3, 4, 2, 10, -15, 100);
        static final Codec<Bonding> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("interest", DEFAULT.interest).forGetter(Bonding::interest),
                Codec.DOUBLE.optionalFieldOf("after_betrayal", DEFAULT.afterBetrayal).forGetter(Bonding::afterBetrayal),
                Codec.DOUBLE.optionalFieldOf("lapse_step", DEFAULT.lapseStep).forGetter(Bonding::lapseStep),
                Codec.DOUBLE.optionalFieldOf("max_strain", DEFAULT.maxStrain).forGetter(Bonding::maxStrain),
                Codec.INT.optionalFieldOf("lapse_standing", DEFAULT.lapseStanding).forGetter(Bonding::lapseStanding),
                Codec.INT.optionalFieldOf("ideal_standing", DEFAULT.idealStanding).forGetter(Bonding::idealStanding))
                .apply(i, Bonding::new));
    }

    /** @param sphere the Stormlight in one full sphere; the rest are per second while any is held */
    public record Light(float sphere, float intake, float leak, float heal, float healCost, float speed) {
        static final Light DEFAULT = new Light(25, 20, 0.25f, 1, 2, 0.1f);
        static final Codec<Light> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("sphere", DEFAULT.sphere).forGetter(Light::sphere),
                Codec.FLOAT.optionalFieldOf("intake", DEFAULT.intake).forGetter(Light::intake),
                Codec.FLOAT.optionalFieldOf("leak", DEFAULT.leak).forGetter(Light::leak),
                Codec.FLOAT.optionalFieldOf("heal", DEFAULT.heal).forGetter(Light::heal),
                Codec.FLOAT.optionalFieldOf("heal_cost", DEFAULT.healCost).forGetter(Light::healCost),
                Codec.FLOAT.optionalFieldOf("speed", DEFAULT.speed).forGetter(Light::speed)).apply(i, Light::new));
    }

    /** One shape of the Blade: its attack damage and attacks a second (as the tooltip shows them), and added reach. */
    public record Shape(double damage, double speed, double reach) {
        static final Codec<Shape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(Shape::damage),
                Codec.DOUBLE.fieldOf("speed").forGetter(Shape::speed),
                Codec.DOUBLE.optionalFieldOf("reach", 0d).forGetter(Shape::reach)).apply(i, Shape::new));
    }

    /** @param deadTicks how long a dead Blade takes to come: ten heartbeats */
    public record Blade(Map<String, Shape> shapes, Shape dead, int deadTicks) {
        static final Blade DEFAULT = new Blade(Map.of("sword", new Shape(14, 1.6, 0.5), "spear", new Shape(11, 1.8, 1.5),
                "hammer", new Shape(19, 0.8, 0), "shield", new Shape(5, 1.4, 0)), new Shape(12, 1.4, 0.5), 200);
        static final Codec<Blade> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Shape.CODEC).optionalFieldOf("shapes", DEFAULT.shapes).forGetter(Blade::shapes),
                Shape.CODEC.optionalFieldOf("dead", DEFAULT.dead).forGetter(Blade::dead),
                Codec.INT.optionalFieldOf("dead_ticks", DEFAULT.deadTicks).forGetter(Blade::deadTicks))
                .apply(i, Blade::new));

        Shape shape(String name) {
            return shapes.getOrDefault(name, DEFAULT.shapes.getOrDefault(name, dead));
        }
    }

    /**
     * @param strength the damage whole Plate takes before it breaks
     * @param absorb the share of each blow it takes
     * @param regrow the share regrown a second, at {@code regrow_cost} Stormlight
     * @param remake how whole broken Plate must be to be worn again
     */
    public record Plate(float strength, float absorb, float regrow, float regrowCost, float remake, double attack,
            double speed, double jump) {
        static final Plate DEFAULT = new Plate(80, 0.85f, 0.01f, 0.5f, 0.25f, 4, 0.15, 0.12);
        static final Codec<Plate> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("strength", DEFAULT.strength).forGetter(Plate::strength),
                Codec.FLOAT.optionalFieldOf("absorb", DEFAULT.absorb).forGetter(Plate::absorb),
                Codec.FLOAT.optionalFieldOf("regrow", DEFAULT.regrow).forGetter(Plate::regrow),
                Codec.FLOAT.optionalFieldOf("regrow_cost", DEFAULT.regrowCost).forGetter(Plate::regrowCost),
                Codec.FLOAT.optionalFieldOf("remake", DEFAULT.remake).forGetter(Plate::remake),
                Codec.DOUBLE.optionalFieldOf("attack", DEFAULT.attack).forGetter(Plate::attack),
                Codec.DOUBLE.optionalFieldOf("speed", DEFAULT.speed).forGetter(Plate::speed),
                Codec.DOUBLE.optionalFieldOf("jump", DEFAULT.jump).forGetter(Plate::jump)).apply(i, Plate::new));
    }

    /** @param capacity a squire's Stormlight as a share of their Radiant's */
    public record Squire(double range, int max, float capacity) {
        static final Squire DEFAULT = new Squire(64, 4, 0.4f);
        static final Codec<Squire> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Squire::range),
                Codec.INT.optionalFieldOf("max", DEFAULT.max).forGetter(Squire::max),
                Codec.FLOAT.optionalFieldOf("capacity", DEFAULT.capacity).forGetter(Squire::capacity))
                .apply(i, Squire::new));
    }

    /**
     * What counts as each deed ({@link Deeds}). Health is a share of the full; distances in blocks.
     *
     * @param dying hurt this badly, someone is dying; healed past {@code saved}, they are saved
     * @param food how much food (hunger points) must be given up to save them
     * @param safeTicks how long after the last blow a defended person is safe
     * @param standBy near enough to be blamed for not helping, once {@code stand_by_ticks} have passed
     * @param walkHomeTicks how long a deadeye must be walked through Shadesmar, its Blade in hand
     * @param surrender the chance a beaten foe gives up at {@code beaten} health
     */
    public record Deed(float dying, float saved, int food, int safeTicks, double near, double standBy, int standByTicks,
            float beaten, float surrender, int mercyTicks, int listenTicks, int harmBlocks, double homes,
            double walkAway, float losing, int walkHomeTicks) {
        static final Deed DEFAULT = new Deed(0.35f, 0.7f, 8, 200, 24, 16, 100, 0.25f, 0.5f, 600, 300, 8, 16, 32, 0.4f, 12000);
        static final Codec<Deed> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("dying", DEFAULT.dying).forGetter(Deed::dying),
                Codec.FLOAT.optionalFieldOf("saved", DEFAULT.saved).forGetter(Deed::saved),
                Codec.INT.optionalFieldOf("food", DEFAULT.food).forGetter(Deed::food),
                Codec.INT.optionalFieldOf("safe_ticks", DEFAULT.safeTicks).forGetter(Deed::safeTicks),
                Codec.DOUBLE.optionalFieldOf("near", DEFAULT.near).forGetter(Deed::near),
                Codec.DOUBLE.optionalFieldOf("stand_by", DEFAULT.standBy).forGetter(Deed::standBy),
                Codec.INT.optionalFieldOf("stand_by_ticks", DEFAULT.standByTicks).forGetter(Deed::standByTicks),
                Codec.FLOAT.optionalFieldOf("beaten", DEFAULT.beaten).forGetter(Deed::beaten),
                Codec.FLOAT.optionalFieldOf("surrender", DEFAULT.surrender).forGetter(Deed::surrender),
                Codec.INT.optionalFieldOf("mercy_ticks", DEFAULT.mercyTicks).forGetter(Deed::mercyTicks),
                Codec.INT.optionalFieldOf("listen_ticks", DEFAULT.listenTicks).forGetter(Deed::listenTicks),
                Codec.INT.optionalFieldOf("harm_blocks", DEFAULT.harmBlocks).forGetter(Deed::harmBlocks),
                Codec.DOUBLE.optionalFieldOf("homes", DEFAULT.homes).forGetter(Deed::homes),
                Codec.DOUBLE.optionalFieldOf("walk_away", DEFAULT.walkAway).forGetter(Deed::walkAway),
                Codec.FLOAT.optionalFieldOf("losing", DEFAULT.losing).forGetter(Deed::losing),
                Codec.INT.optionalFieldOf("walk_home_ticks", DEFAULT.walkHomeTicks).forGetter(Deed::walkHomeTicks)).apply(i, Deed::new));
    }

    /** How often, how far away and in which dimensions the world sets up trials. */
    public record Trials(int every, int near, int far, List<ResourceLocation> dimensions) {
        static final Trials DEFAULT = new Trials(12000, 24, 48,
                List.of(ResourceLocation.fromNamespaceAndPath("stormlight_archive", "roshar")));
        static final Codec<Trials> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("every", DEFAULT.every).forGetter(Trials::every),
                Codec.INT.optionalFieldOf("near", DEFAULT.near).forGetter(Trials::near),
                Codec.INT.optionalFieldOf("far", DEFAULT.far).forGetter(Trials::far),
                ResourceLocation.CODEC.listOf().optionalFieldOf("dimensions", DEFAULT.dimensions).forGetter(Trials::dimensions))
                .apply(i, Trials::new));
    }

    static final RadiantSettings DEFAULT = new RadiantSettings(Bonding.DEFAULT, Light.DEFAULT, Blade.DEFAULT,
            Plate.DEFAULT, Squire.DEFAULT, Deed.DEFAULT, Trials.DEFAULT);

    static final Codec<RadiantSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Bonding.CODEC.optionalFieldOf("bonding", Bonding.DEFAULT).forGetter(RadiantSettings::bonding),
            Light.CODEC.optionalFieldOf("stormlight", Light.DEFAULT).forGetter(RadiantSettings::light),
            Blade.CODEC.optionalFieldOf("blade", Blade.DEFAULT).forGetter(RadiantSettings::blade),
            Plate.CODEC.optionalFieldOf("plate", Plate.DEFAULT).forGetter(RadiantSettings::plate),
            Squire.CODEC.optionalFieldOf("squires", Squire.DEFAULT).forGetter(RadiantSettings::squire),
            Deed.CODEC.optionalFieldOf("deeds", Deed.DEFAULT).forGetter(RadiantSettings::deed),
            Trials.CODEC.optionalFieldOf("trials", Trials.DEFAULT).forGetter(RadiantSettings::trials))
            .apply(i, RadiantSettings::new));
}
