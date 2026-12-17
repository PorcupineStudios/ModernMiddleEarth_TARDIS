package com.porcupinestudios.tardisrb.core;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.event.DamageEvent;
import com.porcupinestudios.tardisrb.event.MilestoneEvent;
import com.porcupinestudios.tardisrb.event.RepairEvent;
import com.porcupinestudios.tardisrb.event.ResearchEvent;
import com.porcupinestudios.tardisrb.event.RoomEvent;
import com.porcupinestudios.tardisrb.event.StageEvent;
import com.porcupinestudios.tardisrb.progression.Repair;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

/**
 * One TARDIS: who owns it, how far each subsystem is repaired and damaged, its stage, milestones, finished repairs and
 * research, stored charge, and extra data per module. Blocks, screens and commands keep only its id and look it up
 * in {@link TardisManager}. Every change goes through a method here, which fires its event and marks the save dirty.
 */
public final class TardisRecord {
    /** Save format version; {@link TardisManager} migrates older records on load. */
    private static final ResourceLocation KINETIC = ResourceLocation.fromNamespaceAndPath("tardis_rb", "kinetic");
    /** 2 (2026-12-10): the old single {@code charge} store moved into the kinetic energy store. */
    public static final int DATA_VERSION = 2;

    private static final Codec<Set<ResourceLocation>> ID_SET =
            ResourceLocation.CODEC.listOf().xmap(l -> new LinkedHashSet<>(l), s -> List.copyOf(s));

