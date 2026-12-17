package com.porcupinestudios.ringrealms.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * What the colony screen shows, built on the server and sent while the screen is open. {@code journal}: the colony's
 * latest events, newest first ({@code sim/ColonyJournal}, drawn by {@code client/JournalPanel}).
 */
public record ColonyView(Head head, Lists lists, Hub hub, List<JournalLine> journal) {
    public static final Codec<ColonyView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Head.CODEC.fieldOf("head").forGetter(ColonyView::head),
            Lists.CODEC.fieldOf("lists").forGetter(ColonyView::lists),
            Hub.CODEC.optionalFieldOf("hub", Hub.EMPTY).forGetter(ColonyView::hub),
            JournalLine.CODEC.listOf().optionalFieldOf("journal", List.of()).forGetter(ColonyView::journal))
            .apply(i, ColonyView::new));

    /**
     * The colony screen as a hub (plan {@code ring-realms-ux.md}): every building, with rows that link to its plaque,
     * and the first-steps list that ticks itself off.
     */
    public record Hub(List<BuildingRow> buildings, List<Step> steps) {
        static final Hub EMPTY = new Hub(List.of(), List.of());
        static final Codec<Hub> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuildingRow.CODEC.listOf().fieldOf("buildings").forGetter(Hub::buildings),
                Step.CODEC.listOf().fieldOf("steps").forGetter(Hub::steps))
                .apply(i, Hub::new));
    }

    /**
     * A building on the Buildings page.
     *
     * @param state "ok", "closed", "broken" (out of use until mended) or "planned" (waiting to meet its type)
     * @param detail what is wrong and how to mend it, or a summary when all is well
     * @param people who lives or works there, as "name, job" lines
     * @param plaque the plaque's position ({@code BlockPos.asLong}), for "Open" and "Show"
     */
    public record BuildingRow(String name, String type, String state, String detail, List<String> people,
            long plaque) {
        static final Codec<BuildingRow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(BuildingRow::name),
                Codec.STRING.fieldOf("type").forGetter(BuildingRow::type),
                Codec.STRING.fieldOf("state").forGetter(BuildingRow::state),
                Codec.STRING.fieldOf("detail").forGetter(BuildingRow::detail),
                Codec.STRING.listOf().fieldOf("people").forGetter(BuildingRow::people),
                Codec.LONG.fieldOf("plaque").forGetter(BuildingRow::plaque))
                .apply(i, BuildingRow::new));
    }

    /** A line of the first-steps list: what to do, how, and whether it is done. */
    public record Step(String text, String hint, boolean done) {
        static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter(Step::text),
                Codec.STRING.fieldOf("hint").forGetter(Step::hint),
                Codec.BOOL.fieldOf("done").forGetter(Step::done))
                .apply(i, Step::new));
    }

    public record Head(UUID id, String name, int level, String levelName, int population, int beds, double mood,
            double foodDays, int complexity, int complexityCap, int points, String problem, boolean owner) {
        static final Codec<Head> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Head::id),
                Codec.STRING.fieldOf("name").forGetter(Head::name),
                Codec.INT.fieldOf("level").forGetter(Head::level),
                Codec.STRING.fieldOf("level_name").forGetter(Head::levelName),
                Codec.INT.fieldOf("population").forGetter(Head::population),
                Codec.INT.fieldOf("beds").forGetter(Head::beds),
                Codec.DOUBLE.fieldOf("mood").forGetter(Head::mood),
                Codec.DOUBLE.fieldOf("food_days").forGetter(Head::foodDays),
                Codec.INT.fieldOf("complexity").forGetter(Head::complexity),
                Codec.INT.fieldOf("complexity_cap").forGetter(Head::complexityCap),
                Codec.INT.fieldOf("points").forGetter(Head::points),
                Codec.STRING.fieldOf("problem").forGetter(Head::problem),
                Codec.BOOL.fieldOf("owner").forGetter(Head::owner))
                .apply(i, Head::new));
    }

    public record Lists(Map<String, Integer> stock, List<Person> people, List<Policy> policies, String rules,
            Map<String, Integer> blockLevels, List<String> places, List<Job> jobs, List<String> builds,
            List<Project> research, Justice justice, Caravans caravans) {
        static final Codec<Lists> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("stock").forGetter(Lists::stock),
                Person.CODEC.listOf().fieldOf("people").forGetter(Lists::people),
                Policy.CODEC.listOf().fieldOf("policies").forGetter(Lists::policies),
                Codec.STRING.fieldOf("rules").forGetter(Lists::rules),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("block_levels").forGetter(Lists::blockLevels),
                Codec.STRING.listOf().fieldOf("places").forGetter(Lists::places),
                Job.CODEC.listOf().fieldOf("jobs").forGetter(Lists::jobs),
                Codec.STRING.listOf().fieldOf("builds").forGetter(Lists::builds),
                Project.CODEC.listOf().fieldOf("research").forGetter(Lists::research),
                Justice.CODEC.fieldOf("justice").forGetter(Lists::justice),
                Caravans.CODEC.fieldOf("caravans").forGetter(Lists::caravans))
                .apply(i, Lists::new));
    }

    /**
     * The Caravans tab: the prefabs, who may join, where they could go, and pack animals near the Hall.
     *
     * @param destinations other colonies' names, with " (no market)" when they can't trade, and the way there (days and
     *                     share on roads, or why there is none)
     */
    public record Caravans(List<CaravanRow> rows, List<Candidate> candidates, List<String> destinations,
            int packAnimals) {
        static final Codec<Caravans> CODEC = RecordCodecBuilder.create(i -> i.group(
                CaravanRow.CODEC.listOf().fieldOf("rows").forGetter(Caravans::rows),
                Candidate.CODEC.listOf().fieldOf("candidates").forGetter(Caravans::candidates),
                Codec.STRING.listOf().fieldOf("destinations").forGetter(Caravans::destinations),
                Codec.INT.fieldOf("pack_animals").forGetter(Caravans::packAnimals))
                .apply(i, Caravans::new));
    }

    /** One prefab: its members as "name (role)", animals, where it is, last profit and trips, the last report. */
    public record CaravanRow(String name, List<String> members, int animals, String status, double lastProfit,
            int trips, String report) {
        static final Codec<CaravanRow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(CaravanRow::name),
                Codec.STRING.listOf().fieldOf("members").forGetter(CaravanRow::members),
                Codec.INT.fieldOf("animals").forGetter(CaravanRow::animals),
                Codec.STRING.fieldOf("status").forGetter(CaravanRow::status),
                Codec.DOUBLE.fieldOf("last_profit").forGetter(CaravanRow::lastProfit),
                Codec.INT.fieldOf("trips").forGetter(CaravanRow::trips),
                Codec.STRING.fieldOf("report").forGetter(CaravanRow::report))
                .apply(i, CaravanRow::new));
    }

    /** A colonist who could join: {@code caravan} names the one they are in ("" if none). */
    public record Candidate(String id, String name, String job, String caravan) {
        static final Codec<Candidate> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Candidate::id),
                Codec.STRING.fieldOf("name").forGetter(Candidate::name),
                Codec.STRING.fieldOf("job").forGetter(Candidate::job),
                Codec.STRING.fieldOf("caravan").forGetter(Candidate::caravan))
                .apply(i, Candidate::new));
    }

    public record Person(String name, String race, String job, double mood, String state, int starvation,
            double health, int age, Map<String, Double> needs, List<String> thoughts, String skills, String social,
            String id) {
        static final Codec<Person> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Person::name),
                Codec.STRING.fieldOf("race").forGetter(Person::race),
                Codec.STRING.fieldOf("job").forGetter(Person::job),
                Codec.DOUBLE.fieldOf("mood").forGetter(Person::mood),
                Codec.STRING.fieldOf("state").forGetter(Person::state),
                Codec.INT.fieldOf("starvation").forGetter(Person::starvation),
                Codec.DOUBLE.fieldOf("health").forGetter(Person::health),
                Codec.INT.fieldOf("age").forGetter(Person::age),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("needs").forGetter(Person::needs),
                Codec.STRING.listOf().fieldOf("thoughts").forGetter(Person::thoughts),
                Codec.STRING.fieldOf("skills").forGetter(Person::skills),
                Codec.STRING.fieldOf("social").forGetter(Person::social),
                Codec.STRING.optionalFieldOf("id", "").forGetter(Person::id))
                .apply(i, Person::new));
    }

    public record Policy(String id, String name, String description, String category, int complexity, int points,
            int minLevel, boolean active) {
        static final Codec<Policy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Policy::id),
                Codec.STRING.fieldOf("name").forGetter(Policy::name),
                Codec.STRING.fieldOf("description").forGetter(Policy::description),
                Codec.STRING.fieldOf("category").forGetter(Policy::category),
                Codec.INT.fieldOf("complexity").forGetter(Policy::complexity),
                Codec.INT.fieldOf("points").forGetter(Policy::points),
                Codec.INT.fieldOf("min_level").forGetter(Policy::minLevel),
                Codec.BOOL.fieldOf("active").forGetter(Policy::active))
                .apply(i, Policy::new));
    }

    /** A research project as the screen shows it; {@code state} is a {@code Research.State} name. */
    public record Project(String id, String name, String description, String lane, int tier, double cost,
            double progress, String state, String reason) {
        static final Codec<Project> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Project::id),
                Codec.STRING.fieldOf("name").forGetter(Project::name),
                Codec.STRING.fieldOf("description").forGetter(Project::description),
                Codec.STRING.fieldOf("lane").forGetter(Project::lane),
                Codec.INT.fieldOf("tier").forGetter(Project::tier),
                Codec.DOUBLE.fieldOf("cost").forGetter(Project::cost),
                Codec.DOUBLE.fieldOf("progress").forGetter(Project::progress),
                Codec.STRING.fieldOf("state").forGetter(Project::state),
                Codec.STRING.fieldOf("reason").forGetter(Project::reason))
                .apply(i, Project::new));
    }

    /**
     * The Justice tab: how cases are judged, the cases (open first), and who is held (prisoners, labourers, slaves).
     */
    public record Justice(String mode, List<CaseRow> cases, List<Held> held) {
        static final Codec<Justice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("mode").forGetter(Justice::mode),
                CaseRow.CODEC.listOf().fieldOf("cases").forGetter(Justice::cases),
                Held.CODEC.listOf().fieldOf("held").forGetter(Justice::held))
                .apply(i, Justice::new));
    }

    public record CaseRow(int id, String text, boolean open) {
        static final Codec<CaseRow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(CaseRow::id),
                Codec.STRING.fieldOf("text").forGetter(CaseRow::text),
                Codec.BOOL.fieldOf("open").forGetter(CaseRow::open))
                .apply(i, CaseRow::new));
    }

    public record Held(String id, String text) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Held::id),
                Codec.STRING.fieldOf("text").forGetter(Held::text))
                .apply(i, Held::new));
    }

    public record Job(String id, String name, int workers, int wanted) {
        static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Job::id),
                Codec.STRING.fieldOf("name").forGetter(Job::name),
                Codec.INT.fieldOf("workers").forGetter(Job::workers),
                Codec.INT.fieldOf("wanted").forGetter(Job::wanted))
                .apply(i, Job::new));
    }

}
