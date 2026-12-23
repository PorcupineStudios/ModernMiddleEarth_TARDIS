package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The orders of whoever is on the bridge, and what it shows them: who works what, the dials, a scan, the wardrobe. */
public final class TeselectaNet {
    /** What the systems can be asked for; {@code arg} is a shape's place for the wardrobe's. */
    public enum Order {
        SCAN, TOGGLE, BEAM, MINIATURISE, SPEAK, WARDROBE, SHAPE, FORGET, AUTOPILOT
    }

    /** Set by the client. */
    public static Consumer<Readout> onReadout = r -> {};
    public static Consumer<Bridge> onBridge = b -> {};
    public static Consumer<Dials> onDials = d -> {};
    public static Consumer<Wardrobe> onWardrobe = w -> {};

    private TeselectaNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            PayloadRegistrar r = e.registrar("1");
            r.playToServer(Command.TYPE, Command.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) {
                    obey(player, p.order(), p.arg());
                }
            }));
            r.playToServer(Drive.TYPE, Drive.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) {
                    Stations.orders(player, p);
                }
            }));
            r.playToClient(Bridge.TYPE, Bridge.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onBridge.accept(p)));
            r.playToClient(Dials.TYPE, Dials.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onDials.accept(p)));
            r.playToClient(Readout.TYPE, Readout.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onReadout.accept(p)));
            r.playToClient(Tuning.TYPE, Tuning.CODEC, (p, ctx) -> ctx.enqueueWork(() -> TeselectaTuning.set(
                    com.google.gson.JsonParser.parseString(p.json()).getAsJsonObject())));
            r.playToClient(Wardrobe.TYPE, Wardrobe.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onWardrobe.accept(p)));
        });
    }

    /** Carries out an order from somebody aboard: at the systems for the machine's own, anyone of hers for its shapes. */
    static void obey(ServerPlayer player, Order order, int arg) {
        Fleet.Vessel v = Fleet.at(player.level(), player.blockPosition()).orElse(null);
        Teselecta m = v == null ? null : v.machine(player.server)
                .filter(x -> x.crew() == Teselecta.Crew.OWNED && x.allows(player) || player.isCreative()).orElse(null);
        if (m == null || m.offline()) {
            return;
        }
        switch (order) {
            case SHAPE -> m.shiftTo(arg, player);
            case FORGET -> {
                m.forget(arg);
                openWardrobe(player, m);
            }
            case AUTOPILOT -> {
                m.setAutopilot(m.autopilot().next());
                openWardrobe(player, m);
            }
            case WARDROBE -> openWardrobe(player, m);
            default -> {
                if (Stations.commands(player, v, Part.SYSTEMS)) {
                    fly(player, m, order);
                }
            }
        }
    }

    static void fly(ServerPlayer pilot, Teselecta m, Order order) {
        TeselectaTuning t = TeselectaTuning.get();
        switch (order) {
            case TOGGLE -> m.toggleShape(pilot);
            case SPEAK -> m.speak();
            case SCAN -> aim(pilot, m, t.shape().scanRange(), l -> m.startScan(l, pilot));
            case MINIATURISE -> aim(pilot, m, t.weapons().shrinkRange(), l -> m.miniaturise(l, pilot));
            case BEAM -> {
                LivingEntity l = m.aimed(m, t.weapons().beamRange());
                if (l != null) {
                    m.beam(l);
                }
            }
            default -> { }
        }
    }

    private static void aim(ServerPlayer pilot, Teselecta m, double range, Consumer<LivingEntity> then) {
        LivingEntity l = m.aimed(m, range);
        if (l == null) {
            Teselecta.tell(pilot, "teselecta.no_target");
        } else {
            then.accept(l);
        }
    }

    static void sendReadout(ServerPlayer to, List<Component> lines) {
        if (Stations.seated(to)) {
            PacketDistributor.sendToPlayer(to, new Readout(lines));
        } else {
            lines.forEach(l -> to.displayClientMessage(l, false)); // nowhere to show it but the chat
        }
    }

    static void openWardrobe(ServerPlayer to, Teselecta m) {
        PacketDistributor.sendToPlayer(to, new Wardrobe(m.shapes(), m.autopilot().ordinal()));
    }

    static void sendTuning(ServerPlayer to) {
        PacketDistributor.sendToPlayer(to, new Tuning(TeselectaTuning.source()));
    }

    /** tuning.json as the server has it. */
    public record Tuning(String json) implements CustomPacketPayload {
        public static final Type<Tuning> TYPE = new Type<>(TardisRB.id("teselecta_tuning"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Tuning> CODEC =
                ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().map(Tuning::new, Tuning::json);

        @Override
        public Type<Tuning> type() {
            return TYPE;
        }
    }

    static int flags(boolean... on) {
        int f = 0;
        for (int i = 0; i < on.length; i++) {
            f |= on[i] ? 1 << i : 0;
        }
        return f;
    }

    /**
     * Taking a station, the chair, or leaving them.
     *
     * @param part what the player's keys work
     * @param holders who has each {@link Part}, empty for nobody
     */
    public record Bridge(boolean on, boolean chair, Part part, List<Component> holders) implements CustomPacketPayload {
        static final Bridge OFF = new Bridge(false, false, Part.LEGS, List.of());
        public static final Type<Bridge> TYPE = new Type<>(TardisRB.id("teselecta_bridge"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Bridge> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Bridge::on, ByteBufCodecs.BOOL, Bridge::chair,
                ByteBufCodecs.VAR_INT.map(Part::at, Part::ordinal), Bridge::part,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Bridge::holders, Bridge::new);

        @Override
        public Type<Bridge> type() {
            return TYPE;
        }
    }

    /**
     * How the machine stands.
     *
     * @param values heading, neck, pitch, hull, power (shares), how far off what it sees is, how broken the block is
     * @param shape what it looks like, empty for itself
     * @param what what its eyes are on, empty for nothing; {@code at} where, or {@code entity} its id, in {@code world}
     */
    public record Dials(float[] values, int flags, Component shape, Component what, ResourceLocation world, BlockPos at,
            int entity) implements CustomPacketPayload {
        private static final int VALUES = 7;
        public static final Type<Dials> TYPE = new Type<>(TardisRB.id("teselecta_dials"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Dials> CODEC = StreamCodec.of((b, p) -> {
            for (float f : p.values) {
                b.writeFloat(f);
            }
            b.writeByte(p.flags);
            ComponentSerialization.STREAM_CODEC.encode(b, p.shape);
            ComponentSerialization.STREAM_CODEC.encode(b, p.what);
            b.writeResourceLocation(p.world);
            b.writeBlockPos(p.at);
            b.writeVarInt(p.entity);
        }, b -> {
            float[] f = new float[VALUES];
            for (int i = 0; i < VALUES; i++) {
                f[i] = b.readFloat();
            }
            return new Dials(f, b.readByte(), ComponentSerialization.STREAM_CODEC.decode(b),
                    ComponentSerialization.STREAM_CODEC.decode(b), b.readResourceLocation(), b.readBlockPos(),
                    b.readVarInt());
        });

        public float heading() {
            return values[0];
        }

        public float neck() {
            return values[1];
        }

        public float pitch() {
            return values[2];
        }

        public float hull() {
            return values[3];
        }

        public float power() {
            return values[4];
        }

        public float distance() {
            return values[5];
        }

        public float broken() {
            return values[6];
        }

        public boolean walking() {
            return (flags & 1) != 0;
        }

        public boolean running() {
            return (flags & 2) != 0;
        }

        public boolean latched() {
            return (flags & 4) != 0;
        }

        public boolean inReach() {
            return (flags & 8) != 0;
        }

        public boolean breaking() {
            return (flags & 16) != 0;
        }

        @Override
        public Type<Dials> type() {
            return TYPE;
        }
    }

    /**
     * The keys of whoever is at a station, this tick. {@code part}: the one the captain picks, or -1.
     * {@code flags}: jump, run, left held, left pressed, right pressed, leave.
     */
    public record Drive(int ahead, int right, int part, int flags) implements CustomPacketPayload {
        public static final Type<Drive> TYPE = new Type<>(TardisRB.id("teselecta_drive"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Drive> CODEC = StreamCodec.of((b, p) -> {
            b.writeByte(p.ahead);
            b.writeByte(p.right);
            b.writeByte(p.part);
            b.writeByte(p.flags);
        }, b -> new Drive(b.readByte(), b.readByte(), b.readByte(), b.readByte()));

        public static Drive of(int ahead, int right, int part, boolean... flags) {
            return new Drive(ahead, right, part, TeselectaNet.flags(flags));
        }

        boolean jump() {
            return (flags & 1) != 0;
        }

        boolean run() {
            return (flags & 2) != 0;
        }

        boolean left() {
            return (flags & 4) != 0;
        }

        boolean leftClick() {
            return (flags & 8) != 0;
        }

        boolean rightClick() {
            return (flags & 16) != 0;
        }

        boolean leave() {
            return (flags & 32) != 0;
        }

        @Override
        public Type<Drive> type() {
            return TYPE;
        }
    }

    public record Command(Order order, int arg) implements CustomPacketPayload {
        public static final Type<Command> TYPE = new Type<>(TardisRB.id("teselecta_order"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Command> CODEC = StreamCodec.of((b, p) -> {
            b.writeEnum(p.order);
            b.writeVarInt(p.arg);
        }, b -> new Command(b.readEnum(Order.class), b.readVarInt()));

        @Override
        public Type<Command> type() {
            return TYPE;
        }
    }

    public record Readout(List<Component> lines) implements CustomPacketPayload {
        public static final Type<Readout> TYPE = new Type<>(TardisRB.id("teselecta_readout"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Readout> CODEC =
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(64)).map(Readout::new, Readout::lines);

        @Override
        public Type<Readout> type() {
            return TYPE;
        }
    }

    public record Wardrobe(List<Disguise> shapes, int autopilot) implements CustomPacketPayload {
        public static final Type<Wardrobe> TYPE = new Type<>(TardisRB.id("teselecta_wardrobe"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Wardrobe> CODEC = StreamCodec.composite(
                Disguise.STREAM_CODEC.apply(ByteBufCodecs.list()), Wardrobe::shapes,
                ByteBufCodecs.VAR_INT, Wardrobe::autopilot, Wardrobe::new);

        @Override
        public Type<Wardrobe> type() {
            return TYPE;
        }
    }
}
