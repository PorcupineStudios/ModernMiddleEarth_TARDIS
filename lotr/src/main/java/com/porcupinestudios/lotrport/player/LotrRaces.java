package com.porcupinestudios.lotrport.player;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.ui.Action;
import com.porcupinestudios.lotrport.ui.Cell;
import com.porcupinestudios.lotrport.ui.Column;
import com.porcupinestudios.lotrport.ui.TableBuilder;
import com.porcupinestudios.lotrport.ui.View;
import com.porcupinestudios.lotrport.ui.ViewProvider;
import com.porcupinestudios.lotrport.ui.Views;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.race.Climate;
import com.porcupinestudios.ringbearer.api.race.Race;
import com.porcupinestudios.ringbearer.api.race.RaceChosenEvent;
import com.porcupinestudios.ringbearer.api.race.RaceDiscovery;
import com.porcupinestudios.ringbearer.api.race.RaceTunes;
import com.porcupinestudios.ringbearer.api.race.Races;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * LOTR's side of the player races, which are the API's ({@link Races}: which race a player is, their size and
 * attributes, how they are drawn; {@code api/docs/races.md}). Here: the picker the first time a player is in
 * Middle-earth, the server admins' screen, {@code /lotr_race}, and what a race means to Middle-earth ({@link Extra}).
 * A race's climate is what {@link RaceClimate} makes players feel.
 */
public final class LotrRaces {
    public static final ResourceLocation VIEW = LotrPort.id("race_picker");
    public static final ResourceLocation ADMIN_VIEW = LotrPort.id("race_admin");
    /** Op level for the admin screen and its key (server admins). */
    public static final int ADMIN_LEVEL = 4;