    /** A subsystem's saved state: highest repaired level, and levels lost to damage. */
    public record SubsystemState(int level, int damage) {
        static final Codec<SubsystemState> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("level", 0).forGetter(SubsystemState::level),
                Codec.INT.optionalFieldOf("damage", 0).forGetter(SubsystemState::damage))
                .apply(i, SubsystemState::new));
    }

    /** Research under way: the node and the overworld game time it finishes. */
    public record ResearchJob(ResourceLocation node, long finishAt) {
        static final Codec<ResearchJob> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("node").forGetter(ResearchJob::node),
                Codec.LONG.fieldOf("finish_at").forGetter(ResearchJob::finishAt))
                .apply(i, ResearchJob::new));
    }

    /**
     * A room added along the console room's hallways. {@code slot} counts them (1 is the first). {@code layout} is
     * where it was built; rooms saved before rooms had real sizes (2026-12-10) have none and stand in their old slot.
     */
    public record PlacedRoom(ResourceLocation room, int slot, Optional<Layout> layout, Optional<GridSpot> grid,
            Optional<ResourceLocation> theme) {
        static final Codec<PlacedRoom> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("room").forGetter(PlacedRoom::room),
                Codec.INT.fieldOf("slot").forGetter(PlacedRoom::slot),
                Layout.CODEC.optionalFieldOf("layout").forGetter(PlacedRoom::layout),
                GridSpot.CODEC.optionalFieldOf("grid").forGetter(PlacedRoom::grid),
                // the room theme it was built in (interior/Themes); unset: the base theme (rooms from before themes)
                ResourceLocation.CODEC.optionalFieldOf("theme").forGetter(PlacedRoom::theme))
                .apply(i, PlacedRoom::new));

        public PlacedRoom(ResourceLocation room, int slot) {
            this(room, slot, Optional.empty(), Optional.empty(), Optional.empty());
        }

        public PlacedRoom(ResourceLocation room, int slot, Optional<Layout> layout) {
            this(room, slot, layout, Optional.empty(), Optional.empty());
        }

        public PlacedRoom on(GridSpot spot) {
            return new PlacedRoom(room, slot, Optional.empty(), Optional.of(spot), theme);
        }

        /** This room, built in {@code theme} now. */
        public PlacedRoom in(ResourceLocation theme) {
            return new PlacedRoom(room, slot, layout, grid, Optional.of(theme));
        }
    }

    /**
     * A room on the Architect's grid (docs/plans/tardis-architect.md): the cell of its corner with the lowest x and z,
     * and how many quarter turns clockwise it is turned.
     */
    public record GridSpot(int x, int z, int turns) {
        static final Codec<GridSpot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(GridSpot::x),
                Codec.INT.fieldOf("z").forGetter(GridSpot::z),
                Codec.INT.optionalFieldOf("turns", 0).forGetter(GridSpot::turns))
                .apply(i, GridSpot::new));
    }

    /** A cell of the Architect's grid (a corridor tile). */
    public record Cell(int x, int z) {
        public static final Codec<Cell> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Cell::x),
                Codec.INT.fieldOf("z").forGetter(Cell::z))
                .apply(i, Cell::new));
    }

    /**
     * Where a room stands: on hallway {@code anchor} (an index into the tuning's room anchors), its front wall
     * {@code along} blocks past the hallway's open end, reached by a corridor {@code spur} blocks long (0 when it
     * starts where the room before it ended), and its outer {@code size} (width across the hallway, height, depth
     * along it).
     */
    public record Layout(int anchor, int along, int spur, Vec3i size) {
        static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("anchor").forGetter(Layout::anchor),
                Codec.INT.fieldOf("along").forGetter(Layout::along),
                Codec.INT.optionalFieldOf("spur", 0).forGetter(Layout::spur),
                Vec3i.CODEC.fieldOf("size").forGetter(Layout::size))
                .apply(i, Layout::new));
    }

    /** The first 16 fields (a codec group holds at most 16); {@link #CODEC} adds the rest beside them, flat. */
    private static final MapCodec<TardisRecord> BASE = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.optionalFieldOf("data_version", DATA_VERSION).forGetter(r -> DATA_VERSION),
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(r -> r.id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(r -> r.name),
            UUIDUtil.STRING_CODEC.optionalFieldOf("owner").forGetter(r -> r.owner),
            UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("crew", List.of()).forGetter(r -> r.crew),
            Codec.BOOL.optionalFieldOf("claimed", true).forGetter(r -> r.claimed),
            ResourceLocation.CODEC.optionalFieldOf("stage").forGetter(r -> r.stage),
            ID_SET.optionalFieldOf("milestones", Set.of()).forGetter(r -> r.milestones),
            ID_SET.optionalFieldOf("repairs", Set.of()).forGetter(r -> r.repairs),
            ID_SET.optionalFieldOf("research", Set.of()).forGetter(r -> r.research),
            Codec.unboundedMap(ResourceLocation.CODEC, SubsystemState.CODEC).optionalFieldOf("subsystems", Map.of())
                    .forGetter(TardisRecord::subsystemStates),
            ResearchJob.CODEC.optionalFieldOf("researching").forGetter(r -> r.researching),
            Codec.LONG.optionalFieldOf("charge", 0L).forGetter(r -> r.charge),
            Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC).optionalFieldOf("modules", Map.of())
                    .forGetter(r -> r.modules),
            GlobalPos.CODEC.optionalFieldOf("location").forGetter(r -> r.location),
            Codec.INT.optionalFieldOf("plot", -1).forGetter(r -> r.plot))
            .apply(i, TardisRecord::new));

    /** Fields beyond the first 16: rooms, and the level of each multi-level research node (absent = 1 if done). */
    private record Extra(List<PlacedRoom> rooms, Map<ResourceLocation, Integer> researchLevels,
            List<Cell> corridors, Map<ResourceLocation, Long> energy) {
        static final MapCodec<Extra> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                PlacedRoom.CODEC.listOf().optionalFieldOf("rooms", List.of()).forGetter(Extra::rooms),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("research_levels", Map.of())
                        .forGetter(Extra::researchLevels),
                Cell.CODEC.listOf().optionalFieldOf("corridors", List.of()).forGetter(Extra::corridors),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.LONG).optionalFieldOf("energy", Map.of())
                        .forGetter(Extra::energy))
                .apply(i, Extra::new));
    }

    public static final Codec<TardisRecord> CODEC = Codec.mapPair(BASE, Extra.CODEC)
            .xmap(p -> {
                p.getFirst().rooms.addAll(p.getSecond().rooms());
                p.getFirst().researchLevels.putAll(p.getSecond().researchLevels());
                p.getFirst().corridors.addAll(p.getSecond().corridors());
                p.getFirst().energy.putAll(p.getSecond().energy());
                // data version 1: the single charge store becomes kinetic energy
                if (p.getFirst().charge > 0) {
                    p.getFirst().energy.merge(KINETIC, p.getFirst().charge, Long::sum);
                    p.getFirst().charge = 0;
                }
                return p.getFirst();
            }, r -> Pair.of(r, new Extra(List.copyOf(r.rooms), Map.copyOf(r.researchLevels),
                    List.copyOf(r.corridors), Map.copyOf(r.energy))))
            .codec();

    private final UUID id;
    private String name;
    private Optional<UUID> owner;
    private final List<UUID> crew;
    private boolean claimed;
    private Optional<ResourceLocation> stage;
    private final Set<ResourceLocation> milestones;
    private final Set<ResourceLocation> repairs;
    private final Set<ResourceLocation> research;
    private final Map<ResourceLocation, Integer> levels;
    private final Map<ResourceLocation, Integer> damage;
    private Optional<ResearchJob> researching;
    private long charge;
    private final Map<String, CompoundTag> modules;
    /** Where the exterior stands; empty while it is in flight or not placed yet. */
    private Optional<GlobalPos> location;
    /** Its plot in the shared interior dimension; -1 until the interior is first built. */
    private int plot;
    private final List<PlacedRoom> rooms = new ArrayList<>();
    /** Levels above 1 of multi-level research nodes (a node in {@link #research} without an entry is level 1). */
    private final Map<ResourceLocation, Integer> researchLevels = new LinkedHashMap<>();
    /** The Architect's corridor tiles. */
    private final Set<Cell> corridors = new LinkedHashSet<>();
    /** Energy by kind ({@code progression/Energy}); kinetic is what the old {@code charge} was. */
    private final Map<ResourceLocation, Long> energy = new LinkedHashMap<>();

    /** Goes up on every change; caches compare it. Not saved. */
    private int revision;
    private Runnable onChange = () -> {};

    private TardisRecord(int dataVersion, UUID id, String name, Optional<UUID> owner, List<UUID> crew,
            boolean claimed, Optional<ResourceLocation> stage, Set<ResourceLocation> milestones,
            Set<ResourceLocation> repairs, Set<ResourceLocation> research,
            Map<ResourceLocation, SubsystemState> subsystems, Optional<ResearchJob> researching, long charge, Map<String, CompoundTag> modules,
            Optional<GlobalPos> location, int plot) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.crew = new ArrayList<>(crew);
        this.claimed = claimed;
        this.stage = stage;
        this.milestones = new LinkedHashSet<>(milestones);
        this.repairs = new LinkedHashSet<>(repairs);
        this.research = new LinkedHashSet<>(research);
        this.levels = new LinkedHashMap<>();
        this.damage = new LinkedHashMap<>();
        subsystems.forEach((sub, st) -> {
            if (st.level() > 0) {
                levels.put(sub, st.level());
            }
            if (st.damage() > 0) {
                damage.put(sub, st.damage());
            }
        });
        this.researching = researching;
        this.charge = charge;
        this.modules = new LinkedHashMap<>(modules);
        this.location = location;
        this.plot = plot;
    }

    static TardisRecord fresh(UUID id, String name, Optional<UUID> owner, boolean claimed) {
        return new TardisRecord(DATA_VERSION, id, name, owner, List.of(), claimed, Optional.empty(), Set.of(),
                Set.of(), Set.of(), Map.of(), Optional.empty(), 0L, Map.of(), Optional.empty(), -1);
    }

    void attach(Runnable onChange) {
        this.onChange = onChange;
    }

    private void changed() {
        revision++;
        onChange.run();
    }

    // ---------------------------------------------------------------- reading

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Optional<UUID> owner() {
        return owner;
    }

    public List<UUID> crew() {
        return Collections.unmodifiableList(crew);
    }

    public boolean claimed() {
        return claimed;
    }

    /** Owner or crew. */
    public boolean isCrew(UUID player) {
        return owner.map(player::equals).orElse(false) || crew.contains(player);
    }

    public Optional<ResourceLocation> stage() {
        return stage;
    }

    public Set<ResourceLocation> milestones() {
        return Collections.unmodifiableSet(milestones);
    }

    public Set<ResourceLocation> repairs() {
        return Collections.unmodifiableSet(repairs);
    }

    public Set<ResourceLocation> research() {
        return Collections.unmodifiableSet(research);
    }

    /** The highest level this subsystem was ever repaired to. Use {@link Unlocks#level} for the level that counts. */
    public int repairedLevel(ResourceLocation subsystem) {
        return levels.getOrDefault(subsystem, 0);
    }

    /** Levels lost to damage, below the repaired level. */
    public int damage(ResourceLocation subsystem) {
        return damage.getOrDefault(subsystem, 0);
    }

    private Map<ResourceLocation, SubsystemState> subsystemStates() {
        Map<ResourceLocation, SubsystemState> out = new LinkedHashMap<>();
        levels.forEach((sub, l) -> out.put(sub, new SubsystemState(l, damage(sub))));
        damage.forEach((sub, d) -> out.putIfAbsent(sub, new SubsystemState(0, d)));
        return out;
    }

    public Optional<ResearchJob> researching() {
        return researching;
    }

    /** Kinetic energy (what flight drains); the name is from before there were several energies. */
    public long charge() {
        return energy(KINETIC);
    }

    /** How much of an energy it holds. */
    public long energy(ResourceLocation kind) {
        return energy.getOrDefault(kind, 0L);
    }

    /** Every energy store, by kind. */
    public Map<ResourceLocation, Long> energies() {
        return Collections.unmodifiableMap(energy);
    }

    public Optional<GlobalPos> location() {
        return location;
    }

    public int plot() {
        return plot;
    }

    /** Rooms added behind the console room, in the order they were built. */
    public List<PlacedRoom> rooms() {
        return Collections.unmodifiableList(rooms);
    }

    /** All rooms including the console room. */
    public int roomCount() {
        return 1 + rooms.size();
    }

    public int revision() {
        return revision;
    }

    /** A module's own data (Souls, the bank...), or an empty tag. Change it with {@link #setModuleData}. */
    public CompoundTag moduleData(String module) {
        CompoundTag tag = modules.get(module);
        return tag == null ? new CompoundTag() : tag.copy();
    }

    // ---------------------------------------------------------------- changing

    public void rename(String newName) {
        name = newName;
        changed();
    }

    public void claim(UUID player) {
        owner = Optional.of(player);
        claimed = true;
        changed();
    }

    public void addCrew(UUID player) {
        if (!crew.contains(player)) {
            crew.add(player);
            changed();
        }
    }

    public void removeCrew(UUID player) {
        if (crew.remove(player)) {
            changed();
        }
    }

    /** Records where the exterior now stands. Moving the block itself is {@code Flight}'s job. */
    public void setLocation(Optional<GlobalPos> where) {
        location = where;
        changed();
    }

    /** Set by {@code TardisManager} when the interior is first built, or rebuilt in a fresh plot. */
    void setPlot(int newPlot) {
        plot = newPlot;
        changed();
    }

    /** Records a room that {@code Rooms.add} already checked, paid for and built. Fires {@link RoomEvent.Post}. */
    public void addRoom(PlacedRoom room) {
        rooms.add(room);
        changed();
        NeoForge.EVENT_BUS.post(new RoomEvent.Post(this, room.room(), room.slot()));
    }

    /** The Architect's corridor tiles (docs/plans/tardis-architect.md). */
    public Set<Cell> corridors() {
        return Collections.unmodifiableSet(corridors);
    }

    public void addCorridors(java.util.Collection<Cell> tiles) {
        if (corridors.addAll(tiles)) {
            changed();
        }
    }

    /**
     * A new arrangement from the Architect: where each room stands now ({@code rooms}, the same rooms in the same
     * order) and the corridor tiles. The caller has moved the blocks already.
     */
    public void rearrange(List<PlacedRoom> rooms, Set<Cell> corridors) {
        if (rooms.size() != this.rooms.size()) {
            throw new IllegalArgumentException("rearranging needs every room");
        }
        this.rooms.clear();
        this.rooms.addAll(rooms);
        this.corridors.clear();
        this.corridors.addAll(corridors);
        changed();
    }

    public void setModuleData(String module, CompoundTag tag) {
        modules.put(module, tag.copy());
        changed();
    }

    /**
     * Applies a repair that was already checked and paid for ({@code Repairs.attempt} does both): the subsystem's
     * effective level becomes the repair's level, clearing damage first. Fires {@link RepairEvent.Post}.
     */
    public void applyRepair(ResourceLocation repairId, Repair repair) {
        ResourceLocation sub = repair.subsystem();
        int repaired = repairedLevel(sub);
        if (repair.level() <= repaired) {
            setOrClear(damage, sub, repaired - repair.level());
        } else {
            levels.put(sub, repair.level());
            damage.remove(sub);
        }
        repairs.add(repairId);
        changed();
        NeoForge.EVENT_BUS.post(new RepairEvent.Post(this, repairId, repair));
    }

    /**
     * Knocks a subsystem down by up to {@code amount} levels (never below 0). Finished repairs and research are kept;
     * the lost levels are repaired again with the same repairs. Fires {@link DamageEvent}; returns the levels lost.
     */
    public int damage(ResourceLocation subsystem, int amount) {
        DamageEvent event = NeoForge.EVENT_BUS.post(new DamageEvent(this, subsystem, amount));
        if (event.isCanceled()) {
            return 0;
        }
        int effective = repairedLevel(subsystem) - damage(subsystem);
        int lost = Math.min(event.amount(), Math.max(0, effective));
        if (lost <= 0) {
            return 0;
        }
        damage.put(subsystem, damage(subsystem) + lost);
        changed();
        return lost;
    }

    /** Starts a research job (checked and paid by {@code Researching.start}). */
    public void startResearch(ResearchJob job) {
        researching = Optional.of(job);
        changed();
    }

    /** Brings the running job's finish time {@code ticks} earlier (researchers helping). */
    public void hurryResearch(long ticks) {
        if (ticks > 0 && researching.isPresent()) {
            ResearchJob j = researching.get();
            researching = Optional.of(new ResearchJob(j.node(), j.finishAt() - ticks));
            changed();
        }
    }

    /** Finishes a node's first level; clears the job if it was the one under way (old saves). */
    public void completeResearch(ResourceLocation node) {
        if (researching.map(j -> j.node().equals(node)).orElse(false)) {
            researching = Optional.empty();
            changed();
        }
        if (research.add(node)) {
            changed();
            NeoForge.EVENT_BUS.post(new ResearchEvent.Post(this, node));
        }
    }

    /** How many levels of a research node are bought (0 = none). */
    public int researchLevel(ResourceLocation node) {
        return research.contains(node) ? researchLevels.getOrDefault(node, 1) : 0;
    }

    /** Buys the next level of a node (checked and paid by {@code Researching.start}). */
    public void advanceResearch(ResourceLocation node) {
        int level = researchLevel(node);
        if (level == 0) {
            completeResearch(node);
            return;
        }
        researchLevels.put(node, level + 1);
        changed();
        NeoForge.EVENT_BUS.post(new ResearchEvent.Post(this, node));
    }

    public void setStage(ResourceLocation newStage) {
        if (stage.map(newStage::equals).orElse(false)) {
            return;
        }
        Optional<ResourceLocation> old = stage;
        stage = Optional.of(newStage);
        changed();
        NeoForge.EVENT_BUS.post(new StageEvent(this, old, newStage));
    }

    public void passMilestone(ResourceLocation milestone) {
        if (milestones.add(milestone)) {
            changed();
            NeoForge.EVENT_BUS.post(new MilestoneEvent(this, milestone));
        }
    }

    /** Adds kinetic energy up to its cap; returns how much was stored. */
    public long addCharge(long amount) {
        return addEnergy(KINETIC, amount);
    }

    /** Takes kinetic energy if there is enough. */
    public boolean useCharge(long amount) {
        return useEnergy(KINETIC, amount);
    }

    /** Adds energy up to that kind's cap ({@code Unlocks.energyCap}); returns how much was stored. */
    public long addEnergy(ResourceLocation kind, long amount) {
        long have = energy(kind);
        long room = Math.max(0, Unlocks.energyCap(this, kind) - have);
        long added = Math.max(0, Math.min(amount, room));
        if (added > 0) {
            energy.put(kind, have + added);
            changed();
        }
        return added;
    }

    /** Takes energy if there is enough. */
    public boolean useEnergy(ResourceLocation kind, long amount) {
        if (amount <= 0) {
            return true;
        }
        long have = energy(kind);
        if (have < amount) {
            return false;
        }
        energy.put(kind, have - amount);
        changed();
        return true;
    }

    /** Sets an energy store outright (commands, tests), kept between 0 and its cap. */
    public void setEnergy(ResourceLocation kind, long amount) {
        energy.put(kind, Math.max(0, Math.min(amount, Unlocks.energyCap(this, kind))));
        changed();
    }

    private static void setOrClear(Map<ResourceLocation, Integer> map, ResourceLocation key, int value) {
        if (value <= 0) {
            map.remove(key);
        } else {
            map.put(key, value);
        }
    }
}
