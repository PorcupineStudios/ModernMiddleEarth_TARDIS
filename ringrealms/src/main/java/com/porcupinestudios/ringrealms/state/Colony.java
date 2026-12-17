package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** One colony: its Town Hall, people, rooms, work sites, stores, policies and rule programs. */
public final class Colony {
    /** Fixed at founding. */
    public record Charter(UUID id, UUID owner, ResourceKey<Level> dimension, BlockPos hall, long founded) {
        static final MapCodec<Charter> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Charter::id),
                UUIDUtil.CODEC.fieldOf("owner").forGetter(Charter::owner),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Charter::dimension),
                BlockPos.CODEC.fieldOf("hall").forGetter(Charter::hall),
                Codec.LONG.fieldOf("founded").forGetter(Charter::founded))
                .apply(i, Charter::new));
    }

    /** Rule state: programs, and what they set. */
    public record Rules(List<RuleProgram> programs, Map<ResourceLocation, Integer> quotas,
            Map<ResourceLocation, Integer> targets, Map<String, Double> vars) {
        static final MapCodec<Rules> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RuleProgram.CODEC.listOf().optionalFieldOf("programs", List.of()).forGetter(Rules::programs),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("quotas", Map.of())
                        .forGetter(Rules::quotas),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("targets", Map.of())
                        .forGetter(Rules::targets),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("vars", Map.of())
                        .forGetter(Rules::vars))
                .apply(i, Rules::new));
    }

    public static final Codec<Colony> CODEC = RecordCodecBuilder.create(i -> i.group(
            Charter.CODEC.forGetter(c -> c.charter),
            Codec.STRING.fieldOf("name").forGetter(c -> c.name),
            Codec.INT.optionalFieldOf("level", 1).forGetter(c -> c.level),
            Colonist.CODEC.listOf().optionalFieldOf("colonists", List.of()).forGetter(c -> c.colonists),
            Room.CODEC.listOf().optionalFieldOf("rooms", List.of()).forGetter(c -> c.rooms),
            Site.CODEC.listOf().optionalFieldOf("sites", List.of()).forGetter(c -> c.sites),
            Stock.CODEC.optionalFieldOf("stock", new Stock()).forGetter(c -> c.stock),
            ResourceLocation.CODEC.listOf().optionalFieldOf("policies", List.of()).forGetter(c -> c.policies),
            Rules.CODEC.forGetter(c -> new Rules(c.programs, c.quotas, c.targets, c.vars)),
            BuildOrder.CODEC.listOf().optionalFieldOf("builds", List.of()).forGetter(c -> c.builds),
            Codec.LONG.optionalFieldOf("last_step", 0L).forGetter(c -> c.lastStep),
            Codec.LONG.optionalFieldOf("last_seen", -1L).forGetter(c -> c.lastSeen),
            Codec.LONG.optionalFieldOf("next_immigrant", 0L).forGetter(c -> c.nextImmigrant),
            Codec.INT.optionalFieldOf("steps", 0).forGetter(c -> c.steps),
            Codec.INT.optionalFieldOf("next_place_id", 1).forGetter(c -> c.nextPlaceId),
            Progress.CODEC.forGetter(c -> new Progress(c.research, c.machines,
                    c.controls.values().stream().filter(pc -> !pc.isDefault()).toList(), c.justice, c.depots,
                    c.caravans, c.planned.entrySet().stream().map(e -> new Planned(e.getKey(), e.getValue()))
                            .toList(), c.journal, c.applicants)))
            .apply(i, Colony::new));

    /** Research and machines (phase 2), a group of its own (codecs hold at most 16 fields). */
    public record Progress(ResearchState research, List<MachinePost> machines, List<PlaceControl> controls,
            JusticeState justice, Depots depots, List<Caravan> caravans, List<Planned> planned, Journal journal,
            List<Applicant> applicants) {
        static final MapCodec<Progress> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResearchState.CODEC.optionalFieldOf("research").forGetter(p -> java.util.Optional.of(p.research)),
                MachinePost.CODEC.listOf().optionalFieldOf("machines", List.of()).forGetter(Progress::machines),
                PlaceControl.CODEC.listOf().optionalFieldOf("place_controls", List.of()).forGetter(Progress::controls),
                JusticeState.CODEC.optionalFieldOf("justice").forGetter(p -> java.util.Optional.of(p.justice)),
                Depots.CODEC.optionalFieldOf("depots").forGetter(p -> java.util.Optional.of(p.depots)),
                Caravan.CODEC.listOf().optionalFieldOf("caravans", List.of()).forGetter(Progress::caravans),
                Planned.CODEC.listOf().optionalFieldOf("planned", List.of()).forGetter(Progress::planned),
                Journal.CODEC.optionalFieldOf("journal").forGetter(p -> java.util.Optional.of(p.journal)),
                Applicant.CODEC.listOf().optionalFieldOf("applicants", List.of()).forGetter(Progress::applicants))
                .apply(i, (r, m, pc, j, d, cv, pl, jn, ap) -> new Progress(r.orElseGet(ResearchState::new), m, pc,
                        j.orElseGet(JusticeState::new), d.orElseGet(Depots::new), cv, pl,
                        jn.orElseGet(Journal::new), ap)));
    }

    /**
     * A newcomer waiting at the Hall to be let in ({@code sim/ColonySim} immigration): not one of the colony's people
     * yet. They join by themselves at {@code joinAt} if there is a bed, unless the owner turns them away first.
     */
    public record Applicant(Colonist colonist, long arrived, long joinAt) {
        static final Codec<Applicant> CODEC = RecordCodecBuilder.create(i -> i.group(
                Colonist.CODEC.fieldOf("colonist").forGetter(Applicant::colonist),
                Codec.LONG.fieldOf("arrived").forGetter(Applicant::arrived),
                Codec.LONG.fieldOf("join_at").forGetter(Applicant::joinAt))
                .apply(i, Applicant::new));
    }

    /** A plaque hung with a planned type that isn't met yet: it registers itself once it is ({@code sim/Planning}). */
    public record Planned(BlockPos plaque, String type) {
        static final Codec<Planned> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("plaque").forGetter(Planned::plaque),
                Codec.STRING.fieldOf("type").forGetter(Planned::type))
                .apply(i, Planned::new));
    }

    public final Charter charter;
    public String name;
    public int level;
    public final List<Colonist> colonists;
    public final List<Room> rooms;
    public final List<Site> sites;
    public final Stock stock;
    public final List<ResourceLocation> policies;
    public final List<RuleProgram> programs;
    public final Map<ResourceLocation, Integer> quotas;
    public final Map<ResourceLocation, Integer> targets;
    public final Map<String, Double> vars;
    public final List<BuildOrder> builds;
    /** Game time of the last simulation step. */
    public long lastStep;
    /** Game time a player last saw the colony; -1 = never (or not since founding). */
    public long lastSeen;
    public long nextImmigrant;
    /** Steps run so far (rooms and sites are measured again every few). */
    public int steps;
    public int nextPlaceId;
    public final ResearchState research;
    public final List<MachinePost> machines;
    public final JusticeState justice;
    /** Workplaces' depots and couriers' trips ({@code sim/Logistics}). */
    public final Depots depots;
    /** Caravan prefabs ({@code sim/Caravans}). */
    public final List<Caravan> caravans;
    /** What happened lately, for the player ({@code sim/Journal}). */
    public final Journal journal;
    /** Newcomers waiting at the Hall, oldest first ({@link Applicant}). */
    public final List<Applicant> applicants;
    /** Plaques hung with a planned type not yet met, by plaque: each registers itself once it fits. */
    public final Map<BlockPos, String> planned = new java.util.LinkedHashMap<>();
    /** What the player set on each building's plaque, by place id. */
    public final Map<Integer, PlaceControl> controls = new HashMap<>();
    /** Not saved: whether a player sees the colony right now. */
    public transient boolean seen;
    /** Not saved: the biome at the Town Hall, found once ({@code sim/Regions}); tests may set it. */
    public transient net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome;

    private Colony(Charter charter, String name, int level, List<Colonist> colonists, List<Room> rooms,
            List<Site> sites, Stock stock, List<ResourceLocation> policies, Rules rules, List<BuildOrder> builds,
            long lastStep, long lastSeen, long nextImmigrant, int steps, int nextPlaceId, Progress progress) {
        this.charter = charter;
        this.name = name;
        this.level = level;
        this.colonists = new ArrayList<>(colonists);
        this.rooms = new ArrayList<>(rooms);
        this.sites = new ArrayList<>(sites);
        this.stock = stock;
        this.policies = new ArrayList<>(policies);
        this.programs = new ArrayList<>(rules.programs());
        this.quotas = new HashMap<>(rules.quotas());
        this.targets = new HashMap<>(rules.targets());
        this.vars = new HashMap<>(rules.vars());
        this.builds = new ArrayList<>(builds);
        this.lastStep = lastStep;
        this.lastSeen = lastSeen;
        this.nextImmigrant = nextImmigrant;
        this.steps = steps;
        this.nextPlaceId = nextPlaceId;
        this.research = progress.research();
        this.machines = new ArrayList<>(progress.machines());
        progress.controls().forEach(pc -> controls.put(pc.id, pc));
        this.justice = progress.justice();
        this.depots = progress.depots();
        this.caravans = new ArrayList<>(progress.caravans());
        this.journal = progress.journal();
        this.applicants = new ArrayList<>(progress.applicants());
        progress.planned().forEach(p -> planned.put(p.plaque(), p.type()));
    }

    public Colony(Charter charter, String name) {
        this(charter, name, 1, List.of(), List.of(), List.of(), new Stock(), List.of(),
                new Rules(List.of(), Map.of(), Map.of(), Map.of()), List.of(), charter.founded(), -1,
                charter.founded(), 0, 1, new Progress(new ResearchState(), List.of(), List.of(), new JusticeState(), new Depots(),
                List.of(), List.of(), new Journal(), List.of()));
    }

    public UUID id() {
        return charter.id();
    }

    public BlockPos hall() {
        return charter.hall();
    }

    public List<Colonist> living() {
        return colonists.stream().filter(c -> c.alive).toList();
    }

    public Optional<Colonist> colonist(UUID id) {
        return colonists.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public Optional<Room> room(int id) {
        return rooms.stream().filter(r -> r.id() == id).findFirst();
    }

    /** The player's settings for a place (a shared default when none were made; change only via {@link #edit}). */
    public PlaceControl control(int placeId) {
        PlaceControl pc = controls.get(placeId);
        return pc == null ? new PlaceControl(placeId) : pc;
    }

    public PlaceControl edit(int placeId) {
        return controls.computeIfAbsent(placeId, PlaceControl::new);
    }

    /** Rooms in use (not closed on their plaque, not broken). */
    public List<Room> openRooms() {
        return rooms.stream().filter(r -> control(r.id()).usable()).toList();
    }

    /** Sites in use (not closed on their plaque, not broken). */
    public List<Site> openSites() {
        return sites.stream().filter(s -> control(s.id).usable()).toList();
    }

    public int newPlaceId() {
        return nextPlaceId++;
    }
}
