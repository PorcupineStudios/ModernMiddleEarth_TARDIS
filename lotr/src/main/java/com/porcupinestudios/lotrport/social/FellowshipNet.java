package com.porcupinestudios.lotrport.social;

import com.porcupinestudios.lotrport.LotrPort;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The fellowship screen (LOTR's LOTRGuiFellowships) over the network: the player's fellowships with their members,
 * roles and options, their invitations, and one request at a time ({@link Fellowships#act}). After a change every
 * online player it touches gets their state again, so an open screen stays current.
 */
public final class FellowshipNet {
    /** Shows or refreshes the fellowship screen; set by the client. */
    public static Consumer<State> stateHandler = s -> { };

    public static final int MEMBER = 0;
    public static final int GUIDE = 1;
    public static final int LEADER = 2;

    private FellowshipNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(FellowshipNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> stateHandler.accept(p)));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                send(sp, true, "");
            }
        }));
        r.playToServer(Act.TYPE, Act.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                act(sp, p);
            }
        }));
    }

    static void act(ServerPlayer sp, Act a) {
        if (a.kind() < 0 || a.kind() >= Fellowships.Kind.values().length) {
            return;
        }
        Fellowships.Kind kind = Fellowships.Kind.values()[a.kind()];
        Optional<UUID> id = Optional.empty();
        try {
            id = a.fellowship().isEmpty() ? Optional.empty() : Optional.of(UUID.fromString(a.fellowship()));
        } catch (IllegalArgumentException e) {
            return; // bad id from the client
        }
        Social social = Social.get(sp.server);
        // everyone the change can touch, gathered before it (a disband or a removal takes them out)
        Set<UUID> touched = new LinkedHashSet<>();
        id.flatMap(social::group).ifPresent(g -> {
            touched.addAll(g.everyone());
            touched.addAll(g.invited());
        });
        Fellowships.Result result = Fellowships.act(sp, kind, id, a.arg());
        if (kind == Fellowships.Kind.INVITE) {
            SocialNet.resolve(sp.server, a.arg()).ifPresent(touched::add);
        }
        touched.remove(sp.getUUID());
        send(sp, false, result.ok() ? "" : result.message().getString());
        for (UUID u : touched) {
            ServerPlayer other = sp.server.getPlayerList().getPlayer(u);
            if (other != null) {
                send(other, false, "");
            }
        }
    }

    /** Sends a player their fellowships and invitations; {@code open} opens the screen. */
    public static void send(ServerPlayer sp, boolean open, String error) {
        MinecraftServer server = sp.server;
        Social social = Social.get(server);
        UUID me = sp.getUUID();
        List<View> views = new ArrayList<>();
        for (Social.Group g : social.groupsOf(me)) {
            List<Member> members = new ArrayList<>();
            for (UUID u : g.everyone()) {
                int role = g.leader().equals(u) ? LEADER : g.guides().contains(u) ? GUIDE : MEMBER;
                members.add(new Member(u, SocialNet.name(server, u), role,
                        server.getPlayerList().getPlayer(u) != null));
            }
            int myRole = g.leader().equals(me) ? LEADER : g.guides().contains(me) ? GUIDE : MEMBER;
            views.add(new View(g.id(), g.name(), myRole, members, g.icon().map(Object::toString).orElse(""),
                    g.preventPvp(), g.preventHiredFf(), g.showMap()));
        }
        List<Invite> invites = new ArrayList<>();
        for (Social.Group g : social.invitesOf(me)) {
            invites.add(new Invite(g.id(), g.name(), SocialNet.name(server, g.leader()), g.everyone().size(),
                    g.icon().map(Object::toString).orElse("")));
        }
        State state = new State(views, invites, Fellowships.canCreate(sp), Fellowships.settings().maxMembers(),
                Fellowships.settings().maxNameLength(), error, open);
        if (sp.connection != null && sp.connection.hasChannel(state)) { // test players have no channel
            PacketDistributor.sendToPlayer(sp, state);
        }
    }

    /** A member as the screen lists them; {@code role} is MEMBER, GUIDE or LEADER. */
    public record Member(UUID id, String name, int role, boolean online) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Member> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Member::id, ByteBufCodecs.STRING_UTF8, Member::name,
                ByteBufCodecs.VAR_INT, Member::role, ByteBufCodecs.BOOL, Member::online, Member::new);
    }

    /** One of the player's fellowships; {@code icon} is an item id ("" none). */
    public record View(UUID id, String name, int myRole, List<Member> members, String icon, boolean preventPvp,
            boolean preventHiredFf, boolean showMap) {
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = new StreamCodec<>() {
            @Override
            public View decode(RegistryFriendlyByteBuf buf) {
                return new View(buf.readUUID(), buf.readUtf(), buf.readVarInt(),
                        Member.CODEC.apply(ByteBufCodecs.list()).decode(buf), buf.readUtf(), buf.readBoolean(),
                        buf.readBoolean(), buf.readBoolean());
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, View v) {
                buf.writeUUID(v.id());
                buf.writeUtf(v.name());
                buf.writeVarInt(v.myRole());
                Member.CODEC.apply(ByteBufCodecs.list()).encode(buf, v.members());
                buf.writeUtf(v.icon());
                buf.writeBoolean(v.preventPvp());
                buf.writeBoolean(v.preventHiredFf());
                buf.writeBoolean(v.showMap());
            }
        };
    }

    /** An invitation: the fellowship, who leads it and how many are in it. */
    public record Invite(UUID id, String name, String leader, int size, String icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Invite> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Invite::id, ByteBufCodecs.STRING_UTF8, Invite::name,
                ByteBufCodecs.STRING_UTF8, Invite::leader, ByteBufCodecs.VAR_INT, Invite::size,
                ByteBufCodecs.STRING_UTF8, Invite::icon, Invite::new);
    }

    /** Everything the screen shows; {@code error} is why the last request failed ("" if it didn't). */
    public record State(List<View> fellowships, List<Invite> invites, boolean canCreate, int maxMembers,
            int maxNameLength, String error, boolean open) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(LotrPort.id("fellowships"));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<View>> VIEWS = View.CODEC.apply(
                ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Invite>> INVITES = Invite.CODEC.apply(
                ByteBufCodecs.list());
        /** Seven fields, one more than {@code StreamCodec.composite} takes. */
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = new StreamCodec<>() {
            @Override
            public State decode(RegistryFriendlyByteBuf buf) {
                return new State(VIEWS.decode(buf), INVITES.decode(buf), buf.readBoolean(), buf.readVarInt(),
                        buf.readVarInt(), buf.readUtf(), buf.readBoolean());
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, State s) {
                VIEWS.encode(buf, s.fellowships());
                INVITES.encode(buf, s.invites());
                buf.writeBoolean(s.canCreate());
                buf.writeVarInt(s.maxMembers());
                buf.writeVarInt(s.maxNameLength());
                buf.writeUtf(s.error());
                buf.writeBoolean(s.open());
            }
        };

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(LotrPort.id("fellowships_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** One request: a {@link Fellowships.Kind} ordinal, the fellowship's id ("" for create) and its argument. */
    public record Act(int kind, String fellowship, String arg) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(LotrPort.id("fellowship_act"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Act::kind, ByteBufCodecs.STRING_UTF8, Act::fellowship,
                ByteBufCodecs.STRING_UTF8, Act::arg, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }
}
