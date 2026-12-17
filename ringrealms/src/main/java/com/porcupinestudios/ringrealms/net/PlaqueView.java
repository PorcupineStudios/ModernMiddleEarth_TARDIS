package com.porcupinestudios.ringrealms.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What a Building Plaque's screen shows: the building it registered and the player's settings for it.
 *
 * @param kind "room", "site" or "none" (nothing registered: {@code problem} says why)
 * @param facts lines about the building (size, quality, beds, crop)
 * @param fits workers the building fits before its limit; {@code maxWorkers} -1 = no limit
 * @param workers who works here, as "name, job" lines; {@code residents} who lives here
 * @param current the registered type's key ({@code room:<id>} or {@code site:<id>}), empty when none
 * @param tabs the building categories, in order; {@code types} every type, measured against this building
 * @param levels the quality bar's bands, lowest first
 * @param market the building is a market: the screen offers to trade
 * @param planned the type this plaque was planned as and waits to meet ("" none): it registers itself once it does
 * @param planning the screen plans a plaque in the hand (right-click the air): types are measured where the player
 *                 stands and choosing one plans the held plaque
 */
public record PlaqueView(UUID colony, BlockPos plaque, String colonyName, boolean owner, String problem, String kind,
        String typeName, String name, boolean open, List<String> facts, boolean home, int fits, int maxWorkers,
        List<String> workers, List<String> residents, List<Race> races, String current, List<Tab> tabs,
        List<Type> types, List<Level> levels, boolean market, String planned, boolean planning) {
    public static final Codec<PlaqueView> CODEC = RecordCodecBuilder.create(i -> i.group(
            RecordCodecBuilder.<PlaqueView>mapCodec(j -> j.group(
                    UUIDUtil.CODEC.fieldOf("colony").forGetter(PlaqueView::colony),
                    BlockPos.CODEC.fieldOf("plaque").forGetter(PlaqueView::plaque),
                    Codec.STRING.fieldOf("colony_name").forGetter(PlaqueView::colonyName),
                    Codec.BOOL.fieldOf("owner").forGetter(PlaqueView::owner),
                    Codec.STRING.fieldOf("problem").forGetter(PlaqueView::problem),
                    Codec.STRING.fieldOf("kind").forGetter(PlaqueView::kind),
                    Codec.STRING.fieldOf("type_name").forGetter(PlaqueView::typeName),
                    Codec.STRING.fieldOf("name").forGetter(PlaqueView::name))
                    .apply(j, (a, b, c, d, e, f, g, h) -> new PlaqueView(a, b, c, d, e, f, g, h, true, List.of(),
                            false, 0, -1, List.of(), List.of(), List.of(), "", List.of(), List.of(), List.of(), false, "", false)))
                    .forGetter(v -> v),
            Codec.BOOL.fieldOf("open").forGetter(PlaqueView::open),
            Codec.STRING.listOf().fieldOf("facts").forGetter(PlaqueView::facts),
            Codec.BOOL.fieldOf("home").forGetter(PlaqueView::home),
            Codec.INT.fieldOf("fits").forGetter(PlaqueView::fits),
            Codec.INT.fieldOf("max_workers").forGetter(PlaqueView::maxWorkers),
            Codec.STRING.listOf().fieldOf("workers").forGetter(PlaqueView::workers),
            Codec.STRING.listOf().fieldOf("residents").forGetter(PlaqueView::residents),
            Race.CODEC.listOf().fieldOf("races").forGetter(PlaqueView::races),
            Codec.STRING.fieldOf("current").forGetter(PlaqueView::current),
            Tab.CODEC.listOf().fieldOf("tabs").forGetter(PlaqueView::tabs),
            Type.CODEC.listOf().fieldOf("types").forGetter(PlaqueView::types),
            Level.CODEC.listOf().fieldOf("levels").forGetter(PlaqueView::levels),
            Codec.BOOL.optionalFieldOf("market", false).forGetter(PlaqueView::market),
            Codec.STRING.optionalFieldOf("planned", "").forGetter(PlaqueView::planned),
            Codec.BOOL.optionalFieldOf("planning", false).forGetter(PlaqueView::planning))
            .apply(i, (h, open, facts, home, fits, max, workers, residents, races, current, tabs, types, levels,
                    market, planned, planning) ->
                    new PlaqueView(h.colony, h.plaque, h.colonyName, h.owner, h.problem, h.kind, h.typeName, h.name,
                            open, facts, home, fits, max, workers, residents, races, current, tabs, types, levels,
                            market, planned, planning)));

    /** A named band of the quality bar, from {@code from} to the next. */
    public record Level(String name, double from) {
        static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Level::name),
                Codec.DOUBLE.fieldOf("from").forGetter(Level::from))
                .apply(i, Level::new));
    }

    /** A line of the quality breakdown, or an optional feature ({@code ok}: the building has it). */
    public record Points(Component text, boolean ok, double points) {
        static final Codec<Points> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("text").forGetter(Points::text),
                Codec.BOOL.fieldOf("ok").forGetter(Points::ok),
                Codec.DOUBLE.fieldOf("points").forGetter(Points::points))
                .apply(i, Points::new));
    }

    /** A tab of building types. */
    public record Tab(String id, String name, String icon) {
        static final Codec<Tab> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Tab::id),
                Codec.STRING.fieldOf("name").forGetter(Tab::name),
                Codec.STRING.fieldOf("icon").forGetter(Tab::icon))
                .apply(i, Tab::new));
    }

    /**
     * One requirement line, whether this building meets it, and how to meet it ({@code fix}, empty when met);
     * {@code at} is where the trouble is (a gap in a wall or fence), if known.
     */
    public record Req(Component text, boolean ok, Component fix, java.util.Optional<BlockPos> at) {
        static final Codec<Req> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("text").forGetter(Req::text),
                Codec.BOOL.fieldOf("ok").forGetter(Req::ok),
                ComponentSerialization.CODEC.optionalFieldOf("fix", Component.empty()).forGetter(Req::fix),
                BlockPos.CODEC.optionalFieldOf("at").forGetter(Req::at))
                .apply(i, Req::new));
    }

    /** A building type: {@code lock} is empty when the colony may build it. */
    public record Type(String key, String name, String tab, String description, String icon, Component lock,
            List<Req> reqs, double quality, List<Points> breakdown, List<Points> optional) {
        static final Codec<Type> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("key").forGetter(Type::key),
                Codec.STRING.fieldOf("name").forGetter(Type::name),
                Codec.STRING.fieldOf("tab").forGetter(Type::tab),
                Codec.STRING.fieldOf("description").forGetter(Type::description),
                Codec.STRING.fieldOf("icon").forGetter(Type::icon),
                ComponentSerialization.CODEC.fieldOf("lock").forGetter(Type::lock),
                Req.CODEC.listOf().fieldOf("reqs").forGetter(Type::reqs),
                Codec.DOUBLE.fieldOf("quality").forGetter(Type::quality),
                Points.CODEC.listOf().fieldOf("breakdown").forGetter(Type::breakdown),
                Points.CODEC.listOf().fieldOf("optional").forGetter(Type::optional))
                .apply(i, Type::new));

        /** Whether the type has a quality (rooms do, fenced sites don't). */
        public boolean rated() {
            return quality >= 0;
        }

        public boolean locked() {
            return !lock.getString().isEmpty();
        }

        public boolean fits() {
            return reqs.stream().allMatch(Req::ok);
        }
    }

    /** A race and whether it may live here. */
    public record Race(String id, String name, boolean allowed) {
        static final Codec<Race> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Race::id),
                Codec.STRING.fieldOf("name").forGetter(Race::name),
                Codec.BOOL.fieldOf("allowed").forGetter(Race::allowed))
                .apply(i, Race::new));
    }

    public boolean registered() {
        return !kind.equals("none");
    }
}
