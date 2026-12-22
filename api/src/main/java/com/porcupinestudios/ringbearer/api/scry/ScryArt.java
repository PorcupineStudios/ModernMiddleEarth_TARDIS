package com.porcupinestudios.ringbearer.api.scry;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * One way of seeing far places: LOTR's palantíri, a Truthwatcher's Illumination. {@link Scrying} runs the gaze, the
 * vision, the screen and the battles of wills; the art says who may gaze and with what, what they may look at, how
 * well they see, what it costs and in what words. Register it with {@link Scrying#register} at start-up.
 */
public interface ScryArt {
    /**
     * What a player gazes with: a stone they carry, or the power in themselves.
     *
     * @param id tells it from every other (a stone's id; for a power, one made from the player's UUID). A gaze ends
     *     when its gazer's focus is no longer this one
     * @param color its glow in the vision (0xRRGGBB)
     * @param will its strength in a battle of wills (1 = ordinary)
     */
    record Focus(ResourceLocation id, Component name, int color, double will) {}

    /** A place that can be looked at. */
    record Place(ServerLevel level, double x, double z, Component name) {}

    /**
     * Something that seizes a gaze and must be beaten by a battle against the server (LOTR's Eye).
     *
     * @param accuracy chance it pushes on each pulse (else it pushes off the pulse)
     * @param clarityTicks after beating it, everything the player looks at is clear for this long
     */
    record Rival(Component name, double will, double accuracy, int clarityTicks) {}

    /** What the player is told. {@code %s}: seconds left, the battle hint, the watching focus, a place or player. */
    enum Line {
        COOLDOWN("cooldown", "Your mind is still reeling. You can see nothing for %s seconds"),
        PICK("pick", "Choose what to look upon"),
        BATTLE("battle", "A battle of wills! %s"),
        BATTLE_HINT("battle.hint", "Press on the pulse"),
        BATTLE_WON("battle.won", "Your will prevails: their mind lies open to you"),
        BATTLE_LOST("battle.lost", "Your will breaks, and you are cast out"),
        RIVAL("rival", "Something turns upon you! Press on its pulse to hold your mind"),
        RIVAL_WON("rival.won", "It withdraws. For a while you see all things clearly"),
        RIVAL_LOST("rival.lost", "It overmasters you, and you are cast out"),
        NOTHING("nothing", "You see only mist"),
        WATCHED("watched", "%s looks upon you. Gaze back to resist"),
        SENSED("sensed", "You feel a far-off gaze upon you"),
        LOST("lost", "The vision fades");

        private final String key;
        private final String fallback;

        Line(String key, String fallback) {
            this.key = key;
            this.fallback = fallback;
        }

        public String key() {
            return key;
        }

        /** The line in the API's own words. */
        public Component plain(Object... args) {
            return Component.translatableWithFallback("scry.ringbearer_api." + key, fallback, args);
        }
    }

    ResourceLocation id();

    /** What the player gazes with now, or empty if they can't use this art. Asked every tick of a gaze. */
    Optional<Focus> focus(ServerPlayer player);

    /** How this player sees with it (a stronger one may see further and more clearly). */
    ScrySettings settings(ServerPlayer gazer);

    /** Places the player may look at, for the list; none by default. */
    default List<ScryNet.Entry> places(ServerPlayer gazer) {
        return List.of();
    }

    /** A place by the id {@link #places} gave it, if the player may look there. */
    default Optional<Place> place(ServerPlayer gazer, String id) {
        return Optional.empty();
    }

    /** Whether the player may look at this other player (range, dimension); anyone by default. */
    default boolean maySee(ServerPlayer gazer, ServerPlayer seen) {
        return true;
    }

    /** Whether other players' foci of this art are listed as things to look at (palantíri: name a stone). */
    default boolean listsFoci() {
        return false;
    }

    /** The online player who holds this focus. */
    default Optional<ServerPlayer> holder(MinecraftServer server, ResourceLocation focus) {
        return server.getPlayerList().getPlayers().stream()
                .filter(p -> focus(p).filter(f -> f.id().equals(focus)).isPresent()).findFirst();
    }

    /** Whether the seen player is linked: seen clearly, told of it and able to resist. Default: they use this art too. */
    default boolean linked(ServerPlayer gazer, ServerPlayer seen) {
        return focus(seen).isPresent();
    }

    /** What seizes this new gaze, if anything does (roll the chance here). */
    default Optional<Rival> rival(ServerPlayer gazer, Focus focus) {
        return Optional.empty();
    }

    /**
     * Pays for {@code ticks} more of the gaze; false ends it. Default: the settings' food exhaustion, and it never
     * runs out.
     */
    default boolean upkeep(ServerPlayer gazer, int ticks) {
        gazer.causeFoodExhaustion(settings(gazer).exhaustionPerSecond() * ticks / 20f);
        return true;
    }

    /** A line in this art's words. */
    default Component say(Line line, Object... args) {
        return line.plain(args);
    }

    /** The history log's entry type for this art's battles. */
    default ResourceLocation historyBattle() {
        return id().withSuffix("_battle");
    }

    /** Everything the player may look at: places, then players, then foci. */
    default List<ScryNet.Entry> targets(ServerPlayer gazer, Focus own) {
        List<ScryNet.Entry> out = new java.util.ArrayList<>(places(gazer));
        List<ServerPlayer> others = gazer.server.getPlayerList().getPlayers().stream().filter(o -> o != gazer).toList();
        others.stream().filter(o -> !o.isSpectator() && maySee(gazer, o))
                .sorted(Comparator.comparing(o -> o.getGameProfile().getName()))
                .forEach(o -> out.add(new ScryNet.Entry(Scrying.Target.player(o.getUUID()), o.getDisplayName())));
        if (listsFoci()) {
            others.stream().filter(o -> maySee(gazer, o)).flatMap(o -> focus(o).stream())
                    .filter(f -> !f.id().equals(own.id()))
                    .sorted(Comparator.comparing((Focus f) -> f.name().getString()))
                    .forEach(f -> out.add(new ScryNet.Entry(new Scrying.Target(Scrying.Kind.FOCUS,
                            f.id().toString()), f.name())));
        }
        return out;
    }
}
