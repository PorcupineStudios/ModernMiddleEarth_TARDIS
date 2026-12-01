package com.porcupinestudios.lotrport.social;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.progress.Achievements;
import com.porcupinestudios.lotrport.society.Owner;
import com.porcupinestudios.lotrport.society.Person;
import com.porcupinestudios.lotrport.society.Persons;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * LOTR's fellowships on the port's player groups ({@link Social.Group}): created by a player, joined by invitation,
 * led by the leader with the help of guides, with LOTR's three options (no PvP among members, no friendly fire on
 * members' hired units, members on each other's map), a chosen icon and chat ({@code /fmsg}). Every change goes
 * through {@link #act}, which checks who may do it; the fellowship screen and the commands both use it.
 *
 * <p>Tuning: {@code data/<ns>/fellowship/settings.json} (reloaded with /reload).
 */
public final class Fellowships {
    /**
     * @param creation whether players may create fellowships (operators always may)
     * @param maxMembers most players in one fellowship, leader included; negative for no limit (LOTR's default)
     * @param baseLeading how many fellowships a player may lead with no achievements (LOTR: 1)
     * @param achievementsPerLeading one more fellowship to lead per this many achievements (LOTR: 20; 0 = never)
     * @param maxNameLength longest fellowship name
     */
    public record Settings(boolean creation, int maxMembers, int baseLeading, int achievementsPerLeading,
            int maxNameLength) {
        public static final Settings DEFAULT = new Settings(true, -1, 1, 20, 32);
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("creation", true).forGetter(Settings::creation),
                Codec.INT.optionalFieldOf("max_members", -1).forGetter(Settings::maxMembers),
                Codec.INT.optionalFieldOf("base_leading", 1).forGetter(Settings::baseLeading),
                Codec.INT.optionalFieldOf("achievements_per_leading", 20).forGetter(Settings::achievementsPerLeading),
                Codec.INT.optionalFieldOf("max_name_length", 32).forGetter(Settings::maxNameLength))
                .apply(i, Settings::new));
    }

    /** What a player asks to do. {@code arg} is a name for create, invite and rename, a player's UUID otherwise. */
    public enum Kind { CREATE, INVITE, ACCEPT, DECLINE, LEAVE, DISBAND, REMOVE, GUIDE, UNGUIDE, TRANSFER, RENAME,
        SET_ICON, TOGGLE_PVP, TOGGLE_HIRED_FF, TOGGLE_MAP }

    /** The outcome: done, or why not (shown to the player). */
    public record Result(boolean ok, Component message) {
        static Result done() {
            return new Result(true, Component.empty());
        }

        static Result no(String key, String fallback, Object... args) {
            return new Result(false, Component.translatableWithFallback(key, fallback, args));
        }
    }

    private static final CodecJsonLoader<Settings> SETTINGS = new CodecJsonLoader<>("fellowship", Settings.CODEC);

    private Fellowships() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(SETTINGS));
        NeoForge.EVENT_BUS.addListener(Fellowships::onDamage);
    }

    public static Settings settings() {
        return SETTINGS.entries().getOrDefault(LotrPort.id("settings"), Settings.DEFAULT);
    }

    /** How many fellowships the player may lead (LOTR: one, and one more per 20 achievements). */
    public static int maxLeading(ServerPlayer p) {
        Settings s = settings();
        int extra = s.achievementsPerLeading() > 0 ? Achievements.count(p) / s.achievementsPerLeading() : 0;
        return Math.max(0, s.baseLeading() + extra);
    }

    public static int leading(MinecraftServer server, UUID p) {
        return (int) Social.get(server).groups().stream().filter(g -> g.leader().equals(p)).count();
    }

    public static boolean canCreate(ServerPlayer p) {
        return p.hasPermissions(2) || settings().creation() && leading(p.server, p.getUUID()) < maxLeading(p);
    }

    private static boolean full(Social.Group g) {
        int max = settings().maxMembers();
        return max >= 0 && g.everyone().size() >= max;
    }

    /** Applies one request from {@code me}, with LOTR's rules on who may do what. */
    public static Result act(ServerPlayer me, Kind kind, Optional<UUID> fellowship, String arg) {
        MinecraftServer server = me.server;
        Social social = Social.get(server);
        UUID my = me.getUUID();
        if (kind == Kind.CREATE) {
            String name = arg.strip();
            if (name.isEmpty() || name.length() > settings().maxNameLength()) {
                return Result.no("screen.lotr_port.fellowships.bad_name", "Pick a name of 1 to %s letters",
                        settings().maxNameLength());
            }
            if (!canCreate(me)) {
                return settings().creation()
                        ? Result.no("lotr.gui.fellowships.createLimit", "Earn more achievements to lead more")
                        : Result.no("lotr.gui.fellowships.creationDisabled", "Fellowship creation is disabled");
            }
            if (social.groupsOf(my).stream().anyMatch(g -> g.name().equalsIgnoreCase(name))) {
                return Result.no("lotr.gui.fellowships.nameExists", "You already belong to a fellowship of that name");
            }
            return social.createGroup(my, name, settings().maxNameLength()).isPresent() ? Result.done()
                    : Result.no("lotr.gui.fellowships.nameExists", "You already belong to a fellowship of that name");
        }
        Optional<Social.Group> found = fellowship.flatMap(social::group);
        if (found.isEmpty()) {
            return Result.no("lotr.gui.fellowships.invited.notFound", "That fellowship doesn't exist");
        }
        Social.Group g = found.get();
        switch (kind) {
            case ACCEPT -> {
                if (!g.invited().contains(my)) {
                    return Result.no("lotr.gui.fellowships.invited.notFound", "That fellowship doesn't exist");
                }
                if (full(g)) {
                    social.put(g.withInvite(my, false));
                    return Result.no("lotr.gui.fellowships.invited.maxSize", "%s is full (%s members)", g.name(),
                            settings().maxMembers());
                }
                social.put(g.with(my, true));
                notify(server, g.leader(), "lotr.gui.fellowships.notifyAccept", "%s accepted your invitation", me);
                return Result.done();
            }
            case DECLINE -> {
                social.put(g.withInvite(my, false));
                return Result.done();
            }
            case LEAVE -> {
                if (!g.has(my) || g.leader().equals(my)) {
                    return Result.no("screen.lotr_port.fellowships.leader_leaves",
                            "The leader disbands the fellowship or hands it over");
                }
                social.put(g.with(my, false));
                notify(server, g.leader(), "lotr.gui.fellowships.notifyLeave", "%s left your fellowship", me);
                return Result.done();
            }
            default -> { }
        }
        if (!g.leads(my)) {
            return Result.no("screen.lotr_port.fellowships.not_leader", "Only the leader and guides can do that");
        }
        boolean leader = g.leader().equals(my);
        Optional<UUID> other = parse(arg);
        switch (kind) {
            case INVITE -> {
                Optional<UUID> who = SocialNet.resolve(server, arg);
                if (who.isEmpty()) {
                    return Result.no("screen.lotr_port.fellowships.no_player", "No player called %s", arg);
                }
                if (g.has(who.get())) {
                    return Result.no("lotr.gui.fellowships.playerExists", "%s is already in this fellowship", arg);
                }
                if (full(g)) {
                    return Result.no("lotr.gui.fellowships.invite.maxSize", "%s is full (%s members)", g.name(),
                            settings().maxMembers());
                }
                social.put(g.withInvite(who.get(), true));
                notify(server, who.get(), "lotr.gui.fellowships.notifyInvite", "%s invited you to a fellowship", me);
                return Result.done();
            }
            case REMOVE -> {
                if (other.isEmpty() || other.get().equals(g.leader()) || !g.has(other.get())
                        || !leader && g.guides().contains(other.get())) {
                    return Result.no("screen.lotr_port.fellowships.cannot_remove", "You can't remove that player");
                }
                social.put(g.with(other.get(), false));
                notify(server, other.get(), "lotr.gui.fellowships.notifyRemove", "%s removed you from a fellowship",
                        me);
                return Result.done();
            }
            case SET_ICON -> {
                ItemStack held = me.getMainHandItem();
                social.put(g.withIcon(held.isEmpty() ? Optional.empty()
                        : Optional.of(BuiltInRegistries.ITEM.getKey(held.getItem()))));
                return Result.done();
            }
            case TOGGLE_PVP -> {
                social.put(g.withOptions(!g.preventPvp(), g.preventHiredFf(), g.showMap()));
                return Result.done();
            }
            case TOGGLE_HIRED_FF -> {
                social.put(g.withOptions(g.preventPvp(), !g.preventHiredFf(), g.showMap()));
                return Result.done();
            }
            default -> { }
        }
        // the rest are the leader's alone
        if (!leader) {
            return Result.no("screen.lotr_port.fellowships.only_leader", "Only the leader can do that");
        }
        switch (kind) {
            case DISBAND -> {
                social.remove(g.id());
                g.members().forEach(m -> notify(server, m, "lotr.gui.fellowships.notifyDisband",
                        "%s disbanded a fellowship", me));
                return Result.done();
            }
            case GUIDE, UNGUIDE -> {
                if (other.isEmpty() || !g.members().contains(other.get())) {
                    return Result.no("screen.lotr_port.fellowships.not_member", "That player isn't a member");
                }
                social.put(g.withGuide(other.get(), kind == Kind.GUIDE));
                notify(server, other.get(), kind == Kind.GUIDE ? "lotr.gui.fellowships.notifyOp"
                        : "lotr.gui.fellowships.notifyDeop", kind == Kind.GUIDE ? "%s made you a guide"
                        : "%s removed you as a guide", me);
                return Result.done();
            }
            case TRANSFER -> {
                if (other.isEmpty() || !g.members().contains(other.get())) {
                    return Result.no("screen.lotr_port.fellowships.not_member", "That player isn't a member");
                }
                social.put(g.withLeader(other.get()));
                notify(server, other.get(), "lotr.gui.fellowships.notifyTransfer", "%s made you leader", me);
                return Result.done();
            }
            case RENAME -> {
                String name = arg.strip();
                if (name.isEmpty() || name.length() > settings().maxNameLength()) {
                    return Result.no("screen.lotr_port.fellowships.bad_name", "Pick a name of 1 to %s letters",
                            settings().maxNameLength());
                }
                social.put(g.withName(name));
                return Result.done();
            }
            case TOGGLE_MAP -> {
                social.put(g.withOptions(g.preventPvp(), g.preventHiredFf(), !g.showMap()));
                return Result.done();
            }
            default -> {
                return Result.no("screen.lotr_port.fellowships.unknown", "Unknown request");
            }
        }
    }

    private static Optional<UUID> parse(String s) {
        try {
            return Optional.of(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** A chat line to an online player, LOTR's notice with the actor's name. */
    private static void notify(MinecraftServer server, UUID to, String key, String fallback, ServerPlayer actor) {
        ServerPlayer p = server.getPlayerList().getPlayer(to);
        if (p != null) {
            p.sendSystemMessage(Component.translatableWithFallback(key, fallback, actor.getGameProfile().getName())
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    /** Whether two players share a fellowship that keeps them from fighting. */
    public static boolean pvpPrevented(MinecraftServer server, UUID a, UUID b) {
        return Social.get(server).groups().stream().anyMatch(g -> g.preventPvp() && g.has(a) && g.has(b));
    }

    /** Whether a player shares a fellowship with an owner that keeps them off the owner's hired units. */
    public static boolean hiredFfPrevented(MinecraftServer server, UUID attacker, UUID owner) {
        return Social.get(server).groups().stream()
                .anyMatch(g -> g.preventHiredFf() && g.has(attacker) && g.has(owner));
    }

    /** LOTR's protections: no hurting fellow members, nor their hired units unless the unit is after you. */
    private static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) {
            return;
        }
        MinecraftServer server = attacker.server;
        if (event.getEntity() instanceof Player target && target != attacker) {
            if (pvpPrevented(server, attacker.getUUID(), target.getUUID())) {
                event.setCanceled(true);
            }
            return;
        }
        if (event.getEntity() instanceof LotrNpc npc && npc.getTarget() != attacker) {
            Optional<Owner> owner = Persons.get(server).get(npc.getUUID()).map(Person::owner);
            if (owner.isPresent() && owner.get() instanceof Owner.OfPlayer op && !op.id().equals(attacker.getUUID())
                    && hiredFfPrevented(server, attacker.getUUID(), op.id())) {
                event.setCanceled(true);
            }
        }
    }

    /** {@code /fmsg <fellowship> <message>}: LOTR's fellowship chat, to every online member. */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("fmsg")
                .then(Commands.argument("fellowship", StringArgumentType.string())
                        .suggests((ctx, b) -> {
                            ServerPlayer p = ctx.getSource().getPlayer();
                            if (p != null) {
                                Social.get(p.server).groupsOf(p.getUUID()).forEach(g -> b.suggest(
                                        StringArgumentType.escapeIfRequired(g.name())));
                            }
                            return b.buildFuture();
                        })
                        .then(Commands.argument("message", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "fellowship");
                                    Optional<Social.Group> g = Social.get(p.server).groupsOf(p.getUUID()).stream()
                                            .filter(x -> x.name().equalsIgnoreCase(name)).findFirst();
                                    if (g.isEmpty()) {
                                        ctx.getSource().sendFailure(Component.translatableWithFallback(
                                                "screen.lotr_port.fellowships.not_in", "You're not in %s", name));
                                        return 0;
                                    }
                                    chat(p, g.get(), StringArgumentType.getString(ctx, "message"));
                                    return 1;
                                }))));
    }

    /** One fellowship chat line: [fellowship] <player> message, to its online members. */
    public static void chat(ServerPlayer from, Social.Group g, String message) {
        Component line = Component.literal("[" + g.name() + "] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("<").append(from.getDisplayName()).append("> ")
                        .withStyle(ChatFormatting.WHITE))
                .append(Component.literal(message).withStyle(ChatFormatting.WHITE));
        List<UUID> all = g.everyone();
        for (UUID id : all) {
            ServerPlayer p = from.server.getPlayerList().getPlayer(id);
            if (p != null) {
                p.sendSystemMessage(line);
            }
        }
    }
}
