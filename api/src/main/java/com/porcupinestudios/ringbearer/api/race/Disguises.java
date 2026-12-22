package com.porcupinestudios.ringbearer.api.race;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Looks laid over players' real races: illusions, shapeshifting, costumes. Whoever puts one on pays for it and decides
 * when it ends; here a disguise lasts until it is taken off, the player dies or leaves. It is never saved, so nobody
 * comes back stuck in one. One disguise at a time: a new one replaces the old, whoever put it on.
 *
 * <p>Which races someone may look like is the caller's choice; {@link RaceDiscovery#knows} says which they have met.
 */
public final class Disguises {
    /** What {@code /disguise} puts on. */
    private static final ResourceLocation COMMAND = RingBearerApi.id("command");

    private static final Map<UUID, Disguise> WORN = new ConcurrentHashMap<>();
    private static final List<BiPredicate<ServerPlayer, ServerPlayer>> SEERS = new CopyOnWriteArrayList<>();

    private Disguises() {}

    static void register() {
        // a disguise ends with its wearer
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && !e.isCanceled()) {
                remove(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> WORN.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> WORN.clear());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> commands(e));
    }

    /** The player's disguise, if they wear one. */
    public static Optional<Disguise> of(ServerPlayer player) {
        return Optional.ofNullable(WORN.get(player.getUUID()));
    }

    /** Puts a disguise on the player and shows it to everyone. False if its race isn't in the data. */
    public static boolean put(ServerPlayer player, Disguise disguise) {
        if (disguise.race().isPresent() && !Races.all().containsKey(disguise.race().get())) {
            return false;
        }
        WORN.put(player.getUUID(), disguise);
        Races.refresh(player);
        return true;
    }

    /** Takes the player's disguise off if {@code source} put it on. */
    public static boolean remove(ServerPlayer player, ResourceLocation source) {
        return of(player).filter(d -> d.source().equals(source)).isPresent() && remove(player);
    }

    /** Takes the player's disguise off, whoever put it on. */
    public static boolean remove(ServerPlayer player) {
        if (WORN.remove(player.getUUID()) == null) {
            return false;
        }
        Races.refresh(player);
        return true;
    }

    /**
     * Adds a rule for who sees through disguises: given (viewer, disguised player). They see the real body and skin;
     * the size stays, since the game itself shares it. When a viewer gains or loses the sight, call
     * {@link #refreshFor}.
     */
    public static void seer(BiPredicate<ServerPlayer, ServerPlayer> rule) {
        SEERS.add(rule);
    }

    static boolean seesThrough(ServerPlayer viewer, ServerPlayer disguised) {
        return SEERS.stream().anyMatch(rule -> rule.test(viewer, disguised));
    }

    /** Sends every disguised player to {@code viewer} again, whose power to see through them has changed. */
    public static void refreshFor(ServerPlayer viewer) {
        for (ServerPlayer p : viewer.server.getPlayerList().getPlayers()) {
            if (WORN.containsKey(p.getUUID())) {
                Races.send(viewer, p);
            }
        }
    }

    /** {@code /disguise <player> as <race> [size]} and {@code /disguise <player> off} (operators). */
    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("disguise").requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("as").then(Commands.argument("race", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(Races.all().keySet(), b))
                                .executes(c -> disguise(c, 0))
                                .then(Commands.argument("size", FloatArgumentType.floatArg(Disguise.MIN_SCALE,
                                                Disguise.MAX_SCALE))
                                        .executes(c -> disguise(c, FloatArgumentType.getFloat(c, "size"))))))
                        .then(Commands.literal("off").executes(c -> {
                            ServerPlayer target = EntityArgument.getPlayer(c, "player");
                            if (!remove(target)) {
                                c.getSource().sendFailure(target.getDisplayName().copy()
                                        .append(" wears no disguise"));
                                return 0;
                            }
                            c.getSource().sendSuccess(() -> Component.literal("Disguise off ")
                                    .append(target.getDisplayName()), true);
                            return 1;
                        }))));
    }

    private static int disguise(CommandContext<CommandSourceStack> c, float size) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        ResourceLocation race = ResourceLocationArgument.getId(c, "race");
        if (!put(target, Disguise.as(COMMAND, race).sized(size))) {
            c.getSource().sendFailure(Component.literal("No race " + race));
            return 0;
        }
        c.getSource().sendSuccess(() -> target.getDisplayName().copy().append(" now looks like " + race), true);
        return 1;
    }
}
