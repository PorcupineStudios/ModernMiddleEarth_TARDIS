package com.porcupinestudios.tardisrb.creature.teselecta;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Every number of the Teselecta: {@code data/<ns>/tardis/teselecta/tuning.json}, merged across mods. */
public record TeselectaTuning(Hull hull, Power power, Shape shape, Weapons weapons, Inside inside, Law law,
        Crewing crew, Working controls) {

    /** @param rebootAt the share of its health a shut-down machine needs before it starts again */
    public record Hull(double health, double armor, double speed, double sprint, double damage, double offlineHealth,
            double rebootAt, double glitchBelow, Map<ResourceLocation, Double> repair) {
        static final Codec<Hull> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("health", 120.0).forGetter(Hull::health),
                Codec.DOUBLE.optionalFieldOf("armor", 12.0).forGetter(Hull::armor),
                Codec.DOUBLE.optionalFieldOf("speed", 0.26).forGetter(Hull::speed),
                Codec.DOUBLE.optionalFieldOf("sprint", 1.5).forGetter(Hull::sprint),
                Codec.DOUBLE.optionalFieldOf("damage", 9.0).forGetter(Hull::damage),
                Codec.DOUBLE.optionalFieldOf("offline_health", 40.0).forGetter(Hull::offlineHealth),
                Codec.DOUBLE.optionalFieldOf("reboot_at", 0.6).forGetter(Hull::rebootAt),
                Codec.DOUBLE.optionalFieldOf("glitch_below", 0.4).forGetter(Hull::glitchBelow),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("repair", Map.of())
                        .forGetter(Hull::repair))
                .apply(i, Hull::new));
    }

    /** Power, in units; drains are for each use, or each tick for the beam and walking. */
    public record Power(int max, int rebootAt, double daylight, double reactor, double piloted, int shift, int scan,
            double beam, int miniaturise, Map<ResourceLocation, Integer> fuel) {
        static final Codec<Power> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("max", 10000).forGetter(Power::max),
                Codec.INT.optionalFieldOf("reboot_at", 1500).forGetter(Power::rebootAt),
                Codec.DOUBLE.optionalFieldOf("daylight", 1.0).forGetter(Power::daylight),
                Codec.DOUBLE.optionalFieldOf("reactor", 0.5).forGetter(Power::reactor),
                Codec.DOUBLE.optionalFieldOf("piloted", 0.25).forGetter(Power::piloted),
                Codec.INT.optionalFieldOf("shift", 250).forGetter(Power::shift),
                Codec.INT.optionalFieldOf("scan", 60).forGetter(Power::scan),
                Codec.DOUBLE.optionalFieldOf("beam", 12.0).forGetter(Power::beam),
                Codec.INT.optionalFieldOf("miniaturise", 1200).forGetter(Power::miniaturise),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("fuel", Map.of())
                        .forGetter(Power::fuel))
                .apply(i, Power::new));
    }

    /** What it can turn into and how fast it learns a shape. */
    public record Shape(double maxWidth, double maxHeight, double minHeight, int memory, int scanTicks,
            double scanRange, int shiftTicks, double tell) {
        static final Codec<Shape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("max_width", 1.5).forGetter(Shape::maxWidth),
                Codec.DOUBLE.optionalFieldOf("max_height", 3.0).forGetter(Shape::maxHeight),
                Codec.DOUBLE.optionalFieldOf("min_height", 0.5).forGetter(Shape::minHeight),
                Codec.INT.optionalFieldOf("memory", 40).forGetter(Shape::memory),
                Codec.INT.optionalFieldOf("scan_ticks", 30).forGetter(Shape::scanTicks),
                Codec.DOUBLE.optionalFieldOf("scan_range", 24.0).forGetter(Shape::scanRange),
                Codec.INT.optionalFieldOf("shift_ticks", 40).forGetter(Shape::shiftTicks),
                Codec.DOUBLE.optionalFieldOf("tell", 0.0015).forGetter(Shape::tell))
                .apply(i, Shape::new));
    }

    public record Weapons(double beamRange, double beamDamage, int beamEvery, double shrinkRange, int shrinkTicks,
            double shrinkTo, double maxVictimSize) {
        static final Codec<Weapons> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("beam_range", 14.0).forGetter(Weapons::beamRange),
                Codec.DOUBLE.optionalFieldOf("beam_damage", 3.0).forGetter(Weapons::beamDamage),
                Codec.INT.optionalFieldOf("beam_every", 10).forGetter(Weapons::beamEvery),
                Codec.DOUBLE.optionalFieldOf("shrink_range", 10.0).forGetter(Weapons::shrinkRange),
                Codec.INT.optionalFieldOf("shrink_ticks", 30).forGetter(Weapons::shrinkTicks),
                Codec.DOUBLE.optionalFieldOf("shrink_to", 0.0625).forGetter(Weapons::shrinkTo),
                Codec.DOUBLE.optionalFieldOf("max_victim_size", 3.5).forGetter(Weapons::maxVictimSize))
                .apply(i, Weapons::new));
    }

    /**
     * The interior: where things are in its structure (from the structure's corner), who guards it, and how many ticks
     * the ride in and out takes.
     */
    public record Inside(ResourceLocation structure, int spacing, int floorY, BlockPos receiver, BlockPos helm,
            List<BlockPos> docks, int antibodies, int antibodyEvery, int warningTicks,
            double antibodyDamage, Eyes eyes, int beamIn, int beamOut) {
        static final Codec<Inside> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("structure", TardisRB.id("teselecta/interior"))
                        .forGetter(Inside::structure),
                Codec.INT.optionalFieldOf("spacing", 256).forGetter(Inside::spacing),
                Codec.INT.optionalFieldOf("floor_y", 64).forGetter(Inside::floorY),
                BlockPos.CODEC.optionalFieldOf("receiver", new BlockPos(10, 1, 31)).forGetter(Inside::receiver),
                BlockPos.CODEC.optionalFieldOf("helm", new BlockPos(10, 2, 10)).forGetter(Inside::helm),
                BlockPos.CODEC.listOf().optionalFieldOf("docks", List.of()).forGetter(Inside::docks),
                Codec.INT.optionalFieldOf("antibodies", 3).forGetter(Inside::antibodies),
                Codec.INT.optionalFieldOf("antibody_every", 300).forGetter(Inside::antibodyEvery),
                Codec.INT.optionalFieldOf("warning_ticks", 200).forGetter(Inside::warningTicks),
                Codec.DOUBLE.optionalFieldOf("antibody_damage", 3.0).forGetter(Inside::antibodyDamage),
                Eyes.CODEC.optionalFieldOf("eyes", Eyes.DEFAULT).forGetter(Inside::eyes),
                Codec.INT.optionalFieldOf("beam_in", 60).forGetter(Inside::beamIn),
                Codec.INT.optionalFieldOf("beam_out", 40).forGetter(Inside::beamOut))
                .apply(i, Inside::new));
    }

    /**
     * The bridge windows.
     *
     * @param windows the middle of each window, from the structure's corner
     * @param scale how big a step in the bridge is in the world outside
     * @param tilt degrees the view is tipped down, since the bridge looks up at its windows from the floor
     */
    public record Eyes(List<List<Double>> windows, double width, double height, double scale, double tilt) {
        static final Eyes DEFAULT = new Eyes(List.of(), 6, 4, 0.0625, 0);
        static final Codec<Eyes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.listOf().listOf().optionalFieldOf("windows", List.of()).forGetter(Eyes::windows),
                Codec.DOUBLE.optionalFieldOf("width", 6.0).forGetter(Eyes::width),
                Codec.DOUBLE.optionalFieldOf("height", 4.0).forGetter(Eyes::height),
                Codec.DOUBLE.optionalFieldOf("scale", 0.0625).forGetter(Eyes::scale),
                Codec.DOUBLE.optionalFieldOf("tilt", 0.0).forGetter(Eyes::tilt))
                .apply(i, Eyes::new));
    }

    /**
     * The officers and what they are there for.
     *
     * @param breakEvery how long an officer's round of work and rest is; the last {@code breakTicks} of it are rest
     * @param noticeRange how far off an officer facing the right way sees a theft or sabotage
     * @param sabotage the share of full power one go at the reactor lets out
     * @param skillBonus how much more each level of a post's skill makes of what it gives
     * @param hireRange how near their ship an owner can hire somebody, who is then beamed aboard
     */
    public record Crewing(List<Post> posts, int breakEvery, int breakTicks, double noticeRange, double sabotage,
            double skillBonus, double hireRange) {
        static final Codec<Crewing> CODEC = RecordCodecBuilder.create(i -> i.group(
                Post.CODEC.listOf().optionalFieldOf("posts", List.of()).forGetter(Crewing::posts),
                Codec.INT.optionalFieldOf("break_every", 1800).forGetter(Crewing::breakEvery),
                Codec.INT.optionalFieldOf("break_ticks", 500).forGetter(Crewing::breakTicks),
                Codec.DOUBLE.optionalFieldOf("notice_range", 9.0).forGetter(Crewing::noticeRange),
                Codec.DOUBLE.optionalFieldOf("sabotage", 0.25).forGetter(Crewing::sabotage),
                Codec.DOUBLE.optionalFieldOf("skill_bonus", 0.05).forGetter(Crewing::skillBonus),
                Codec.DOUBLE.optionalFieldOf("hire_range", 24.0).forGetter(Crewing::hireRange))
                .apply(i, Crewing::new));

        /** The post called {@code id}, or null. */
        @javax.annotation.Nullable
        public Post post(String id) {
            for (Post p : posts) {
                if (p.id.equals(id)) {
                    return p;
                }
            }
            return null;
        }
    }

    /**
     * A place in the crew.
     *
     * @param at where its officer stands, from the structure's corner; {@code desk} is what they work at
     * @param hired whether a player's own ship can have one
     * @param skill the colonist's skill that makes them better at it, or empty
     * @param gives what having one does ({@link Post#POWER} and the rest), adding up over the crew
     */
    public record Post(String id, BlockPos at, BlockPos desk, boolean hired, String skill,
            Map<String, Double> gives) {
        /** Power a tick. */
        public static final String POWER = "power";
        /** Health mended a second. */
        public static final String MEND = "mend";
        /** Shares taken off what these cost, or take. */
        public static final String SHIFT = "shift_saving";
        public static final String BEAM = "beam_saving";
        public static final String SCAN = "scan_saving";
        /** Works that part of the body, so the captain needn't be at its panel. */
        public static final String LEGS = "legs";
        public static final String NECK = "neck";
        public static final String HANDS = "hands";
        /** Antibodies more than the ship's own. */
        public static final String ANTIBODIES = "antibodies";
        static final Codec<Post> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Post::id),
                BlockPos.CODEC.fieldOf("at").forGetter(Post::at),
                BlockPos.CODEC.fieldOf("desk").forGetter(Post::desk),
                Codec.BOOL.optionalFieldOf("hired", true).forGetter(Post::hired),
                Codec.STRING.optionalFieldOf("skill", "").forGetter(Post::skill),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("gives", Map.of())
                        .forGetter(Post::gives)).apply(i, Post::new));

        public net.minecraft.network.chat.Component title() {
            return net.minecraft.network.chat.Component.translatable("teselecta.post." + id);
        }
    }

    /**
     * Working the machine from its bridge.
     *
     * @param panels each panel's buttons ({@link Controls.Act}), in rows from the far side to the near
     * @param strideTicks how long one press of a walking button lasts
     * @param turnStep degrees one press turns the feet; {@code lookStep}, the head
     * @param turnRate the most degrees a tick
     * @param gather how far round it the gathering button reaches
     */
    public record Working(java.util.Map<String, List<List<String>>> panels, int strideTicks, double turnStep,
            double lookStep, double turnRate, double reach, double gather, int beamTicks, int orderPower) {
        static final Codec<Working> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf().listOf()).optionalFieldOf("panels", Map.of())
                        .forGetter(Working::panels),
                Codec.INT.optionalFieldOf("stride_ticks", 24).forGetter(Working::strideTicks),
                Codec.DOUBLE.optionalFieldOf("turn_step", 15.0).forGetter(Working::turnStep),
                Codec.DOUBLE.optionalFieldOf("look_step", 7.5).forGetter(Working::lookStep),
                Codec.DOUBLE.optionalFieldOf("turn_rate", 5.0).forGetter(Working::turnRate),
                Codec.DOUBLE.optionalFieldOf("reach", 4.5).forGetter(Working::reach),
                Codec.DOUBLE.optionalFieldOf("gather", 2.5).forGetter(Working::gather),
                Codec.INT.optionalFieldOf("beam_ticks", 30).forGetter(Working::beamTicks),
                Codec.INT.optionalFieldOf("order_power", 2).forGetter(Working::orderPower))
                .apply(i, Working::new));
    }

    /** Standing at which things happen, and how a mission goes. */
    public record Law(boolean enabled, int checkTicks, double wantedAt, double arrestChance, double commendedAt,
            double inviteChance, double patrolChance, double forgetPerDay, int watchTicks, int captureAfter,
            int giveUpTicks, double spawnDistance, List<ResourceLocation> shapes) {
        static final Codec<Law> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Law::enabled),
                Codec.INT.optionalFieldOf("check_ticks", 1200).forGetter(Law::checkTicks),
                Codec.DOUBLE.optionalFieldOf("wanted_at", 100.0).forGetter(Law::wantedAt),
                Codec.DOUBLE.optionalFieldOf("arrest_chance", 0.25).forGetter(Law::arrestChance),
                Codec.DOUBLE.optionalFieldOf("commended_at", 150.0).forGetter(Law::commendedAt),
                Codec.DOUBLE.optionalFieldOf("invite_chance", 0.25).forGetter(Law::inviteChance),
                Codec.DOUBLE.optionalFieldOf("patrol_chance", 0.15).forGetter(Law::patrolChance),
                Codec.DOUBLE.optionalFieldOf("forget_per_day", 4.0).forGetter(Law::forgetPerDay),
                Codec.INT.optionalFieldOf("watch_ticks", 900).forGetter(Law::watchTicks),
                Codec.INT.optionalFieldOf("capture_after", 40).forGetter(Law::captureAfter),
                Codec.INT.optionalFieldOf("give_up_ticks", 6000).forGetter(Law::giveUpTicks),
                Codec.DOUBLE.optionalFieldOf("spawn_distance", 32.0).forGetter(Law::spawnDistance),
                ResourceLocation.CODEC.listOf().optionalFieldOf("shapes",
                        List.of(ResourceLocation.withDefaultNamespace("sheep"))).forGetter(Law::shapes))
                .apply(i, Law::new));
    }

    private static final Codec<TeselectaTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Hull.CODEC.fieldOf("hull").forGetter(TeselectaTuning::hull),
            Power.CODEC.fieldOf("power").forGetter(TeselectaTuning::power),
            Shape.CODEC.fieldOf("shape").forGetter(TeselectaTuning::shape),
            Weapons.CODEC.fieldOf("weapons").forGetter(TeselectaTuning::weapons),
            Inside.CODEC.fieldOf("inside").forGetter(TeselectaTuning::inside),
            Law.CODEC.fieldOf("law").forGetter(TeselectaTuning::law),
            Crewing.CODEC.fieldOf("crew").forGetter(TeselectaTuning::crew),
            Working.CODEC.fieldOf("controls").forGetter(TeselectaTuning::controls))
            .apply(i, TeselectaTuning::new));

    public static TeselectaTuning get() {
        return current;
    }

    /** The merged file as it was read, for clients. */
    private static volatile String source = "{}";
    /** After the codecs: static fields are set in the order they are written. */
    private static volatile TeselectaTuning current = parse(new JsonObject());

    static String source() {
        return source;
    }

    static void set(JsonObject json) {
        source = json.toString();
        current = parse(json);
    }

    private static TeselectaTuning parse(JsonObject json) {
        JsonObject whole = json.deepCopy();
        for (String part : List.of("hull", "power", "shape", "weapons", "inside", "law", "crew", "controls")) {
            if (!whole.has(part)) {
                whole.add(part, new JsonObject());
            }
        }
        return CODEC.parse(JsonOps.INSTANCE, whole)
                .resultOrPartial(e -> TardisRB.LOG.error("[teselecta] tuning.json: {}", e))
                .orElseGet(() -> current != null ? current : parse(new JsonObject()));
    }

    private static ResourceLocation id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    /** How much hull one of these mends, 0 when it doesn't. */
    public double repairs(ItemStack stack) {
        return stack.isEmpty() ? 0 : hull.repair.getOrDefault(id(stack), 0.0);
    }

    /** How much power one of these gives, 0 when it isn't fuel. */
    public int fuels(ItemStack stack) {
        return stack.isEmpty() ? 0 : power.fuel.getOrDefault(id(stack), 0);
    }
}