    /**
     * LOTR's own fields in a race's file ({@code data/<ns>/ringbearer/races/<id>.json}, beside the API's
     * {@link Race}); all optional, so another mod's races work here too.
     *
     * @param factions peoples of this race, shown in the picker (not enforced)
     * @param alignment alignment given per faction when the race is first chosen
     * @param spawn waypoint the player is sent to (and respawns at) when the race is first chosen
     * @param colonyRace colonist race (colony_race names) this race counts as; default: this race's id path
     * @param settlerBias settler weight multiplier for that colonist race in colonies the player founded
     */
    public record Extra(List<ResourceLocation> factions, Map<ResourceLocation, Float> alignment,
            Optional<ResourceLocation> spawn, Optional<String> colonyRace, double settlerBias) {
        static final Extra NONE = new Extra(List.of(), Map.of(), Optional.empty(), Optional.empty(), 1.15);
        public static final Codec<Extra> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("factions", List.of()).forGetter(Extra::factions),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.FLOAT).optionalFieldOf("alignment", Map.of())
                        .forGetter(Extra::alignment),
                ResourceLocation.CODEC.optionalFieldOf("spawn").forGetter(Extra::spawn),
                Codec.STRING.optionalFieldOf("colony_race").forGetter(Extra::colonyRace),
                Codec.doubleRange(0, 100).optionalFieldOf("settler_bias", 1.15).forGetter(Extra::settlerBias))
                .apply(i, Extra::new));
    }

    private static final CodecJsonLoader<Extra> LOADER = new CodecJsonLoader<>("ringbearer/races", Extra.CODEC);

    private LotrRaces() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
        // before the API puts the race on the player
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                takeOver(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) ->
                RaceTunes.takeOver(e.getServer(), "lotr_port_race_tunes"));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (PlayerEvent.PlayerLoggedInEvent e) -> ask(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (PlayerEvent.PlayerRespawnEvent e) -> ask(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW,
                (PlayerEvent.PlayerChangedDimensionEvent e) -> ask(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((RaceChosenEvent e) -> {
            if (e.first()) {
                start(e.player(), extra(e.race()));
            }
        });
        RaceDiscovery.people(LotrRaces::raceOf);
        Views.register(VIEW, new Picker());
        Views.register(ADMIN_VIEW, new Admin());
        RaceClimate.register();
    }

    /** LOTR's fields of a race. */
    public static Extra extra(ResourceLocation race) {
        return LOADER.entries().getOrDefault(race, Extra.NONE);
    }

    /** LOTR's fields of the player's race, if they have one. */
    public static Optional<Extra> of(ServerPlayer player) {
        return Races.of(player).map(LotrRaces::extra);
    }

    /** Moves the race of a player saved before races moved to the API (2026-12-22) over to it. */
    public static void takeOver(ServerPlayer p) {
        String old = p.getData(LotrRegistries.OLD_RACE);
        if (!old.isEmpty() && p.getData(Races.RACE).isEmpty()) {
            p.setData(Races.RACE, old);
            p.setData(Races.FEMALE, p.getData(LotrRegistries.OLD_RACE_FEMALE));
        }
        float size = p.getData(LotrRegistries.OLD_RACE_SCALE);
        if (size > 0 && p.getData(Races.SCALE) <= 0) {
            p.setData(Races.SCALE, size);
        }
        p.setData(LotrRegistries.OLD_RACE, "");
        p.setData(LotrRegistries.OLD_RACE_FEMALE, false);
        p.setData(LotrRegistries.OLD_RACE_SCALE, 0f);
    }

    /** An NPC's race: the one drawn on the same body (rigged creatures such as trolls have none). */
    private static Optional<ResourceLocation> raceOf(LivingEntity entity) {
        if (!(entity instanceof com.porcupinestudios.lotrport.npc.LotrNpc npc)
                || entity instanceof com.porcupinestudios.lotrport.npc.RiggedNpc) {
            return Optional.empty();
        }
        ResourceLocation body = ResourceLocation.tryBuild(LotrPort.MOD_ID, npc.model());
        return body == null ? Optional.empty() : Races.sorted().stream()
                .filter(e -> e.getValue().model().filter(body::equals).isPresent()).map(Map.Entry::getKey).findFirst();
    }

    /**
     * A first race's starting alignment and home: alignment added per faction, then off to its waypoint if
     * {@code race.spawnAtHome} is on (off since 2026-12-01: the waypoint teleport stays here for later).
     */
    private static void start(ServerPlayer player, Extra def) {
        def.alignment().forEach((faction, amount) -> com.porcupinestudios.lotrport.faction.Alignment.add(player,
                faction, amount));
        if (!LotrConfig.RACE_SPAWN_AT_HOME.get()) {
            return;
        }
        def.spawn().flatMap(com.porcupinestudios.lotrport.travel.FastTravel::waypoint).ifPresent(w -> {
            ServerLevel me = LotrDimensions.middleEarth(player.server);
            net.minecraft.core.BlockPos pos = LotrDimensions.surface(me, w.x(), w.z());
            player.teleportTo(me, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), player.getXRot());
            player.setRespawnPosition(me.dimension(), pos, 0f, true, false);
        });
    }

    /**
     * How much more likely a settler of colonist race {@code colonistRace} is in a colony this player founded: the
     * founder race's {@code settler_bias} if it counts as that race, else 1.
     * shortcut: reads the founder only while online (offline founders give 1); store the race on the colony if that matters.
     */
    public static double settlerFactor(java.util.UUID founder, String colonistRace) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerPlayer p = server == null ? null : server.getPlayerList().getPlayer(founder);
        if (p == null) {
            return 1.0;
        }
        return Races.of(p).map(id -> {
            Extra d = extra(id);
            return d.colonyRace().orElse(id.getPath()).equals(colonistRace) ? d.settlerBias() : 1.0;
        }).orElse(1.0);
    }

    /** Opens the picker for a player in Middle-earth without a race. */
    private static void ask(net.minecraft.world.entity.player.Player p) {
        if (p instanceof ServerPlayer player && LotrConfig.RACE_PICKER.get() && Races.of(player).isEmpty()
                && !Races.all().isEmpty() && LotrDimensions.isMiddleEarth((ServerLevel) player.level())) {
            Views.open(player, new View.Target(VIEW, "", ""), true);
        }
    }

    private static boolean mayPick(ServerPlayer player) {
        return Races.of(player).isEmpty() || LotrConfig.RACE_CHANGE.get() || player.hasPermissions(2);
    }

    /** {@code /lotr_race} opens the picker (when you may pick); {@code /lotr_race reset <player>} (ops) clears it. */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lotr_race")
                .executes(c -> {
                    Views.open(c.getSource().getPlayerOrException(), new View.Target(VIEW, "", ""), true);
                    return 1;
                })
                .then(Commands.literal("admin").requires(s -> s.hasPermission(ADMIN_LEVEL)).executes(c -> {
                    Views.open(c.getSource().getPlayerOrException(), new View.Target(ADMIN_VIEW, "", ""), true);
                    return 1;
                }))
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("race", ResourceLocationArgument.id())
                                        .suggests((c, sb) -> SharedSuggestionProvider.suggestResource(Races.all().keySet(),
                                                sb))
                                        .executes(c -> {
                                            ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                            ResourceLocation race = ResourceLocationArgument.getId(c, "race");
                                            if (!Races.all().containsKey(race)) {
                                                c.getSource().sendFailure(Component.literal("No race " + race));
                                                return 0;
                                            }
                                            // an operator's change: no starting alignment or trip to the race's home
                                            Races.set(target, race);
                                            c.getSource().sendSuccess(() -> Component.literal("Race of ")
                                                    .append(target.getDisplayName()).append(" set to " + race), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("gender").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("male").executes(c -> gender(c, false)))
                                .then(Commands.literal("female").executes(c -> gender(c, true)))))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                            ServerPlayer target = EntityArgument.getPlayer(c, "player");
                            Races.set(target, null);
                            c.getSource().sendSuccess(() -> Component.literal("Race cleared for ")
                                    .append(target.getDisplayName()), true);
                            return 1;
                        }))));
    }

    private static int gender(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, boolean female)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        Races.setFemale(target, female);
        c.getSource().sendSuccess(() -> Component.literal("Gender of ").append(target.getDisplayName())
                .append(female ? " set to female" : " set to male"), true);
        return 1;
    }

    /**
     * The picker: one row per race; Choose (or a double-click) opens the race's page (context = its id), where Man
     * or Woman picks it.
     */
    private static final class Picker implements ViewProvider {
        @Override
        public Optional<View> build(ServerPlayer player, String context, String tab) {
            if (!mayPick(player)) {
                return Optional.empty(); // also closes the screen once a race is chosen
            }
            ResourceLocation chosen = context.isEmpty() ? null : ResourceLocation.tryParse(context);
            if (chosen != null && Races.all().containsKey(chosen)) {
                Race d = Races.tuned(player.server, chosen);
                var stats = new java.util.ArrayList<com.porcupinestudios.lotrport.ui.Stat>();
                stats.add(com.porcupinestudios.lotrport.ui.Stat.of(label("about", "About"), d.description()));
                stats.add(com.porcupinestudios.lotrport.ui.Stat.of(label("height", "Height"),
                        Math.round(d.scale() * 100) + "%"));
                Climate c = d.climate();
                stats.add(com.porcupinestudios.lotrport.ui.Stat.of(label("comfort", "Comfortable"),
                        String.format(java.util.Locale.ROOT, "%.0f to %.0f \u00b0C", c.coldEdge(0), c.hotEdge())));
                stats.add(com.porcupinestudios.lotrport.ui.Stat.of(label("hunger", "Hunger"),
                        Math.round(d.hunger() * 100) + "%"));
                var page = new com.porcupinestudios.lotrport.ui.Page.Stats(List.of(
                        new com.porcupinestudios.lotrport.ui.Page.Section(Race.name(chosen, d), stats)),
                        List.of(Action.of("male", label("male", "Man")).confirmed(),
                                Action.of("female", label("female", "Woman")).confirmed()));
                return Optional.of(new View(VIEW, context, label("title", "Choose your race"), List.of(), "", page,
                        Optional.of(new View.Target(VIEW, "", ""))));
            }
            var page = TableBuilder.of(Races.sorted(), e -> e.getKey().toString())
                    .column(Column.text("race", label("race", "Race"), 2),
                            e -> Cell.text(Race.name(e.getKey(), e.getValue()).getString()))
                    .column(Column.number("height", label("height", "Height"), 1),
                            e -> Cell.number(e.getValue().scale(), Math.round(e.getValue().scale() * 100) + "%",
                                    com.porcupinestudios.lotrport.ui.Tone.NORMAL))
                    .column(Column.text("about", label("about", "About"), 6), e -> Cell.text(e.getValue().description()))
                    .open("choose")
                    .rowAction(Action.of("choose", label("choose", "Choose")))
                    .build();
            return Optional.of(new View(VIEW, "", label("title", "Choose your race"), List.of(), "", page,
                    Optional.empty()));
        }

        @Override
        public Result act(ServerPlayer player, String context, String tab, String action, String row, int value) {
            if ("choose".equals(action)) {
                ResourceLocation id = ResourceLocation.tryParse(row);
                return id != null && Races.all().containsKey(id) && mayPick(player)
                        ? Result.go(new View.Target(VIEW, id.toString(), "")) : Result.NONE;
            }
            ResourceLocation id = ResourceLocation.tryParse(context);
            boolean female = "female".equals(action);
            if (!female && !"male".equals(action) || id == null || !Races.all().containsKey(id) || !mayPick(player)) {
                return Result.NONE;
            }
            Races.choose(player, id, female);
            return Result.say(Component.translatableWithFallback("ui.lotr_port.race_picker.chosen", "You are now: %s",
                    Race.name(id, Races.all().get(id))));
        }

        private static Component label(String key, String fallback) {
            return Component.translatableWithFallback("ui.lotr_port.race_picker." + key, fallback);
        }
    }

    /**
     * Server admins (op level 4): tab Players lists every online player with their race and size (a player's page,
     * context = their UUID, forces a race and size); tab Races tunes each preset's size and reach (a preset's page,
     * context = {@code race:<id>}), saved in {@link RaceTunes}.
     */
    private static final class Admin implements ViewProvider {
        private static final String RACE_CONTEXT = "race:";
        private static final List<View.Tab> TABS = List.of(new View.Tab("players", label("players", "Players")),
                new View.Tab("races", label("races", "Races")));

        @Override
        public Optional<View> build(ServerPlayer op, String context, String tab) {
            if (!op.hasPermissions(ADMIN_LEVEL)) {
                return Optional.empty();
            }
            if (context.startsWith(RACE_CONTEXT)) {
                return racePage(op, context);
            }
            if (!context.isEmpty()) {
                return playerPage(op, context);
            }
            com.porcupinestudios.lotrport.ui.Page page;
            if ("races".equals(tab)) {
                page = TableBuilder.of(Races.sorted(), e -> RACE_CONTEXT + e.getKey())
                        .column(Column.text("race", label("race", "Race"), 3),
                                e -> Cell.text(Race.name(e.getKey(), e.getValue()).getString()))
                        .column(Column.number("size", label("size", "Size"), 1),
                                e -> percent(Races.tuned(op.server, e.getKey()).scale()))
                        .column(Column.number("block", label("block_reach", "Block reach"), 2),
                                e -> reach(Races.tuned(op.server, e.getKey()).blockReach()))
                        .column(Column.number("entity", label("entity_reach", "Hit reach"), 2),
                                e -> reach(Races.tuned(op.server, e.getKey()).entityReach()))
                        .open("edit")
                        .rowAction(Action.of("edit", label("edit", "Edit")))
                        .build();
            } else {
                tab = "players";
                page = TableBuilder.of(op.server.getPlayerList().getPlayers(), p -> p.getUUID().toString())
                        .column(Column.text("player", label("player", "Player"), 3),
                                p -> Cell.text(p.getGameProfile().getName()))
                        .column(Column.text("race", label("race", "Race"), 2), p -> Cell.text(raceName(p)))
                        .column(Column.number("size", label("size", "Size"), 1), p -> percent(p.getScale()))
                        .open("edit")
                        .rowAction(Action.of("edit", label("edit", "Edit")))
                        .build();
            }
            return Optional.of(new View(ADMIN_VIEW, "", label("title", "Races"), TABS, tab, page, Optional.empty()));
        }

        private Optional<View> playerPage(ServerPlayer op, String context) {
            ServerPlayer p = target(op, context);
            if (p == null) {
                return Optional.empty();
            }
            List<com.porcupinestudios.lotrport.ui.Stat.Choice> choices = new java.util.ArrayList<>();
            choices.add(com.porcupinestudios.lotrport.ui.Stat.Choice.of("", label("none", "None")));
            Races.sorted().forEach(e -> choices.add(com.porcupinestudios.lotrport.ui.Stat.Choice.of(e.getKey().toString(),
                    Race.name(e.getKey(), e.getValue()))));
            float size = p.getData(Races.SCALE);
            boolean female = p.getData(Races.FEMALE);
            List<com.porcupinestudios.lotrport.ui.Stat.Choice> genders = List.of(
                    com.porcupinestudios.lotrport.ui.Stat.Choice.of("male", label("male", "Man")),
                    com.porcupinestudios.lotrport.ui.Stat.Choice.of("female", label("female", "Woman")));
            var page = new com.porcupinestudios.lotrport.ui.Page.Stats(List.of(
                    new com.porcupinestudios.lotrport.ui.Page.Section(Component.literal(p.getGameProfile().getName()),
                            List.of(
                                    com.porcupinestudios.lotrport.ui.Stat.of(label("race", "Race"), raceName(p))
                                            .withPicker(new com.porcupinestudios.lotrport.ui.Stat.Picker("race",
                                                    p.getData(Races.RACE), choices)),
                                    com.porcupinestudios.lotrport.ui.Stat.of(label("gender", "Body"),
                                            (female ? label("female", "Woman") : label("male", "Man")).getString())
                                            .withPicker(new com.porcupinestudios.lotrport.ui.Stat.Picker("gender",
                                                    female ? "female" : "male", genders)),
                                    com.porcupinestudios.lotrport.ui.Stat.of(label("size", "Size"),
                                            Math.round(p.getScale() * 100) + "%" + (size > 0 ? "" : " (race)"))
                                            .withStepper(new com.porcupinestudios.lotrport.ui.Stat.Stepper("size",
                                                    Math.round(p.getScale() * 100), 10, 400, 5))))),
                    List.of(Action.of("size_reset", label("size_reset", "Race size"))));
            return Optional.of(new View(ADMIN_VIEW, context, label("title", "Races"), List.of(), "", page,
                    Optional.of(new View.Target(ADMIN_VIEW, "", "players"))));
        }

        private Optional<View> racePage(ServerPlayer op, String context) {
            ResourceLocation id = ResourceLocation.tryParse(context.substring(RACE_CONTEXT.length()));
            if (id == null || !Races.all().containsKey(id)) {
                return Optional.empty();
            }
            Race d = Races.tuned(op.server, id);
            boolean changed = RaceTunes.get(op.server).tune(id).isPresent();
            RaceTunes.Tune tune = d.asTune();
            int block = (int) Math.round(d.blockReach() * 10);
            int entity = (int) Math.round(d.entityReach() * 10);
            var page = new com.porcupinestudios.lotrport.ui.Page.Stats(List.of(
                    new com.porcupinestudios.lotrport.ui.Page.Section(Race.name(id, d), List.of(
                            com.porcupinestudios.lotrport.ui.Stat.of(label("size", "Size"),
                                    Math.round(d.scale() * 100) + "%").withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("size",
                                            (int) Math.round(d.scale() * 100), 10, 400, 1)),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("block_reach", "Block reach"),
                                    reachText(block / 10.0)).withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("block", block, -40, 40, 1)),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("entity_reach", "Hit reach"),
                                    reachText(entity / 10.0)).withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("entity", entity, -40, 40, 1)),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("health", "Health"),
                                    String.format(java.util.Locale.ROOT, "%+.1f hearts", tune.health() / 2)).withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("health", (int) tune.health(), -18, 80, 1)),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("speed", "Speed"),
                                    Math.round(100 + tune.speed() * 1000) + "%").withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("speed",
                                            (int) Math.round(100 + tune.speed() * 1000), 25, 300, 1)),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("hunger", "Hunger drain"),
                                    Math.round(tune.hunger() * 100) + "%").withStepper(
                                    new com.porcupinestudios.lotrport.ui.Stat.Stepper("hunger",
                                            (int) Math.round(tune.hunger() * 100), 0, 500, 5)),
                            degrees("comfort_min", "Comfortable from", d.climate().comfortMin()),
                            degrees("comfort_max", "Comfortable to", d.climate().comfortMax()),
                            degrees("insulation", "Insulation", d.climate().insulation()),
                            degrees("heat_tolerance", "Heat tolerance", d.climate().heatTolerance()),
                            com.porcupinestudios.lotrport.ui.Stat.of(label("source", "Numbers from"), changed
                                    ? label("source_tuned", "this world (Reset uses the race file)").getString()
                                    : label("source_file", "the race file").getString())))),
                    List.of(Action.of("reset", label("reset", "Reset")).confirmed()));
            return Optional.of(new View(ADMIN_VIEW, context, label("title", "Races"), List.of(), "", page,
                    Optional.of(new View.Target(ADMIN_VIEW, "", "races"))));
        }

        @Override
        public Result act(ServerPlayer op, String context, String tab, String action, String row, int value) {
            if (!op.hasPermissions(ADMIN_LEVEL)) {
                return Result.NONE;
            }
            String about = context.isEmpty() ? row : context;
            if (about.startsWith(RACE_CONTEXT)) {
                return actRace(op, about, action, value);
            }
            ServerPlayer p = target(op, about);
            if (p == null) {
                return Result.NONE;
            }
            switch (action) {
                case "edit" -> {
                    return Result.go(new View.Target(ADMIN_VIEW, p.getUUID().toString(), ""));
                }
                case "race" -> {
                    ResourceLocation id = row.isEmpty() ? null : ResourceLocation.tryParse(row);
                    if (id == null || Races.all().containsKey(id)) {
                        Races.set(p, id); // no starting alignment or teleport: that is for a player's own first choice
                    }
                }
                case "gender" -> Races.setFemale(p, "female".equals(row));
                case "size" -> {
                    Races.setScale(p, Math.max(10, Math.min(400, value)) / 100f);
                }
                case "size_reset" -> {
                    Races.setScale(p, 0);
                }
                default -> { }
            }
            return Result.NONE;
        }

        private Result actRace(ServerPlayer op, String context, String action, int value) {
            ResourceLocation id = ResourceLocation.tryParse(context.substring(RACE_CONTEXT.length()));
            if (id == null || !Races.all().containsKey(id)) {
                return Result.NONE;
            }
            if ("edit".equals(action)) {
                return Result.go(new View.Target(ADMIN_VIEW, context, ""));
            }
            Race d = Races.tuned(op.server, id);
            RaceTunes.Tune t = "reset".equals(action) ? null : d.asTune().with(action, value);
            if (t == null && !"reset".equals(action)) {
                return Result.NONE;
            }
            Races.tune(op.server, id, t); // everyone of that race takes the new numbers now
            return Result.NONE;
        }

        /** A temperature row with a one-degree stepper. */
        private static com.porcupinestudios.lotrport.ui.Stat degrees(String key, String fallback, float value) {
            int v = Math.round(value);
            return com.porcupinestudios.lotrport.ui.Stat.of(label(key, fallback), v + " \u00b0C")
                    .withStepper(new com.porcupinestudios.lotrport.ui.Stat.Stepper(key, v, -60, 80, 1));
        }

        private static Cell percent(double scale) {
            return Cell.number(scale, Math.round(scale * 100) + "%", com.porcupinestudios.lotrport.ui.Tone.NORMAL);
        }

        private static Cell reach(double amount) {
            return Cell.number(amount, reachText(amount), amount < 0 ? com.porcupinestudios.lotrport.ui.Tone.WARN
                    : com.porcupinestudios.lotrport.ui.Tone.NORMAL);
        }

        private static String reachText(double amount) {
            return amount == 0 ? "normal" : String.format(java.util.Locale.ROOT, "%+.1f blocks", amount);
        }

        private static ServerPlayer target(ServerPlayer op, String uuid) {
            try {
                return op.server.getPlayerList().getPlayer(UUID.fromString(uuid));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        private static String raceName(ServerPlayer p) {
            return Races.of(p).map(id -> Race.name(id, Races.all().get(id)).getString()).orElse("-");
        }

        private static Component label(String key, String fallback) {
            return Component.translatableWithFallback("ui.lotr_port.race_admin." + key, fallback);
        }
    }
}
