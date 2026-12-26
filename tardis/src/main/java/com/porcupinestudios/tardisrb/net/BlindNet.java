package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.Crew;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.flight.Materialise;
import com.porcupinestudios.tardisrb.flight.blind.BlindFlight;
import com.porcupinestudios.tardisrb.interior.Interiors;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The blind flight screen's packets ({@code client/BlindFlightScreen}). The client sends {@link Order}s and, while the
 * screen is open, a {@code watch} each second; the server answers with {@link State} (the instruments) a few times a
 * second and a {@link Chart} when asked. The ship's real position is never sent, only the fixes the pilot took.
 */
public final class BlindNet {
    /** How long after its last word a client still gets the instruments (ticks). */
    private static final int WATCH_TICKS = 60;
    private static final Map<UUID, Integer> WATCHING = new HashMap<>();

    public static Consumer<State> stateHandler = s -> { };
    public static Consumer<Chart> chartHandler = c -> { };

    private BlindNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(BlindNet::payloads);
        NeoForge.EVENT_BUS.addListener(BlindNet::onTick);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> stateHandler.accept(p)));
        r.playToClient(Chart.TYPE, Chart.CODEC, (p, ctx) -> ctx.enqueueWork(() -> chartHandler.accept(p)));
        r.playToServer(Order.TYPE, Order.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                order(sp, p);
            }
        }));
    }

    /** Opens the screen for a crew member aboard. */
    public static void open(ServerPlayer player, TardisRecord tardis) {
        WATCHING.put(player.getUUID(), player.server.getTickCount());
        send(player, tardis, true, "");
    }

    private static Optional<TardisRecord> aboard(ServerPlayer player) {
        return Interiors.at(player.serverLevel(), player.blockPosition())
                .filter(t -> Crew.allowed(player.server, t, player, Crew.CONTROLS));
    }

    private static void order(ServerPlayer player, Order o) {
        Optional<TardisRecord> found = aboard(player);
        if (found.isEmpty() || !Double.isFinite(o.a()) || !Double.isFinite(o.b()) || !Double.isFinite(o.c())) {
            return;
        }
        MinecraftServer server = player.server;
        TardisRecord t = found.get();
        WATCHING.put(player.getUUID(), server.getTickCount());
        Flight.Outcome out = null;
        switch (o.action()) {
            case Order.LAUNCH -> Materialise.afterDoorsShut(server, t, () -> {
                Flight.Outcome left = BlindFlight.launch(server, t, Optional.of(player));
                send(player, t, false, left.problem().map(Component::getString).orElse(""));
            });
            case Order.STEER -> BlindFlight.steer(t, o.a(), (int) o.b());
            case Order.FIX -> out = BlindFlight.fix(t);
            case Order.LAND -> out = BlindFlight.land(server, t);
            case Order.HOME -> out = BlindFlight.home(server, t);
            case Order.CHART -> BlindFlight.chartView(server, t, o.a(), o.b(), o.c())
                    .ifPresent(c -> PacketDistributor.sendToPlayer(player, new Chart(c)));
            default -> { }
        }
        if (out != null) {
            String said = out.problem().map(Component::getString).orElseGet(() -> t.location().map(at ->
                    Component.translatableWithFallback("tardis_rb.blind.landed", "Landed at %s, %s",
                            at.pos().getX(), at.pos().getZ()).getString()).orElse(""));
            send(player, t, false, said);
        }
    }

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        if (now % 4 != 0 || WATCHING.isEmpty()) {
            return;
        }
        WATCHING.entrySet().removeIf(e -> now - e.getValue() > WATCH_TICKS || now < e.getValue()
                || server.getPlayerList().getPlayer(e.getKey()) == null);
        for (UUID id : WATCHING.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            aboard(p).ifPresent(t -> send(p, t, false, ""));
        }
    }

    private static void send(ServerPlayer player, TardisRecord t, boolean open, String said) {
        CompoundTag tag = BlindFlight.instruments(player.server, t);
        tag.putBoolean("open", open);
        if (!said.isEmpty()) {
            tag.putString("said", said);
        }
        PacketDistributor.sendToPlayer(player, new State(tag));
    }

    /** The instruments ({@link BlindFlight#instruments}); {@code open}: show the screen; {@code said}: a message. */
    public record State(CompoundTag tag) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(TardisRB.id("blind_state"));
        public static final StreamCodec<ByteBuf, State> CODEC = ByteBufCodecs.COMPOUND_TAG.map(State::new, State::tag);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** A piece of the chart ({@link BlindFlight#chartView}). */
    public record Chart(CompoundTag tag) implements CustomPacketPayload {
        public static final Type<Chart> TYPE = new Type<>(TardisRB.id("blind_chart"));
        public static final StreamCodec<ByteBuf, Chart> CODEC = ByteBufCodecs.COMPOUND_TAG.map(Chart::new, Chart::tag);

        @Override
        public Type<Chart> type() {
            return TYPE;
        }
    }

    /** What the pilot does; {@code a}, {@code b}, {@code c} depend on the action. */
    public record Order(String action, double a, double b, double c) implements CustomPacketPayload {
        public static final String WATCH = "watch";
        public static final String LAUNCH = "launch";
        /** a: heading in compass degrees, b: throttle notch. */
        public static final String STEER = "steer";
        public static final String FIX = "fix";
        public static final String LAND = "land";
        public static final String HOME = "home";
        /** a, b: the middle (x, z), c: blocks between arrows. */
        public static final String CHART = "chart";
        public static final Type<Order> TYPE = new Type<>(TardisRB.id("blind_order"));
        public static final StreamCodec<ByteBuf, Order> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), Order::action, ByteBufCodecs.DOUBLE, Order::a,
                ByteBufCodecs.DOUBLE, Order::b, ByteBufCodecs.DOUBLE, Order::c, Order::new);

        public Order(String action) {
            this(action, 0, 0, 0);
        }

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }
}
