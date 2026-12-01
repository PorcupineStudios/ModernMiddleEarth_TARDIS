package com.porcupinestudios.lotrport.palantir;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.travel.FastTravel;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The palantír over the network. The server opens the stone's screen with what it can see ({@link Open}), sends what
 * the stone shows ({@link See}) and how a battle of wills stands ({@link BattleState}), and closes the screen when the
 * gaze ends ({@link Closed}). The client picks what to look at ({@link Gaze}), pushes in a battle ({@link Push}) and
 * looks away ({@link Stop}). The server decides everything; a vague vision never carries names or exact places.
 */
public final class PalantirNet {
    /** Client handlers, set by the client entry; nothing on a dedicated server. */
    public static Consumer<Open> openHandler = o -> { };
    public static Consumer<Vision> visionHandler = v -> { };
    public static Consumer<BattleState> battleHandler = b -> { };
    public static Consumer<Component> closedHandler = c -> { };

    private PalantirNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener(PalantirNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> openHandler.accept(p)));
        r.playToClient(See.TYPE, See.CODEC, (p, ctx) -> ctx.enqueueWork(() -> visionHandler.accept(p.vision())));
        r.playToClient(BattleState.TYPE, BattleState.CODEC, (p, ctx) -> ctx.enqueueWork(() -> battleHandler.accept(p)));
        r.playToClient(Closed.TYPE, Closed.CODEC, (p, ctx) -> ctx.enqueueWork(() -> closedHandler.accept(p.why())));
        r.playToServer(Gaze.TYPE, Gaze.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Gazes.start(sp, p.target());
            }
        }));
        r.playToServer(Push.TYPE, Push.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Gazes.push(sp);
            }
        }));
        r.playToServer(Stop.TYPE, Stop.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Gazes.stop(sp);
            }
        }));
    }

    private static void send(ServerPlayer to, CustomPacketPayload payload) {
        if (to.connection != null && to.connection.hasChannel(payload)) { // test players have no channel
            PacketDistributor.sendToPlayer(to, payload);
        }
    }

    /** What the player's stone can look at: places, players, and the other bound stones that are carried. */
    public static List<Entry> targets(ServerPlayer p, ResourceLocation stone) {
        List<Entry> out = new ArrayList<>();
        if (LotrDimensions.middleEarth(p.server) != null) {
            var regions = FastTravel.data(p).regions();
            FastTravel.waypoints().entrySet().stream()
                    .filter(e -> !e.getValue().hidden() || regions.contains(e.getValue().region()))
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> out.add(new Entry(new Gazes.Target(Gazes.Kind.PLACE, e.getKey().toString()),
                            FastTravel.name(e.getKey()))));
        }
        p.server.getPlayerList().getPlayers().stream()
                .filter(o -> o != p && !o.isSpectator())
                .sorted(Comparator.comparing(o -> o.getGameProfile().getName()))
                .forEach(o -> out.add(new Entry(Gazes.Target.player(o.getUUID()), o.getDisplayName())));
        p.server.getPlayerList().getPlayers().stream().filter(o -> o != p)
                .flatMap(o -> Palantiri.carried(o).stream())
                .filter(s -> Palantiri.stoneOf(s).filter(stone::equals).isEmpty())
                .sorted(Comparator.comparing(s -> s.getHoverName().getString()))
                .forEach(s -> out.add(new Entry(new Gazes.Target(Gazes.Kind.STONE,
                        Palantiri.stoneOf(s).orElseThrow().toString()), s.getHoverName())));
        return out;
    }

    static void openTargets(ServerPlayer p, net.minecraft.world.item.ItemStack stack) {
        ResourceLocation stone = Palantiri.stoneOf(stack).orElseThrow();
        send(p, new Open(stack.getHoverName(), Palantiri.def(stone).color(), targets(p, stone)));
    }

    static void sendVision(ServerPlayer p, Vision v) {
        send(p, new See(v));
    }

    static void sendBattle(ServerPlayer p) {
        BattleState state = Gazes.battleState(p);
        if (state != null) {
            send(p, state);
        }
    }

    static void sendClosed(ServerPlayer p, Component why) {
        send(p, new Closed(why));
    }

    /** One thing the stone can look at. */
    public record Entry(Gazes.Target target, Component label) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                Gazes.Target.CODEC, Entry::target, ComponentSerialization.STREAM_CODEC, Entry::label, Entry::new);
    }

    /** Opens the stone's screen. */
    public record Open(Component stone, int glow, List<Entry> targets) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(LotrPort.id("palantir_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Open::stone, ByteBufCodecs.INT, Open::glow,
                Entry.CODEC.apply(ByteBufCodecs.list(4096)), Open::targets, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** What the stone shows now. */
    public record See(Vision vision) implements CustomPacketPayload {
        public static final Type<See> TYPE = new Type<>(LotrPort.id("palantir_see"));
        public static final StreamCodec<RegistryFriendlyByteBuf, See> CODEC = Vision.CODEC.map(See::new, See::vision);

        @Override
        public Type<See> type() {
            return TYPE;
        }
    }

    /**
     * A battle of wills, as one side sees it.
     *
     * @param foe who (or what) presses on you
     * @param lead -1 (you are lost) to 1 (you have won)
     * @param start the game tick the battle began (the pulse beats from it)
     * @param period ticks between pulses
     * @param window fraction of a period that counts as on the pulse
     */
    public record BattleState(Component foe, float lead, long start, int period, float window, boolean over,
            boolean won) implements CustomPacketPayload {
        public static final Type<BattleState> TYPE = new Type<>(LotrPort.id("palantir_battle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BattleState> CODEC = StreamCodec.of((buf, b) -> {
            ComponentSerialization.STREAM_CODEC.encode(buf, b.foe);
            buf.writeFloat(b.lead);
            buf.writeLong(b.start);
            buf.writeVarInt(b.period);
            buf.writeFloat(b.window);
            buf.writeBoolean(b.over);
            buf.writeBoolean(b.won);
        }, buf -> new BattleState(ComponentSerialization.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readLong(),
                buf.readVarInt(), buf.readFloat(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<BattleState> type() {
            return TYPE;
        }
    }

    /** The gaze has ended (lost, broken or the stone is gone), and why. */
    public record Closed(Component why) implements CustomPacketPayload {
        public static final Type<Closed> TYPE = new Type<>(LotrPort.id("palantir_closed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Closed> CODEC =
                ComponentSerialization.STREAM_CODEC.map(Closed::new, Closed::why);

        @Override
        public Type<Closed> type() {
            return TYPE;
        }
    }

    /** Look at this. */
    public record Gaze(Gazes.Target target) implements CustomPacketPayload {
        public static final Type<Gaze> TYPE = new Type<>(LotrPort.id("palantir_gaze"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Gaze> CODEC =
                Gazes.Target.CODEC.<RegistryFriendlyByteBuf>cast().map(Gaze::new, Gaze::target);

        @Override
        public Type<Gaze> type() {
            return TYPE;
        }
    }

    /** Push in the battle of wills. */
    public record Push() implements CustomPacketPayload {
        public static final Type<Push> TYPE = new Type<>(LotrPort.id("palantir_push"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Push> CODEC = StreamCodec.unit(new Push());

        @Override
        public Type<Push> type() {
            return TYPE;
        }
    }

    /** Look away (a battle in progress is lost). */
    public record Stop() implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(LotrPort.id("palantir_stop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC = StreamCodec.unit(new Stop());

        @Override
        public Type<Stop> type() {
            return TYPE;
        }
    }
}
