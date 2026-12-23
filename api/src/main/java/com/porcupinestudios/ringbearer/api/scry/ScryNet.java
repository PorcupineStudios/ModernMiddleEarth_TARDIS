package com.porcupinestudios.ringbearer.api.scry;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;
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
 * Scrying over the network. The server opens the screen with what the player can look at ({@link Open}), sends what
 * they see ({@link See}) and how a battle of wills stands ({@link BattleState}), and closes the screen when the
 * gaze ends ({@link Closed}). The client picks what to look at ({@link Gaze}), pushes in a battle ({@link Push}) and
 * looks away ({@link Stop}). The server decides everything; a vague vision never carries names or exact places.
 */
public final class ScryNet {
    /** Client handlers, set by the client entry; nothing on a dedicated server. */
    public static Consumer<Open> openHandler = o -> { };
    public static Consumer<Vision> visionHandler = v -> { };
    public static Consumer<BattleState> battleHandler = b -> { };
    public static Consumer<Component> closedHandler = c -> { };

    private ScryNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener(ScryNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> openHandler.accept(p)));
        r.playToClient(See.TYPE, See.CODEC, (p, ctx) -> ctx.enqueueWork(() -> visionHandler.accept(p.vision())));
        r.playToClient(BattleState.TYPE, BattleState.CODEC, (p, ctx) -> ctx.enqueueWork(() -> battleHandler.accept(p)));
        r.playToClient(Closed.TYPE, Closed.CODEC, (p, ctx) -> ctx.enqueueWork(() -> closedHandler.accept(p.why())));
        r.playToServer(Gaze.TYPE, Gaze.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Scrying.start(sp, p.art(), p.target());
            }
        }));
        r.playToServer(Push.TYPE, Push.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Scrying.push(sp);
            }
        }));
        r.playToServer(Stop.TYPE, Stop.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Scrying.stop(sp);
            }
        }));
    }

    private static void send(ServerPlayer to, CustomPacketPayload payload) {
        if (to.connection != null && to.connection.hasChannel(payload)) { // test players have no channel
            PacketDistributor.sendToPlayer(to, payload);
        }
    }

    static void openTargets(ServerPlayer p, ScryArt art, ScryArt.Focus focus) {
        send(p, new Open(art.id(), focus.name(), art.say(ScryArt.Line.PICK), focus.color(), art.targets(p, focus)));
    }

    static void sendVision(ServerPlayer p, Vision v) {
        send(p, new See(v));
    }

    static void sendBattle(ServerPlayer p) {
        BattleState state = Scrying.battleState(p);
        if (state != null) {
            send(p, state);
        }
    }

    static void sendClosed(ServerPlayer p, Component why) {
        send(p, new Closed(why));
    }

    /** One thing that can be looked at. */
    public record Entry(Scrying.Target target, Component label) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                Scrying.Target.CODEC, Entry::target, ComponentSerialization.STREAM_CODEC, Entry::label, Entry::new);
    }

    /**
     * Opens the screen.
     *
     * @param art the art gazed with, sent back with each {@link Gaze}
     * @param title what they gaze with (a stone's name)
     * @param hint shown until they choose
     */
    public record Open(ResourceLocation art, Component title, Component hint, int glow, List<Entry> targets) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(RingBearerApi.id("scry_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Open::art, ComponentSerialization.STREAM_CODEC, Open::title,
                ComponentSerialization.STREAM_CODEC, Open::hint, ByteBufCodecs.INT, Open::glow,
                Entry.CODEC.apply(ByteBufCodecs.list(4096)), Open::targets, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** What they see now. */
    public record See(Vision vision) implements CustomPacketPayload {
        public static final Type<See> TYPE = new Type<>(RingBearerApi.id("scry_see"));
        public static final StreamCodec<RegistryFriendlyByteBuf, See> CODEC = Vision.CODEC.map(See::new, See::vision);

        @Override
        public Type<See> type() {
            return TYPE;
        }
    }

    /**
     * A battle of wills, as one side sees it.
     *
     * @param title what this side gazes with
     * @param glow its colour
     * @param foe who (or what) presses on you
     * @param lead -1 (you are lost) to 1 (you have won)
     * @param start the game tick the battle began (the pulse beats from it)
     * @param period ticks between pulses
     * @param window fraction of a period that counts as on the pulse
     */
    public record BattleState(Component title, int glow, Component foe, float lead, long start, int period, float window, boolean over,
            boolean won) implements CustomPacketPayload {
        public static final Type<BattleState> TYPE = new Type<>(RingBearerApi.id("scry_battle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BattleState> CODEC = StreamCodec.of((buf, b) -> {
            ComponentSerialization.STREAM_CODEC.encode(buf, b.title);
            buf.writeInt(b.glow);
            ComponentSerialization.STREAM_CODEC.encode(buf, b.foe);
            buf.writeFloat(b.lead);
            buf.writeLong(b.start);
            buf.writeVarInt(b.period);
            buf.writeFloat(b.window);
            buf.writeBoolean(b.over);
            buf.writeBoolean(b.won);
        }, buf -> new BattleState(ComponentSerialization.STREAM_CODEC.decode(buf), buf.readInt(),
                ComponentSerialization.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readLong(),
                buf.readVarInt(), buf.readFloat(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<BattleState> type() {
            return TYPE;
        }
    }

    /** The gaze has ended (lost, broken or what they gazed with is gone), and why. */
    public record Closed(Component why) implements CustomPacketPayload {
        public static final Type<Closed> TYPE = new Type<>(RingBearerApi.id("scry_closed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Closed> CODEC =
                ComponentSerialization.STREAM_CODEC.map(Closed::new, Closed::why);

        @Override
        public Type<Closed> type() {
            return TYPE;
        }
    }

    /** Look at this. */
    public record Gaze(ResourceLocation art, Scrying.Target target) implements CustomPacketPayload {
        public static final Type<Gaze> TYPE = new Type<>(RingBearerApi.id("scry_gaze"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Gaze> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Gaze::art, Scrying.Target.CODEC, Gaze::target, Gaze::new);

        @Override
        public Type<Gaze> type() {
            return TYPE;
        }
    }

    /** Push in the battle of wills. */
    public record Push() implements CustomPacketPayload {
        public static final Type<Push> TYPE = new Type<>(RingBearerApi.id("scry_push"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Push> CODEC = StreamCodec.unit(new Push());

        @Override
        public Type<Push> type() {
            return TYPE;
        }
    }

    /** Look away (a battle in progress is lost). */
    public record Stop() implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(RingBearerApi.id("scry_stop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC = StreamCodec.unit(new Stop());

        @Override
        public Type<Stop> type() {
            return TYPE;
        }
    }
}
