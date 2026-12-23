package com.porcupinestudios.ringrealms.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.NeedDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.SubraceDef;
import com.porcupinestudios.ringrealms.def.TraitDef;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Recruit;
import com.porcupinestudios.ringrealms.sim.Schedules;
import com.porcupinestudios.ringrealms.sim.Society;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** What a colonist's screen shows (all but the inventory, which is the menu's slots), built on the server. */
public record ColonistView(Head head, Lists lists) {
    public static final Codec<ColonistView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Head.CODEC.fieldOf("head").forGetter(ColonistView::head),
            Lists.CODEC.fieldOf("lists").forGetter(ColonistView::lists))
            .apply(i, ColonistView::new));
    public static final StreamCodec<FriendlyByteBuf, ColonistView> STREAM_CODEC =
            ByteBufCodecs.fromCodec(CODEC).cast();

    /**
     * @param status free, prisoner, labour or slave
     * @param state ok, sulk, binge, wander, inspired or sick
     * @param activity what their schedule has them doing now (work, eat, sleep, leisure)
     */
    public record Head(String name, String race, int age, String job, String home, String colony, String status,
            String state, String activity, double health, double mood, double morality, double acclimation,
            int starvation, boolean alive) {
        static final Codec<Head> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Head::name),
                Codec.STRING.fieldOf("race").forGetter(Head::race),
                Codec.INT.fieldOf("age").forGetter(Head::age),
                Codec.STRING.fieldOf("job").forGetter(Head::job),
                Codec.STRING.fieldOf("home").forGetter(Head::home),
                Codec.STRING.fieldOf("colony").forGetter(Head::colony),
                Codec.STRING.fieldOf("status").forGetter(Head::status),
                Codec.STRING.fieldOf("state").forGetter(Head::state),
                Codec.STRING.fieldOf("activity").forGetter(Head::activity),
                Codec.DOUBLE.fieldOf("health").forGetter(Head::health),
                Codec.DOUBLE.fieldOf("mood").forGetter(Head::mood),
                Codec.DOUBLE.fieldOf("morality").forGetter(Head::morality),
                Codec.DOUBLE.fieldOf("acclimation").forGetter(Head::acclimation),
                Codec.INT.fieldOf("starvation").forGetter(Head::starvation),
                Codec.BOOL.fieldOf("alive").forGetter(Head::alive))
                .apply(i, Head::new));
    }

    /** A named number: a need (value 0-100, rate a day), a thought (mood), a skill (level, passion) or an opinion. */
    public record Row(String name, double value, double extra) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Row::name),
                Codec.DOUBLE.fieldOf("value").forGetter(Row::value),
                Codec.DOUBLE.optionalFieldOf("extra", 0.0).forGetter(Row::extra))
                .apply(i, Row::new));
    }

    /** A trait and what it does, in words. */
    public record Trait(String name, String effects) {
        static final Codec<Trait> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Trait::name),
                Codec.STRING.fieldOf("effects").forGetter(Trait::effects))
                .apply(i, Trait::new));
    }

    public record Lists(List<Row> needs, List<Row> thoughts, List<Row> skills, Map<String, Integer> stats,
            List<Trait> traits, List<Row> opinions, Map<String, Integer> loot, int skillMax, int statMax) {
        static final Codec<Lists> CODEC = RecordCodecBuilder.create(i -> i.group(
                Row.CODEC.listOf().fieldOf("needs").forGetter(Lists::needs),
                Row.CODEC.listOf().fieldOf("thoughts").forGetter(Lists::thoughts),
                Row.CODEC.listOf().fieldOf("skills").forGetter(Lists::skills),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("stats").forGetter(Lists::stats),
                Trait.CODEC.listOf().fieldOf("traits").forGetter(Lists::traits),
                Row.CODEC.listOf().fieldOf("opinions").forGetter(Lists::opinions),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("loot").forGetter(Lists::loot),
                Codec.INT.fieldOf("skill_max").forGetter(Lists::skillMax),
                Codec.INT.fieldOf("stat_max").forGetter(Lists::statMax))
                .apply(i, Lists::new));
    }

    private static String words(String id) {
        String s = id.replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static ColonistView of(ServerLevel level, Colony colony, Colonist c) {
        long now = level.getServer().overworld().getGameTime();
        String race = Defs.race(c.who.race()).map(RaceDef::name).orElse(c.who.race().toString());
        String sub = c.who.subrace().map(id -> Defs.SUBRACES.entries().get(id)).map(SubraceDef::name).orElse(null);
        String job = c.job == null ? "" : Defs.JOBS.entries().containsKey(c.job)
                ? Defs.JOBS.entries().get(c.job).name() : c.job.toString();
        String home = "";
        for (Room r : colony.rooms) {
            if (r.id() == c.home) {
                home = Places.title(colony, r.id(), r.type(), true);
            }
        }
        String activity = Schedules.activity(c, level.getServer().overworld().getDayTime()).name()
                .toLowerCase(Locale.ROOT);
        Head head = new Head(c.name(), sub == null ? race : sub + " (" + race + ")", (int) c.age(now, ColonySim.DAY),
                job, home, colony.name, c.status, c.shownState(), activity, c.health, c.mood, c.morality, c.acclimation,
                c.starvation, c.alive);

        List<Row> needs = new ArrayList<>();
        c.needs.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            NeedDef d = Defs.NEEDS.entries().get(ResourceLocation.tryParse(e.getKey().contains(":") ? e.getKey()
                    : "ringrealms:" + e.getKey()));
            needs.add(new Row(d == null ? words(e.getKey()) : d.name(), e.getValue().at(now, ColonySim.DAY),
                    e.getValue().rate()));
        });
        List<Row> thoughts = new ArrayList<>();
        for (var t : ColonySim.thoughts(colony, c, now)) {
            thoughts.add(new Row(t.getKey(), t.getValue(), 0));
        }
        List<Row> skills = new ArrayList<>();
        c.skills.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> skills.add(new Row(words(e.getKey()), e.getValue(), c.passion(e.getKey()))));
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (String s : Recruit.STATS) {
            stats.put(words(s), c.stat(s));
        }
        List<Trait> traits = new ArrayList<>();
        for (ResourceLocation t : c.traits) {
            TraitDef d = Defs.TRAITS.entries().get(t);
            if (d == null) {
                traits.add(new Trait(words(t.getPath()), ""));
                continue;
            }
            StringBuilder fx = new StringBuilder();
            d.modifiers().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(m -> fx
                    .append(fx.isEmpty() ? "" : ", ").append(words(m.getKey()).toLowerCase(Locale.ROOT)).append(" x")
                    .append(String.format(Locale.ROOT, "%.2f", m.getValue())));
            if (d.moralityPerDay() != 0) {
                fx.append(fx.isEmpty() ? "" : ", ").append("morality ")
                        .append(String.format(Locale.ROOT, "%+.1f", d.moralityPerDay())).append(" a day");
            }
            traits.add(new Trait(d.name(), fx.toString()));
        }
        // what they think of each of their neighbours' people, strongest feelings first
        List<Row> opinions = new ArrayList<>();
        for (Colonist o : colony.living()) {
            if (o != c) {
                opinions.add(new Row(o.name(), Society.opinion(c, o), 0));
            }
        }
        opinions.sort(Comparator.comparingDouble((Row r) -> -Math.abs(r.value())).thenComparing(Row::name));
        if (opinions.size() > 24) {
            opinions = new ArrayList<>(opinions.subList(0, 24));
        }
        Map<String, Integer> loot = new LinkedHashMap<>();
        c.loot.forEach((k, v) -> loot.put(k.toString(), v));
        return new ColonistView(head, new Lists(needs, thoughts, skills, stats, traits, opinions, loot,
                Defs.settings().work().skillMax(), Defs.settings().work().statMax()));
    }
}
